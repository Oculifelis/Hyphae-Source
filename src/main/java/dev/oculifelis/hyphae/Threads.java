package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Lays thread blocks and webbed soil along web links, and takes them away again. Work starts only when a tree joins
 * or leaves, and is queued and done a few links per tick (settings.lay_budget), in the order it was queued. A joining tree's links get the web's current stage, and when the web just reached a higher
 * stage every link in it is laid again, which swaps lower-stage threads and soil for the new ones. When a tree
 * leaves, its links are cleared, and every piece of the web left behind that dropped to a lower stage is cleared and
 * laid again at that stage, so no thread or soil outlives its link. Links that only cross the cleared ground are laid
 * again; the rest of the web is left alone. The queue is saved with the web.
 * A thread is never laid over anything but air or a dry block in hyphae:web_covers, never into a chunk that is not ticking (the
 * work there is saved and done once the chunk ticks), and never
 * swapped for a lower stage. Soil only replaces blocks in hyphae:web_soil_replaceable, or lower-ranked webbed soil,
 * and turns back into grass or dirt when it fades.
 */
public final class Threads {
    /** Ground heights tried at each column, relative to the line between the two roots. */
    private static final int[] DY = {0, 1, -1};

    private Threads() {}

    private static final long ANY = Graph.Work.ANY;
    /** How far a link's threads and soil can stray from the box around its two roots. */
    private static final int STRAY = 9;
    /** The longest link any settings allow (range), so the search for crossing links misses none. */
    private static final int LONGEST = 64;

    private static void queue(ServerLevel level, boolean clear, BlockPos a, BlockPos b, int stage, Settings s) {
        WebGraph.graph(level).queue(new Graph.Work(clear, a.asLong(), b.asLong(), stage, ANY, s));
    }

    /** Lays new links and upgrades existing links whose previous web was at a lower stage. */
    static void joined(ServerLevel level, Web.Node node, List<List<Web.Node>> formerPieces, Settings s) {
        int size = 1 + formerPieces.stream().mapToInt(List::size).sum();
        int stage = s.stageFor(size);
        if (stage < 0) return;
        for (List<Web.Node> former : formerPieces) {
            if (stage > s.stageFor(former.size())) {
                eachLink(former, (a, b) -> queue(level, false, a, b, stage, s));
            }
        }
        for (long other : node.links()) {
            queue(level, false, BlockPos.of(node.root()), BlockPos.of(other), stage, s);
        }
    }

    /**
     * Called after fallen left a web of oldSize trees, which split into pieces. Its own links are cleared; each piece
     * that dropped a stage is cleared and laid again at its stage. Every other link, of this web or another, is laid
     * again only when it crosses the cleared ground, which mends the columns it shared with the cleared links.
     */
    static void left(ServerLevel level, Web.Node fallen, int oldSize, List<List<Web.Node>> pieces, Settings s) {
        BlockPos root = BlockPos.of(fallen.root());
        Set<Long> cleared = new HashSet<>();
        for (long other : fallen.links()) queueClear(level, root, BlockPos.of(other), s, cleared);
        int oldStage = s.stageFor(oldSize);
        Set<Long> laid = new HashSet<>();
        List<List<Web.Node>> dropped = pieces.stream().filter(p -> s.stageFor(p.size()) < oldStage).toList();
        for (List<Web.Node> piece : dropped) eachLink(piece, (a, b) -> queueClear(level, a, b, s, cleared));
        for (List<Web.Node> piece : dropped) {
            int stage = s.stageFor(piece.size());
            if (stage >= 0) eachLink(piece, (a, b) -> queue(level, false, a, b, stage, s));
            for (Web.Node node : piece) laid.add(node.root());
        }
        relay(level, cleared, s, laid);
    }

    /** The key of a column, whatever its height. */
    private static long column(BlockPos pos) {
        return BlockPos.asLong(pos.getX(), 0, pos.getZ());
    }

    private static void queueClear(ServerLevel level, BlockPos a, BlockPos b, Settings settings, Set<Long> columns) {
        queue(level, true, a, b, -1, settings);
        path(a, b).forEach(pos -> columns.add(column(pos)));
        reach(a, b, settings).forEach(pos -> columns.add(column(pos)));
    }

