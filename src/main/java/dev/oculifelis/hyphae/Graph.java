package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The whole web of one level, saved with the level, so stage, piece size and mother handover always see every tree,
 * loaded or not. Also holds the thread work still queued and the work that could not reach an unloaded chunk, so both
 * survive a stop or a crash.
 */
public final class Graph {
    /** Thread work for one link left for an unloaded chunk: clear it, or lay it at stage. */
    public record Pending(boolean clear, long a, long b, int stage) {
        public static final Codec<Pending> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("clear").forGetter(Pending::clear),
                Codec.LONG.fieldOf("a").forGetter(Pending::a),
                Codec.LONG.fieldOf("b").forGetter(Pending::b),
                Codec.INT.optionalFieldOf("stage", -1).forGetter(Pending::stage)
        ).apply(i, Pending::new));

        boolean samePair(long x, long y) {
            return (a == x && b == y) || (a == y && b == x);
        }
    }

    /**
     * One link's queued thread work: clear it, or lay it at stage. only limits it to one chunk (saved work), or is ANY.
     * settings is not saved: work read back from disk uses the level's own.
     */
    record Work(boolean clear, long a, long b, int stage, long only, Settings settings) {
        static final long ANY = Long.MIN_VALUE;
        static final Codec<Work> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("clear").forGetter(Work::clear),
                Codec.LONG.fieldOf("a").forGetter(Work::a),
                Codec.LONG.fieldOf("b").forGetter(Work::b),
                Codec.INT.optionalFieldOf("stage", -1).forGetter(Work::stage),
                Codec.LONG.optionalFieldOf("only", ANY).forGetter(Work::only)
        ).apply(i, (clear, a, b, stage, only) -> new Work(clear, a, b, stage, only, null)));

        private Key key(boolean clearing) {
            return new Key(clearing, Math.min(a, b), Math.max(a, b), only);
        }
    }

    private record Key(boolean clear, long low, long high, long only) {}

    private record ChunkWork(long chunk, List<Pending> work) {
        static final Codec<ChunkWork> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("chunk").forGetter(ChunkWork::chunk),
                Pending.CODEC.listOf().fieldOf("work").forGetter(ChunkWork::work)
        ).apply(i, ChunkWork::new));
    }

    public static final MapCodec<Graph> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Web.Node.CODEC.listOf().optionalFieldOf("nodes", List.of()).forGetter(g -> List.copyOf(g.nodes.values())),
            ChunkWork.CODEC.listOf().optionalFieldOf("pending", List.of()).forGetter(g -> {
                List<ChunkWork> out = new ArrayList<>();
                g.pending.forEach((k, v) -> { if (!v.isEmpty()) out.add(new ChunkWork(k, List.copyOf(v))); });
                return out;
            }),
            RotSite.CODEC.listOf().optionalFieldOf("rot", List.of()).forGetter(g -> List.copyOf(g.sites.values())),
            Work.CODEC.listOf().optionalFieldOf("queue", List.of()).forGetter(g -> List.copyOf(g.queue.values()))
    ).apply(i, Graph::new));

    final Map<Long, Web.Node> nodes = new LinkedHashMap<>();
    final Map<Long, List<Pending>> pending = new HashMap<>();
    /** Thread work waiting for its turn, in order, with at most one clear and one lay of each link. */
    private final LinkedHashMap<Key, Work> queue = new LinkedHashMap<>();
    /** Roots per chunk key, rebuilt from nodes; not saved. */
    private final Map<Long, Set<Long>> byChunk = new HashMap<>();
    /** Rotting things on the web, by position. */
    final Map<Long, RotSite> sites = new LinkedHashMap<>();
    /** Rotting things per chunk key, rebuilt from sites; not saved. */
    private final Map<Long, Set<Long>> sitesByChunk = new HashMap<>();

    public Graph() {}

    private Graph(List<Web.Node> nodes, List<ChunkWork> pending, List<RotSite> rot, List<Work> queue) {
        for (Web.Node n : nodes) put(n);
        for (ChunkWork w : pending) this.pending.put(w.chunk(), new ArrayList<>(w.work()));
        for (RotSite r : rot) putSite(r);
        for (Work w : queue) this.queue.put(w.key(w.clear()), w);
    }

    /**
     * Queues work last. It takes the place of the same work queued earlier: a clear undoes every earlier lay of its link,
     * and a lay covers an earlier lay but keeps a clear before it.
     */
    void queue(Work w) {
        queue.remove(w.key(false));
        if (w.clear()) queue.remove(w.key(true));
        queue.put(w.key(w.clear()), w);
    }

    /** Queues saved work first, before anything newer. */
    void queueFirst(Work w) {
        queue.putFirst(w.key(w.clear()), w);
    }

    /** The next work to do, taken out of the queue; null when there is none. */
    Work next() {
        Map.Entry<Key, Work> first = queue.pollFirstEntry();
        return first == null ? null : first.getValue();
    }

    int queued() {
        return queue.size();
    }

    public static long chunkOf(long root) {
        return ChunkPos.pack(BlockPos.of(root));
    }

    public Web.Node get(long root) {
        return nodes.get(root);
    }

    public void put(Web.Node n) {
        if (nodes.put(n.root(), n) == null) byChunk.computeIfAbsent(chunkOf(n.root()), k -> new LinkedHashSet<>()).add(n.root());
    }

    /** The roots of every tree in the web, as they are now. */
    public Set<Long> roots() {
        return Set.copyOf(nodes.keySet());
    }

    public void remove(long root) {
        if (nodes.remove(root) == null) return;
        Set<Long> in = byChunk.get(chunkOf(root));
        if (in != null && in.remove(root) && in.isEmpty()) byChunk.remove(chunkOf(root));
    }

    public Set<Long> inChunk(long chunk) {
        return byChunk.getOrDefault(chunk, Set.of());
    }

    /** Records work for chunk. A clear replaces all earlier work on the link; a lay replaces earlier lays but keeps a clear before it. */
    public void addPending(long chunk, Pending p) {
        List<Pending> list = pending.computeIfAbsent(chunk, k -> new ArrayList<>());
        if (p.clear()) list.removeIf(q -> q.samePair(p.a(), p.b()));
        else list.removeIf(q -> !q.clear() && q.samePair(p.a(), p.b()));
        list.add(p);
    }

    public boolean hasPending(long chunk) {
        return pending.containsKey(chunk);
    }

    public List<Pending> takePending(long chunk) {
        List<Pending> list = pending.remove(chunk);
        return list == null ? List.of() : list;
    }

    public RotSite site(long pos) {
        return sites.get(pos);
    }

    public void putSite(RotSite r) {
        if (sites.put(r.pos(), r) == null) sitesByChunk.computeIfAbsent(chunkOf(r.pos()), k -> new LinkedHashSet<>()).add(r.pos());
    }

    public void removeSite(long pos) {
        if (sites.remove(pos) == null) return;
        Set<Long> in = sitesByChunk.get(chunkOf(pos));
        if (in != null && in.remove(pos) && in.isEmpty()) sitesByChunk.remove(chunkOf(pos));
    }

    public Set<Long> sitesInChunk(long chunk) {
        return sitesByChunk.getOrDefault(chunk, Set.of());
    }

    public java.util.Collection<RotSite> sites() {
        return sites.values();
    }
}
