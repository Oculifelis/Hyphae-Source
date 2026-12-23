package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The web changes on events: a tree grows next to a joined tree, a spore is used, a root is cut. A light check every
 * second also takes out trees that left some other way (explosion, fire, commands, other mods' fellers, a trunk cut
 * above the root). Sharing runs inside Complicated Trees' own 200-tick cleanup, visiting at most settings.budget
 * nodes, and only the stored links of each node (no search).
 */
public final class WebGraph {
    /** Sharing passes run and nodes visited; GameTests check both stay still while nothing is linked. */
    public static final AtomicLong PASSES = new AtomicLong();
    public static final AtomicLong VISITS = new AtomicLong();
    private static final AtomicLong SEQUENCE = new AtomicLong();
    /** Roots of loaded nodes per level, visited in turn by the sharing pass. */
    private static final Map<ServerLevel, ArrayDeque<Long>> ACTIVE = new IdentityHashMap<>();
    /** Turn counter per level that picks which untracked tree a validity check walks. */
    private static final Map<ServerLevel, Integer> WALK_TURN = new IdentityHashMap<>();
    /** Most log blocks one walk of an untracked tree visits. */
    static final int WALK_CAP = 512;

    private WebGraph() {}

    public static Settings settings(ServerLevel level) {
        return level.registryAccess().lookup(Hyphae.SETTINGS)
                .flatMap(r -> r.getOptional(Hyphae.id("default")))
                .orElse(Settings.DEFAULT);
    }

    // ---- storage -------------------------------------------------------------------------------------------

    /** The level's whole web. Saved with the level, so it is complete whether or not a tree's chunk is loaded. */
    public static Graph graph(ServerLevel level) {
        return level.getData(Hyphae.WEB);
    }

    public static Optional<Web.Node> node(ServerLevel level, long root) {
        return Optional.ofNullable(graph(level).get(root));
    }

    private static void put(ServerLevel level, Web.Node node) {
        graph(level).put(node);
    }

    private static void remove(ServerLevel level, long root) {
        graph(level).remove(root);
    }

    // ---- loaded nodes --------------------------------------------------------------------------------------

    public static void loaded(ServerLevel level, LevelChunk chunk) {
        Graph g = graph(level);
        long key = chunk.getPos().pack();
        Set<Long> roots = g.inChunk(key);
        if (!roots.isEmpty()) {
            ArrayDeque<Long> queue = ACTIVE.computeIfAbsent(level, l -> new ArrayDeque<>());
            Set<Long> have = new HashSet<>(queue);
            for (long root : roots) if (have.add(root)) queue.add(root);
        }
        // saved thread work waits until the chunk ticks (Threads.retry), not just loads
    }

    public static void unloaded(ServerLevel level, LevelChunk chunk) {
        ArrayDeque<Long> queue = ACTIVE.get(level);
        if (queue == null) return;
        Set<Long> roots = graph(level).inChunk(chunk.getPos().pack());
        if (!roots.isEmpty()) queue.removeAll(roots);
    }