    /** Lays the links again that cross any of these blocks' columns, after something that stood in their way is gone. */
    static void mendAt(ServerLevel level, List<BlockPos> at) {
        Set<Long> columns = new HashSet<>();
        for (BlockPos pos : at) columns.add(column(pos));
        relay(level, columns, WebGraph.settings(level), Set.of());
    }

    /** Queues laying every link that crosses one of columns, at its web's stage, leaving out links from the roots in skip. */
    private static void relay(ServerLevel level, Set<Long> columns, Settings s, Set<Long> skip) {
        if (columns.isEmpty() || s.threads().isEmpty()) return;
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (long c : columns) {
            x0 = Math.min(x0, BlockPos.getX(c));
            x1 = Math.max(x1, BlockPos.getX(c));
            z0 = Math.min(z0, BlockPos.getZ(c));
            z1 = Math.max(z1, BlockPos.getZ(c));
        }
        Graph graph = WebGraph.graph(level);
        int far = LONGEST + STRAY;
        Map<Long, Integer> stages = new HashMap<>();
        Set<Long> done = new HashSet<>();
        for (int cx = (x0 - far) >> 4; cx <= (x1 + far) >> 4; cx++) {
            for (int cz = (z0 - far) >> 4; cz <= (z1 + far) >> 4; cz++) {
                for (long root : graph.inChunk(ChunkPos.pack(cx, cz))) {
                    if (skip.contains(root)) continue;
                    done.add(root);
                    BlockPos a = BlockPos.of(root);
                    for (long other : graph.get(root).links()) {
                        if (done.contains(other)) continue;
                        BlockPos b = BlockPos.of(other);
                        if (Math.max(a.getX(), b.getX()) + STRAY < x0 || Math.min(a.getX(), b.getX()) - STRAY > x1
                                || Math.max(a.getZ(), b.getZ()) + STRAY < z0 || Math.min(a.getZ(), b.getZ()) - STRAY > z1) continue;
                        if (!stages.containsKey(root)) {
                            List<Web.Node> piece = WebGraph.piece(level, root);
                            int stage = s.stageFor(piece.size());
                            for (Web.Node n : piece) stages.put(n.root(), stage);
                        }
                        int stage = stages.get(root);
                        if (stage >= 0 && crosses(a, b, s.threads().get(stage), columns)) queue(level, false, a, b, stage, s);
                    }
                }
            }
        }
    }

    /** Whether the threads or soil the link a to b has at stage lie in any of columns. */
    private static boolean crosses(BlockPos a, BlockPos b, Settings.ThreadStage stage, Set<Long> columns) {
        List<BlockPos> cells = stage.ground().isPresent() ? soilCells(a, b, stage.width(), stage.blobs()) : path(a, b);
        for (BlockPos pos : cells) if (columns.contains(column(pos))) return true;
        return false;
    }

    /** Queues laying the link a to b at stage, as a joining tree would. */
    public static void queueLay(ServerLevel level, BlockPos a, BlockPos b, int stage, Settings s) {
        queue(level, false, a, b, stage, s);
    }

    /**
     * Work left for a chunk that was not ticking, done now that it ticks, limited to that chunk. It is older than anything
     * in the queue, so it goes in front: a saved lay done after a newer clear would leave threads on a link that is gone.
     */
    static void mend(ServerLevel level, long chunk, List<Graph.Pending> work) {
        Graph g = WebGraph.graph(level);
        for (int i = work.size() - 1; i >= 0; i--) {
            Graph.Pending p = work.get(i);
            g.queueFirst(new Graph.Work(p.clear(), p.a(), p.b(), p.stage(), chunk, null));
        }
    }

    /** Ticks between looks for saved work whose chunk now ticks, while no other thread work is queued. */
    private static final int RETRY_EVERY = 20;

