package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Mating types on web trees, and how strong a set of web trees is on a rotting thing (their vigour and kind). */
public final class Breeding {
    private static final String SPECIES_GENE = "complicated_trees:species";

    private Breeding() {}

    public static Optional<Registry<MatingType>> types(ServerLevel level) {
        return Config.mating() ? level.registryAccess().lookup(Hyphae.MATING_TYPE) : Optional.empty();
    }

    /** Every mating type id, in a stable order. */
    public static List<Identifier> typeIds(ServerLevel level) {
        return types(level).map(r -> r.keySet().stream().sorted(Comparator.comparing(Identifier::toString)).toList()).orElse(List.of());
    }

    public static Optional<MatingType> type(ServerLevel level, Identifier id) {
        return types(level).flatMap(r -> r.getOptional(id));
    }

    /** A mating type picked at random, or none when there are no types. */
    public static Optional<Identifier> randomType(ServerLevel level, RandomSource random) {
        return pick(typeIds(level), random);
    }

    /**
     * The mating type a tree takes as it joins. A spore brings a new strain, so its tree takes a random type; a tree
     * that joins by growing next to the web takes the type of the tree it is nearest to, until a spore changes it.
     */
    static Optional<Identifier> typeOnJoin(ServerLevel level, boolean spore, Optional<Web.Node> nearest) {
        if (!Config.mating()) return Optional.empty();
        if (!spore && nearest.isPresent() && nearest.get().mating().isPresent()) return nearest.get().mating();
        return randomType(level, level.getRandom());
    }

    /** A type for a tree a spore is used on again: one that fuses with its current type, else any other; none when there is no other. */
    static Optional<Identifier> otherType(ServerLevel level, Optional<Identifier> current, RandomSource random) {
        if (current.isEmpty()) return randomType(level, random);
        List<Identifier> others = typeIds(level).stream().filter(t -> !t.equals(current.get())).toList();
        List<Identifier> fusing = others.stream().filter(t -> fuses(level, t, current.get())).toList();
        return pick(fusing.isEmpty() ? others : fusing, random);
    }

    /** The type of a child that the tree beside partner takes up: always one that fuses with partner's, so the pair stays a pair. */
    static Optional<Identifier> childType(ServerLevel level, Identifier partner, RandomSource random) {
        return pick(typeIds(level).stream().filter(t -> fuses(level, t, partner)).toList(), random);
    }

    private static Optional<Identifier> pick(List<Identifier> ids, RandomSource random) {
        return ids.isEmpty() ? Optional.empty() : Optional.of(ids.get(random.nextInt(ids.size())));
    }

    /** Whether strains of types a and b fuse: never the same type, and each must allow the other. */
    public static boolean fuses(ServerLevel level, Identifier a, Identifier b) {
        if (a.equals(b)) return false;
        Optional<MatingType> ta = type(level, a), tb = type(level, b);
        return ta.isPresent() && tb.isPresent() && ta.get().lists(b) && tb.get().lists(a);
    }

    /** A mating type's name: the lang key hyphae.mating.<ns>.<name>, else its name. */
    public static net.minecraft.network.chat.Component typeName(Identifier id) {
        return net.minecraft.network.chat.Component.translatableWithFallback("hyphae.mating." + id.getNamespace() + "." + id.getPath(), id.getPath());
    }

    /** Sets a tree's mating type (commands, tests and packs that seed webs). */
    public static void setType(ServerLevel level, long root, Identifier type) {
        WebGraph.node(level, root).ifPresent(n -> WebGraph.graph(level).put(n.withMating(Optional.of(type))));
    }

    // ---- vigour ---------------------------------------------------------------------------------------------

    /** The Complicated Trees species of each tracked tree, by root. Empty when Complicated Trees cannot be read. */
    static Map<Long, String> species(ServerLevel level) {
        Map<Long, String> out = new HashMap<>();
        try {
            Collection<dev.complicatedtrees.TreeWorld.Tree> trees = dev.complicatedtrees.TreeWorld.of(level).trees();
            for (dev.complicatedtrees.TreeWorld.Tree t : trees) {
                List<String> alleles = t.genome.genes().get(SPECIES_GENE);
                if (alleles != null && !alleles.isEmpty()) out.put(t.root, alleles.get(0));
            }
        } catch (LinkageError | RuntimeException e) {
            // an unexpected Complicated Trees build: kinds fall back to the root block
        }
        return out;
    }

    /** The vigour factor of the tree at root: its kind by species first, then by root block; 1 when no kind matches. */
    public static float kindFactor(ServerLevel level, long root, Map<Long, String> species) {
        Optional<Registry<TreeKind>> kinds = level.registryAccess().lookup(Hyphae.TREE_KIND);
        if (kinds.isEmpty()) return 1f;
        String sp = species.get(root);
        if (sp != null) {
            for (TreeKind k : kinds.get()) if (k.species().contains(sp)) return k.vigour();
        }
        BlockPos pos = BlockPos.of(root);
        if (!WebGraph.ready(level, pos)) return 1f;
        BlockState state = level.getBlockState(pos);
        for (TreeKind k : kinds.get()) {
            if (k.logs().isPresent() && k.logs().get().contains(state.typeHolder())) return k.vigour();
        }
        return 1f;
    }

    /** One tree's strength on a rotting thing: its vigour as a share of the cap, scaled by its kind. */
    public static float strength(ServerLevel level, Web.Node n, Settings s, Map<Long, String> species) {
        float share = s.maxVigour() <= 0 ? 0f : n.vigour() / s.maxVigour();
        return share * kindFactor(level, n.root(), species);
    }

    /** The power of trees on one rotting thing, 0 to 1: the mean of their strengths, capped at 1. */
    public static float power(ServerLevel level, List<Web.Node> trees, Settings s, Map<Long, String> species) {
        if (trees.isEmpty()) return 0f;
        float sum = 0f;
        for (Web.Node n : trees) sum += strength(level, n, s, species);
        return Math.max(0f, Math.min(1f, sum / trees.size()));
    }
}