    /** Whether Hyphae's hooks into Complicated Trees (growth joins, sharing) are in place. */
    public static boolean hooked() {
        try {
            Class<?> tw = dev.complicatedtrees.TreeWorld.class;
            tw.getMethod("grown", BlockPos.class, dev.complicatedtrees.Genome.class, Set.class, Set.class);
            tw.getDeclaredMethod("cleanup");
            return WebHooks.class.isAssignableFrom(tw);
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    public static void stopped() {
        ACTIVE.clear();
        WALK_TURN.clear();
    }

    // ---- events --------------------------------------------------------------------------------------------

    /** A Complicated Trees tree finished growing at root: it joins when a joined tree is in range. */
    public static void grown(ServerLevel level, BlockPos root) {
        join(level, root, settings(level), false);
    }

    /**
     * Joins the tree at root. With start set (a spore), a lone tree starts a new web as its mother;
     * without it, the tree joins only when a joined tree is in range.
     */
    public static Optional<Web.Node> join(ServerLevel level, BlockPos root, Settings s, boolean start) {
        long key = root.asLong();
        Optional<Web.Node> existing = node(level, key);
        if (existing.isPresent()) return existing;
        if (!ready(level, root)) return Optional.empty();
        BlockState rootState = level.getBlockState(root);
        if (!rootState.is(BlockTags.LOGS) || rootState.is(Hyphae.NEVER_JOINS)) return Optional.empty();
        Graph g = graph(level);
        if (g.inChunk(Graph.chunkOf(key)).size() >= s.maxNodes()) return Optional.empty();

        List<Web.Node> near = new ArrayList<>();
        int r = s.range();
        long r2 = (long) r * r;
        for (int cx = (root.getX() - r) >> 4; cx <= (root.getX() + r) >> 4; cx++) {
            for (int cz = (root.getZ() - r) >> 4; cz <= (root.getZ() + r) >> 4; cz++) {
                for (long other : g.inChunk(ChunkPos.pack(cx, cz))) {
                    Web.Node n = g.get(other);
                    if (n.links().size() < s.maxLinks() && BlockPos.of(n.root()).distSqr(root) <= r2) near.add(n);
                }
            }
        }
        if (near.isEmpty() && !start) return Optional.empty();
        near.sort(Comparator.comparingDouble(n -> BlockPos.of(n.root()).distSqr(root)));
        List<Long> links = near.stream().limit(s.maxLinks()).map(Web.Node::root).toList();

        List<List<Web.Node>> formerPieces = new ArrayList<>();
        if (!s.threads().isEmpty() && !links.isEmpty()) {
            Set<Long> visited = new HashSet<>();
            for (long other : links) {
                if (!visited.contains(other)) {
                    formerPieces.add(piece(level, other, visited));
                }
            }
        }

        long born = level.getGameTime() * 4096 + (SEQUENCE.getAndIncrement() & 4095);
        Web.Node node = new Web.Node(key, s.startVigour(), born, near.isEmpty(), links, Math.max(0, trunkSize(level, key)))
                .withMating(Breeding.typeOnJoin(level, start, near.stream().findFirst()));
        put(level, node);
        for (long other : links) {
            node(level, other).ifPresent(n -> {
                List<Long> back = new ArrayList<>(n.links());
                back.add(key);
                put(level, n.withLinks(back));
            });
        }
        ACTIVE.computeIfAbsent(level, l -> new ArrayDeque<>()).add(key);
        if (!links.isEmpty() && !s.threads().isEmpty()) Threads.joined(level, node, formerPieces, s);
        return Optional.of(node);
    }

    /**
     * The tree at root was cut: its node leaves the web. When it was a mother, each linked tree loses fall_drop
     * vigour once, and every piece of the web left without a mother takes its oldest tree as the new one.
     */
    public static boolean unlink(ServerLevel level, long root, Settings s) {
        Optional<Web.Node> gone = node(level, root);
        if (gone.isEmpty()) return false;
        int oldSize = piece(level, root, new HashSet<>()).size();
        remove(level, root);
        ArrayDeque<Long> queue = ACTIVE.get(level);
        if (queue != null) queue.remove(root);
        Web.Node fallen = gone.get();
        for (long other : fallen.links()) {
            node(level, other).ifPresent(n -> {
                List<Long> rest = new ArrayList<>(n.links());
                rest.remove(Long.valueOf(root));
                Web.Node next = n.withLinks(rest);
                if (fallen.mother()) next = next.withVigour(Math.max(0f, next.vigour() - s.fallDrop()));
                put(level, next);
            });
        }
        Set<Long> seen = new HashSet<>();
        List<List<Web.Node>> pieces = new ArrayList<>();
        for (long start : fallen.links()) {
            if (seen.contains(start)) continue;
            List<Web.Node> piece = piece(level, start, seen);
            if (!piece.isEmpty()) pieces.add(piece);
            if (piece.isEmpty() || piece.stream().anyMatch(Web.Node::mother)) continue;
            Web.Node oldest = piece.stream().min(Comparator.comparingLong(Web.Node::born)).orElseThrow();
            put(level, oldest.withMother(true));
        }
        Threads.left(level, fallen, oldSize, pieces, s);
        return true;
    }

    /** How many trees the connected piece of the web holding root has, loaded or not. */
    public static int pieceSize(ServerLevel level, long root) {
        return piece(level, root, new HashSet<>()).size();
    }

    /** The connected piece of the web holding root, walked over stored links, loaded or not. */
    public static List<Web.Node> piece(ServerLevel level, long root) {
        return piece(level, root, new HashSet<>());
    }

    /** The connected piece of the web holding start, walked over stored links, loaded or not. */
    private static List<Web.Node> piece(ServerLevel level, long start, Set<Long> seen) {
        List<Web.Node> out = new ArrayList<>();
        ArrayDeque<Long> todo = new ArrayDeque<>(List.of(start));
        Graph graph = graph(level);
        while (!todo.isEmpty()) {
            long at = todo.poll();
            if (!seen.add(at)) continue;
            Web.Node node = graph.get(at);
            if (node != null) {
                out.add(node);
                todo.addAll(node.links());
            }
        }
        return out;
    }

    /**
     * One sharing pass, run from Complicated Trees' 200-tick cleanup. Each visited tree closes share_rate of the
     * vigour gap with each linked tree, then drifts toward what its web, age and food give it; a tree linked to a mother
     * never drops below mother_floor.
     */
    public static void share(ServerLevel level) {
        PASSES.incrementAndGet();
        ArrayDeque<Long> queue = ACTIVE.get(level);
        if (queue == null || queue.isEmpty()) return;
        Settings s = settings(level);
        Set<Long> visited = new LinkedHashSet<>();
        for (int i = 0; i < s.budget() && !queue.isEmpty(); i++) {
            long root = queue.poll();
            if (!visited.add(root)) {
                queue.add(root);
                break;
            }
            Optional<Web.Node> self = node(level, root);
            if (self.isEmpty()) continue;
            queue.add(root);
            VISITS.incrementAndGet();
            shareOne(level, self.get(), s);
        }
    }

    static void shareOne(ServerLevel level, Web.Node self, Settings s) {
        float v = self.vigour();
        boolean nearMother = false;
        for (long other : self.links()) {
            Optional<Web.Node> found = node(level, other);
            if (found.isEmpty()) continue;
            Web.Node n = found.get();
            float delta = s.shareRate() * (n.vigour() - v) / 2f;
            v += delta;
            put(level, n.withVigour(clamp(n.vigour() - delta, s)));
            nearMother |= n.mother();
        }
        v += s.vigour().drift() * (target(self, s, level.getGameTime()) - v);
        if (nearMother) v = Math.max(v, s.motherFloor());
        Web.Node next = node(level, self.root()).orElse(self).withVigour(clamp(v, s));
        // a tree linked while mating types were off, or whose type a datapack took away, gets one now
        if (Config.mating() && next.mating().flatMap(m -> Breeding.type(level, m)).isEmpty()) {
            next = next.withMating(Breeding.randomType(level, level.getRandom()));
        }
        put(level, next);
    }

    /**
     * The vigour a tree drifts toward at game time now: start_vigour, plus its links, its time in the web and what is left
     * of its food. A lone tree has only its food; the mother of a web of two or more has it all.
     */
    public static float target(Web.Node n, Settings s, long now) {
        Settings.VigourFrom from = s.vigour();
        float t = s.startVigour() + food(n, s, now);
        if (!n.links().isEmpty()) {
            if (n.mother()) return s.maxVigour();
            float days = Math.max(0f, (now - (n.born() >> 12)) / 24000f);
            t += from.perLink() * n.links().size() + from.age() * Math.min(1f, days / from.ageDays());
        }
        return clamp(t, s);
    }

    /** What is left of a tree's food at game time now. */
    static float food(Web.Node n, Settings s, long now) {
        return Math.max(0f, n.fed() - s.vigour().feedLoss() * Math.max(0L, now - n.fedAt()) / 24000f);
    }

    /** Feeds the linked tree at root: it gains amount vigour at once and holds it as food. False when it has all it can. */
    public static boolean feed(ServerLevel level, long root, float amount, Settings s) {
        Web.Node n = node(level, root).orElse(null);
        if (n == null || amount <= 0 || Math.round(n.vigour()) >= Math.round(s.maxVigour())) return false;
        long now = level.getGameTime();
        put(level, n.withVigour(clamp(n.vigour() + amount, s)).withFed(clamp(food(n, s, now) + amount, s), now));
        return true;
    }

    /**
     * Checks up to settings.budget loaded trees in turn and unlinks each one that is no longer a standing tree: its root
     * block is gone (not a log, or air), or less than half of its logs still connect to the root (the trunk was cut
     * above the root). For a Complicated Trees tree the logs are the ones it tracks. For any other tree the logs are
     * found by a walk over log blocks from the root upwards, capped at WALK_CAP blocks, and compared with the most ever
     * found there; only one such walk runs per check. Called every 20 ticks; it never touches vigour.
     */
    public static void check(ServerLevel level) {
        ArrayDeque<Long> queue = ACTIVE.get(level);
        if (queue == null || queue.isEmpty()) return;
        Settings s = settings(level);
        int n = Math.min(s.budget(), queue.size());
        List<Long> batch = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            long root = queue.poll();
            batch.add(root);
            queue.add(root);
        }
        Map<Long, Set<Long>> logs = treeLogs(level, new HashSet<>(batch));
        List<Long> untracked = new ArrayList<>();
        for (long root : batch) {
            if (node(level, root).isEmpty()) continue;
            if (!standing(level, root, logs.get(root))) unlink(level, root, s);
            else if (!logs.containsKey(root)) untracked.add(root);
        }
        if (untracked.isEmpty()) return;
        int turn = WALK_TURN.merge(level, 1, Integer::sum);
        long root = untracked.get(Math.floorMod(turn, untracked.size()));
        if (!trunkStanding(level, root)) unlink(level, root, s);
    }

    /**
     * Walks the logs of an untracked tree from its root and compares the count with the most ever found there. Under
     * half means the trunk was cut above the root. A count that grew is stored, so a tree that grows keeps its mark.
     */
    public static boolean trunkStanding(ServerLevel level, long root) {
        Optional<Web.Node> found = node(level, root);
        if (found.isEmpty()) return true;
        int now = trunkSize(level, root);
        if (now < 0) return true;
        Web.Node n = found.get();
        if (now > n.trunk()) {
            put(level, n.withTrunk(now));
            return true;
        }
        return now * 2 >= n.trunk();
    }

    /**
     * Log blocks (tag minecraft:logs) joined to the root through faces, edges or corners, at or above the root's height,
     * up to WALK_CAP. -1 when the walk reaches a chunk that is not loaded, so nothing is decided from half a tree.
     */
    static int trunkSize(ServerLevel level, long root) {
        BlockPos start = BlockPos.of(root);
        if (!ready(level, start)) return -1;
        if (!level.getBlockState(start).is(BlockTags.LOGS)) return 0;
        Set<Long> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        seen.add(root);
        todo.add(start);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        while (!todo.isEmpty() && seen.size() < WALK_CAP) {
            BlockPos from = todo.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                at.set(from.getX() + dx, from.getY() + dy, from.getZ() + dz);
                if (at.getY() < start.getY() || seen.contains(at.asLong())) continue;
                if (!ready(level, at)) return -1;
                if (!level.getBlockState(at).is(BlockTags.LOGS)) continue;
                seen.add(at.asLong());
                todo.add(at.immutable());
                if (seen.size() >= WALK_CAP) break;
            }
        }
        return Math.min(seen.size(), WALK_CAP);
    }