    /**
     * Queues the saved work of every chunk that now ticks. Work waits for ticking, not just loading: a chunk at the edge
     * of the loaded area has neighbours that are not fully loaded, and the soil blend and block updates read across that
     * edge, which would load them in the middle of a tick.
     */
    static void retry(ServerLevel level) {
        Graph g = WebGraph.graph(level);
        if (g.pending.isEmpty()) return;
        for (long chunk : List.copyOf(g.pending.keySet())) {
            if (ticking(level, chunk)) mend(level, chunk, g.takePending(chunk));
        }
    }

    static boolean ticking(ServerLevel level, long chunk) {
        return level.getChunkSource().isPositionTicking(chunk);
    }

    /** Does up to settings.lay_budget links of queued thread work. Called every server tick. */
    public static void tick(ServerLevel level) {
        // saved work goes before newer work on the same chunk, so it is taken up whenever anything is about to run
        if (queued(level) > 0 || level.getGameTime() % RETRY_EVERY == 0) retry(level);
        Graph g = WebGraph.graph(level);
        if (g.queued() == 0) return;
        int budget = WebGraph.settings(level).layBudget();
        for (int i = 0; i < budget && g.queued() > 0; i++) run(level, g.next());
    }

    /** Does all queued thread work now, for tests. In play the queue is saved instead. */
    public static void drain(ServerLevel level) {
        retry(level);
        Graph g = WebGraph.graph(level);
        while (g.queued() > 0) run(level, g.next());
    }

    /** Links of thread work still queued in level. */
    public static int queued(ServerLevel level) {
        return WebGraph.graph(level).queued();
    }

    private static void run(ServerLevel level, Graph.Work t) {
        Settings s = t.settings() != null ? t.settings() : WebGraph.settings(level);
        BlockPos a = BlockPos.of(t.a()), b = BlockPos.of(t.b());
        Set<Long> missed = new HashSet<>();
        if (t.clear()) {
            clear(level, a, b, s, t.only(), missed);
        } else {
            if (t.stage() < 0 || t.stage() >= s.threads().size()) return;
            lay(level, a, b, t.stage(), s, t.only(), missed);
        }
        if (missed.isEmpty()) return;
        Graph g = WebGraph.graph(level);
        for (long chunk : missed) g.addPending(chunk, new Graph.Pending(t.clear(), t.a(), t.b(), t.stage()));
    }

    /**
     * Whether pos may be changed now: its chunk ticks, so every chunk beside it is fully loaded too. A position skipped
     * is noted in missed, and its chunk's work is saved until that chunk ticks.
     */
    private static boolean reachable(ServerLevel level, BlockPos pos, Set<Long> missed) {
        long chunk = ChunkPos.pack(pos);
        if (ticking(level, chunk)) return true;
        missed.add(chunk);
        return false;
    }

    private static boolean outside(BlockPos col, long only) {
        return only != ANY && ChunkPos.pack(col) != only;
    }

    private static void eachLink(List<Web.Node> piece, BiConsumer<BlockPos, BlockPos> action) {
        Set<Long> done = new HashSet<>();
        for (Web.Node n : piece) {
            for (long other : n.links()) if (!done.contains(other)) action.accept(BlockPos.of(n.root()), BlockPos.of(other));
            done.add(n.root());
        }
    }

    /**
     * The columns a link's threads run along from a to b, in order, both ends left out (the trunks stand there). The
     * route is a smooth curve through a few control points pushed off the straight line to alternating, hashed sides,
     * drawn on the block grid with diagonal steps allowed, so it bends gradually instead of running straight with
     * right-angle jogs. The curve comes from a hash of the two roots, so a link gets the same route from either end and
     * nothing is stored; fading clears exactly the columns it was laid on.
     */
    public static List<BlockPos> path(BlockPos a, BlockPos b) {
        return new ArrayList<>(route(a, b).keySet());
    }

    /**
     * The route of path(a, b) in order, each column with the arms its thread draws: toward the columns before and after
     * it on the route (sides or corners), and toward the trunk at either end. Threads only draw these arms, so routes
     * lying beside each other stay separate strands instead of knitting into a grid.
     */
    public static Map<BlockPos, EnumSet<ThreadBlock.Arm>> route(BlockPos a, BlockPos b) {
        // one canonical direction, so a link is cleared over exactly the columns it was laid on whichever end asks
        if (Long.compare(a.asLong(), b.asLong()) > 0) {
            BlockPos t = a;
            a = b;
            b = t;
        }
        Map<BlockPos, EnumSet<ThreadBlock.Arm>> out = new LinkedHashMap<>();
        List<int[]> cells = cells(a, b);
        if (cells.size() < 2) return out;
        double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ(), len2 = dx * dx + dz * dz;
        int last = cells.size() - 1;
        for (int i = 1; i < last; i++) {
            int[] c = cells.get(i), p = cells.get(i - 1), n = cells.get(i + 1);
            EnumSet<ThreadBlock.Arm> arms = EnumSet.of(ThreadBlock.Arm.of(p[0] - c[0], p[1] - c[1]), ThreadBlock.Arm.of(n[0] - c[0], n[1] - c[1]));
            double along = Math.max(0, Math.min(1, ((c[0] - a.getX()) * dx + (c[1] - a.getZ()) * dz) / len2));
            out.put(new BlockPos(c[0], (int) Math.round(a.getY() + (b.getY() - a.getY()) * along), c[1]), arms);
        }
        return out;
    }

    /**
     * The grid cells of the curve from a to b (a first, b last), each one step from the last, side or corner. a and b
     * must be in canonical order.
     */
    private static List<int[]> cells(BlockPos a, BlockPos b) {
        double ax = a.getX(), az = a.getZ(), dx = b.getX() - ax, dz = b.getZ() - az, len = Math.sqrt(dx * dx + dz * dz);
        List<int[]> cells = new ArrayList<>();
        cells.add(new int[] {a.getX(), a.getZ()});
        if (len == 0) return cells;
        long seed = mix(a.asLong() * 0x9E3779B97F4A7C15L ^ b.asLong());
        double px = -dz / len, pz = dx / len;
        // control points: a few along the line, pushed off it by a hashed amount, mostly to alternating sides
        int k = len < 6 ? 1 : len < 10 ? 2 : 3;
        double amp = Math.min(3.2, 0.12 * len + 0.75);
        double[][] pts = new double[k + 4][];
        pts[1] = new double[] {ax, az};
        double sign = rnd(seed, 1) < 0.5 ? -1 : 1;
        for (int i = 1; i <= k; i++) {
            double t = (double) i / (k + 1) + (rnd(seed, 10 + i) - 0.5) * 0.5 / (k + 1);
            double off = sign * amp * (0.45 + 0.55 * rnd(seed, 20 + i));
            if (rnd(seed, 30 + i) < 0.8) sign = -sign;
            pts[i + 1] = new double[] {ax + dx * t + px * off, az + dz * t + pz * off};
        }
        pts[k + 2] = new double[] {b.getX(), b.getZ()};
        // the strand leaves each trunk at a hashed slant rather than straight at the first control point
        pts[0] = phantom(pts[1], pts[2], (rnd(seed, 40) - 0.5) * 1.2);
        pts[k + 3] = phantom(pts[k + 2], pts[k + 1], (rnd(seed, 41) - 0.5) * 1.2);
        int x = a.getX(), z = a.getZ();
        for (int seg = 1; seg <= k + 1; seg++) {
            double[] p0 = pts[seg - 1], p1 = pts[seg], p2 = pts[seg + 1], p3 = pts[seg + 2];
            int m = (int) Math.ceil(Math.hypot(p2[0] - p1[0], p2[1] - p1[1]) * 8) + 1;
            for (int j = 1; j <= m; j++) {
                double u = (double) j / m;
                int tx = (int) Math.round(catmull(p0[0], p1[0], p2[0], p3[0], u));
                int tz = (int) Math.round(catmull(p0[1], p1[1], p2[1], p3[1], u));
                if (seg == k + 1 && j == m) {
                    tx = b.getX();
                    tz = b.getZ();
                }
                while (x != tx || z != tz) {
                    x += Integer.signum(tx - x);
                    z += Integer.signum(tz - z);
                    cells.add(new int[] {x, z});
                }
            }
        }
        // cut loops (a cell visited twice), then corners where the cells either side already touch
        List<int[]> clean = new ArrayList<>();
        Map<Long, Integer> at = new java.util.HashMap<>();
        for (int[] c : cells) {
            long key = BlockPos.asLong(c[0], 0, c[1]);
            Integer seen = at.get(key);
            if (seen != null) {
                for (int i = clean.size() - 1; i > seen; i--) at.remove(BlockPos.asLong(clean.get(i)[0], 0, clean.get(i)[1]));
                clean.subList(seen + 1, clean.size()).clear();
                continue;
            }
            at.put(key, clean.size());
            clean.add(c);
        }
        for (int i = 1; i + 1 < clean.size(); ) {
            int[] p = clean.get(i - 1), n = clean.get(i + 1);
            if (Math.max(Math.abs(p[0] - n[0]), Math.abs(p[1] - n[1])) <= 1) clean.remove(i);
            else i++;
        }
        return clean;
    }