    /** The Complicated Trees log sets of the trees rooted at roots. Empty when Complicated Trees cannot be read. */
    private static Map<Long, Set<Long>> treeLogs(ServerLevel level, Set<Long> roots) {
        Map<Long, Set<Long>> out = new HashMap<>();
        try {
            Collection<dev.complicatedtrees.TreeWorld.Tree> trees = dev.complicatedtrees.TreeWorld.of(level).trees();
            for (dev.complicatedtrees.TreeWorld.Tree t : trees) if (roots.contains(t.root)) out.put(t.root, t.logs);
        } catch (LinkageError | RuntimeException e) {
            // an unexpected Complicated Trees build: fall back to the root block alone
        }
        return out;
    }

    static boolean standing(ServerLevel level, long root, Set<Long> logs) {
        BlockPos pos = BlockPos.of(root);
        if (!ready(level, pos)) return true;
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.LOGS)) return false;
        if (logs == null) return true;
        if (logs.size() < 2) return true;
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Long> todo = new ArrayDeque<>();
        todo.add(root);
        seen.add(root);
        int reached = logs.contains(root) ? 1 : 0;
        while (!todo.isEmpty()) {
            BlockPos at = BlockPos.of(todo.poll());
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                long next = BlockPos.asLong(at.getX() + dx, at.getY() + dy, at.getZ() + dz);
                if (logs.contains(next) && seen.add(next) && present(level, next)) {
                    reached++;
                    todo.add(next);
                }
            }
        }
        return reached * 2 >= logs.size();
    }

    /** A tracked log still there (or in a chunk that is not loaded, which counts as there). */
    private static boolean present(ServerLevel level, long at) {
        BlockPos pos = BlockPos.of(at);
        return !ready(level, pos) || level.getBlockState(pos).is(BlockTags.LOGS);
    }

    /**
     * Whether pos's chunk is fully loaded right now. Unlike hasChunkAt this is false for a chunk that is still on its way
     * in, so a read never waits for a chunk to load.
     */
    static boolean ready(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static float clamp(float v, Settings s) {
        return Math.max(0f, Math.min(s.maxVigour(), v));
    }
}