    /** A control point beyond end, mirrored from next and turned by angle radians, which sets the curve's slant at end. */
    private static double[] phantom(double[] end, double[] next, double angle) {
        double vx = end[0] - next[0], vz = end[1] - next[1], c = Math.cos(angle), s = Math.sin(angle);
        return new double[] {end[0] + vx * c - vz * s, end[1] + vx * s + vz * c};
    }

    private static double catmull(double p0, double p1, double p2, double p3, double u) {
        return 0.5 * (2 * p1 + (p2 - p0) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u * u + (3 * p1 - p0 - 3 * p2 + p3) * u * u * u);
    }

    /**
     * Every column any soil stage of s could web along a to b, which is where fading looks for soil. When s has no soil
     * stage, the default ones, so soil laid before a datapack dropped them still fades.
     */
    public static Set<BlockPos> reach(BlockPos a, BlockPos b, Settings s) {
        Set<BlockPos> out = new java.util.LinkedHashSet<>();
        Set<String> done = new HashSet<>();
        for (Settings.ThreadStage st : s.threads()) {
            if (st.ground().isPresent() && done.add(st.width() + "/" + st.blobs())) out.addAll(soilCells(a, b, st.width(), st.blobs()));
        }
        if (done.isEmpty()) {
            for (int width = 0; width <= 1; width++) out.addAll(soilCells(a, b, width, false));
            out.addAll(soilCells(a, b, 1, true));
        }
        return out;
    }

    /**
     * The ground columns a soil stage webs along a to b: always the columns under the thread, plus a body around the
     * thread's wandering route, whose width drifts along the link (about width to each side), with ragged
     * edges (some edge cells skipped) and a few strays beside it. With blobs, the body is a thin spine with round blobs
     * along it instead. Everything comes from a hash of the two roots, so a link always gets the same shape, from either
     * end, with no stored state. The two trunk columns are left out.
     */
    public static List<BlockPos> soilCells(BlockPos a, BlockPos b, int width, boolean blobs) {
        if (Long.compare(a.asLong(), b.asLong()) > 0) {
            BlockPos t = a;
            a = b;
            b = t;
        }
        List<BlockPos> path = path(a, b);
        Set<Long> seen = new HashSet<>();
        seen.add(BlockPos.asLong(a.getX(), 0, a.getZ()));
        seen.add(BlockPos.asLong(b.getX(), 0, b.getZ()));
        List<BlockPos> out = new ArrayList<>();
        int n = path.size();
        if (n == 0) return out;
        long seed = mix(a.asLong() * 0x9E3779B97F4A7C15L ^ b.asLong());
        for (int i = 0; i < n; i++) {
            BlockPos col = path.get(i);
            add(out, seen, col.getX(), col.getZ(), col.getY());
            int sx = col.getX(), sz = col.getZ(), y = col.getY();
            // a corner step fills one of the two cells beside it, so the soil runs as an unbroken strip, not a chequer
            if (i + 1 < n) {
                BlockPos next = path.get(i + 1);
                if (next.getX() != sx && next.getZ() != sz) {
                    if (rnd(seed, 1100 + i) < 0.5) add(out, seen, next.getX(), sz, y);
                    else add(out, seen, sx, next.getZ(), y);
                }
            }
            if (blobs) {
                disc(out, seen, seed, sx, sz, y, 0, 0.1);
                if (rnd(seed, 200 + i) < 0.3 || i == n / 2) {
                    int r = width + 1 + (rnd(seed, 300 + i) < 0.5 ? 0 : 1);
                    int jx = (int) Math.floor(rnd(seed, 400 + i) * 3) - 1, jz = (int) Math.floor(rnd(seed, 500 + i) * 3) - 1;
                    disc(out, seen, seed, sx + jx, sz + jz, y, r, 0.4);
                }
            } else {
                double v = noise(seed, i / 3.0);
                int r = Math.max(0, width + (v > 0.45 ? 1 : v < -0.45 ? -1 : 0));
                disc(out, seen, seed, sx, sz, y, r, 0.35);
                if (rnd(seed, 600 + i) < 0.15) {
                    double ang = rnd(seed, 700 + i) * 2 * Math.PI, d = r + 1 + Math.floor(rnd(seed, 800 + i) * 2);
                    add(out, seen, sx + (int) Math.round(Math.cos(ang) * d), sz + (int) Math.round(Math.sin(ang) * d), y);
                }
            }
        }
        return out;
    }

    /** A rough disc of radius r around (x, z); its outer ring skips a cell with chance skip (by cell hash). */
    private static void disc(List<BlockPos> out, Set<Long> seen, long seed, int x, int z, int y, int r, double skip) {
        int lim = r * r + r, inner = (r - 1) * (r - 1) + (r - 1);
        for (int ox = -r; ox <= r; ox++) {
            for (int oz = -r; oz <= r; oz++) {
                int d = ox * ox + oz * oz;
                if (d > lim) continue;
                boolean edge = r == 0 || d > inner;
                if (edge && rnd(seed ^ BlockPos.asLong(x + ox, 0, z + oz), 900) < skip) continue;
                add(out, seen, x + ox, z + oz, y);
            }
        }
    }

    private static void add(List<BlockPos> out, Set<Long> seen, int x, int z, int y) {
        if (seen.add(BlockPos.asLong(x, 0, z))) out.add(new BlockPos(x, y, z));
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xff51afd7ed558ccdL;
        z = (z ^ (z >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return z ^ (z >>> 33);
    }

    /** A number in [0, 1) from seed and k. */
    private static double rnd(long seed, long k) {
        return (mix(seed + k * 0x9E3779B97F4A7C15L) >>> 11) * 0x1.0p-53;
    }

    /** Smooth value noise in [-1, 1] along u. */
    private static double noise(long seed, double u) {
        int i = (int) Math.floor(u);
        double f = u - i, w = f * f * (3 - 2 * f);
        double v0 = rnd(seed, 100 + i), v1 = rnd(seed, 101 + i);
        return (v0 + (v1 - v0) * w) * 2 - 1;
    }

    /** Whether state is one of the web's own threads or wisps, whatever the settings list. */
    static boolean ownThread(BlockState state) {
        return state.getBlock() instanceof ThreadBlock || state.getBlock() instanceof WispBlock;
    }

    /** Whether the web may take the place of state: air, a wild plant in hyphae:web_covers or a single layer of snow. */
    static boolean covers(BlockState state) {
        if (!state.getFluidState().isEmpty()) return false;
        return state.isAir() || state.is(Hyphae.WEB_COVERS) || state.is(Blocks.SNOW) && state.getValue(SnowLayerBlock.LAYERS) == 1;
    }

    private static void lay(ServerLevel level, BlockPos a, BlockPos b, int stage, Settings s, long only, Set<Long> missed) {
        Settings.ThreadStage st = s.threads().get(stage);
        st.ground().ifPresent(ground -> soil(level, a, b, ground, st.width(), st.blobs(), s, only, missed));
        Block block = st.block();
        for (Map.Entry<BlockPos, EnumSet<ThreadBlock.Arm>> cell : route(a, b).entrySet()) {
            BlockPos col = cell.getKey();
            if (outside(col, only)) continue;
            for (int dy : DY) {
                BlockPos pos = col.above(dy);
                if (!reachable(level, pos, missed)) break;
                BlockState here = level.getBlockState(pos);
                int had = s.stageOf(here.getBlock());
                boolean free = had < 0 && (ownThread(here) || covers(here));
                if (had == stage && here.getBlock() instanceof ThreadBlock) {
                    // another link's thread already lies here: add this route's arms to it
                    BlockState joined = ThreadBlock.withArms(here, cell.getValue());
                    if (joined != here) level.setBlock(pos, joined, Block.UPDATE_ALL);
                    break;
                }
                if (!free && !(had >= 0 && had < stage)) {
                    if (had >= 0) break;
                    continue;
                }
                BlockState state = block.defaultBlockState();
                if (block instanceof ThreadBlock) {
                    state = ThreadBlock.withArms(state, cell.getValue());
                    // a lower-stage thread being swapped keeps the arms other links gave it
                    if (here.getBlock() instanceof ThreadBlock) {
                        for (ThreadBlock.Arm arm : ThreadBlock.Arm.values()) {
                            if (here.getValue(arm.property())) state = state.setValue(arm.property(), true);
                        }
                    }
                }
                if (!state.canSurvive(level, pos)) continue;
                level.setBlock(pos, state, Block.UPDATE_ALL);
                break;
            }
        }
    }

    /** Turns the ground under and beside the link into ground, where it is replaceable soil or lower-ranked web soil. */
    private static void soil(ServerLevel level, BlockPos a, BlockPos b, Block ground, int width, boolean blobs, Settings s,
                             long only, Set<Long> missed) {
        int rank = s.groundRank(ground);
        for (BlockPos col : soilCells(a, b, width, blobs)) {
            if (outside(col, only)) continue;
            for (int dy : DY) {
                BlockPos pos = col.above(dy - 1);
                if (!reachable(level, pos, missed)) break;
                BlockState up = level.getBlockState(pos.above());
                boolean open = (up.isAir() || up.canBeReplaced()) && up.getFluidState().isEmpty();
                if (!open) continue;
                BlockState here = level.getBlockState(pos);
                boolean grassy;
                int had = s.groundRank(here.getBlock());
                if (had >= 0) {
                    if (had >= rank) break;
                    grassy = here.getBlock() instanceof WebbedSoilBlock && here.getValue(WebbedSoilBlock.GRASSY);
                } else if (here.is(Hyphae.WEB_SOIL_REPLACEABLE)) {
                    grassy = here.is(Blocks.GRASS_BLOCK);
                } else {
                    continue;
                }
                BlockState state = ground.defaultBlockState();
                if (ground instanceof WebbedSoilBlock) state = WebbedSoilBlock.blend(state.setValue(WebbedSoilBlock.GRASSY, grassy), level, pos);
                level.setBlock(pos, state, Block.UPDATE_ALL);
                break;
            }
        }
    }

    /** Removes the threads along a link and turns its web soil back into grass (where it was grass) or dirt. */
    private static void clear(ServerLevel level, BlockPos a, BlockPos b, Settings s, long only, Set<Long> missed) {
        for (BlockPos col : path(a, b)) {
            if (outside(col, only)) continue;
            for (int dy = -1; dy <= 1; dy++) {
                BlockPos pos = col.above(dy);
                if (!reachable(level, pos, missed)) continue;
                BlockState here = level.getBlockState(pos);
                if (ownThread(here) || s.stageOf(here.getBlock()) >= 0) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
        for (BlockPos col : reach(a, b, s)) {
            if (outside(col, only)) continue;
            for (int dy = -2; dy <= 0; dy++) {
                BlockPos pos = col.above(dy);
                if (!reachable(level, pos, missed)) continue;
                BlockState here = level.getBlockState(pos);
                if (s.groundRank(here.getBlock()) < 0 && !(here.getBlock() instanceof WebbedSoilBlock)) continue;
                boolean grassy = here.getBlock() instanceof WebbedSoilBlock && here.getValue(WebbedSoilBlock.GRASSY);
                level.setBlock(pos, (grassy ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }
}
