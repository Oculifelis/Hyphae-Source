package dev.oculifelis.hyphae;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Decay succession. A log lying on web ground, a log a spore is used on, or the remains of a mob that died near a web
 * becomes a rotting thing. While web trees reach it, it runs through its family's stages, fruiting that stage's fungi,
 * until it is gone and the ground under it is enriched. Where trees of two compatible mating types both reach it, their
 * strains fuse, faster with more vigour, and a child strain fruits there: now and then one of the family's rare fungi.
 */
public final class Rot {
    private static final Direction[] FACES = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction[] WALL_FIRST = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP};
    /** Where the rot pass left off in each level, so a small budget still reaches every site in turn. */
    private static final Map<ServerLevel, Integer> TURN = new IdentityHashMap<>();

    private Rot() {}

    public static Rules rules(ServerLevel level) {
        return level.registryAccess().lookup(Hyphae.RULES).flatMap(r -> r.getOptional(Hyphae.id("default"))).orElse(Rules.DEFAULT);
    }

    public static Optional<Registry<RotFamily>> families(ServerLevel level) {
        return Config.rot() ? level.registryAccess().lookup(Hyphae.ROT_FAMILY) : Optional.empty();
    }

    public static Optional<Fungus> fungus(ServerLevel level, Identifier id) {
        return level.registryAccess().lookup(Hyphae.FUNGUS).flatMap(r -> r.getOptional(id));
    }

    /** A fungus's name: the lang key hyphae.fungus.<ns>.<name>, else plain, which plainName gives on the server. */
    public static Component fungusName(Identifier id, String plain) {
        return Component.translatableWithFallback("hyphae.fungus." + id.getNamespace() + "." + id.getPath(), plain);
    }

    /** The name in a fungus's datapack entry, else its id. */
    public static String plainName(ServerLevel level, Identifier id) {
        return fungus(level, id).flatMap(Fungus::name).orElse(id.getPath());
    }

    private static List<Map.Entry<Identifier, RotFamily>> sorted(Registry<RotFamily> r) {
        List<Map.Entry<Identifier, RotFamily>> out = new ArrayList<>();
        for (Identifier id : r.keySet()) r.getOptional(id).ifPresent(f -> out.add(Map.entry(id, f)));
        out.sort(Comparator.comparing(e -> e.getKey().toString()));
        return out;
    }

    /** The wood family that rots state, if any. */
    public static Optional<Identifier> familyFor(ServerLevel level, BlockState state) {
        if (!Config.rotWood()) return Optional.empty();
        return families(level).flatMap(r -> sorted(r).stream()
                .filter(e -> e.getValue().blocks().isPresent() && e.getValue().blocks().get().contains(state.typeHolder()))
                .map(Map.Entry::getKey).findFirst());
    }

    /** The mob family that rots the remains of type: the one that names it, else the fallback. None for mobs that leave no remains. */
    public static Optional<Identifier> familyFor(ServerLevel level, EntityType<?> type) {
        if (!Config.rotCorpses()) return Optional.empty();
        Holder<EntityType<?>> holder = BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(type);
        if (holder.is(Hyphae.LEAVES_NO_REMAINS)) return Optional.empty();
        return families(level).flatMap(r -> {
            List<Map.Entry<Identifier, RotFamily>> all = sorted(r);
            Optional<Identifier> named = all.stream()
                    .filter(e -> e.getValue().entities().isPresent() && e.getValue().entities().get().contains(holder))
                    .map(Map.Entry::getKey).findFirst();
            return named.or(() -> all.stream().filter(e -> e.getValue().fallback() && e.getValue().corpse())
                    .map(Map.Entry::getKey).findFirst());
        });
    }

    // ---- colonisers -----------------------------------------------------------------------------------------

    /** The web trees whose roots reach pos, nearest first, at most the rules' colonisers. */
    public static List<Web.Node> colonisers(ServerLevel level, BlockPos pos, Rules rules) {
        Graph g = WebGraph.graph(level);
        int r = rules.reach();
        long r2 = (long) r * r;
        List<Web.Node> out = new ArrayList<>();
        for (int cx = (pos.getX() - r) >> 4; cx <= (pos.getX() + r) >> 4; cx++) {
            for (int cz = (pos.getZ() - r) >> 4; cz <= (pos.getZ() + r) >> 4; cz++) {
                for (long root : g.inChunk(ChunkPos.pack(cx, cz))) {
                    Web.Node n = g.get(root);
                    if (n != null && BlockPos.of(root).distSqr(pos) <= r2) out.add(n);
                }
            }
        }
        out.sort(Comparator.comparingDouble((Web.Node n) -> BlockPos.of(n.root()).distSqr(pos)).thenComparingLong(Web.Node::root));
        return out.size() > rules.colonisers() ? List.copyOf(out.subList(0, rules.colonisers())) : out;
    }

    // ---- starting -------------------------------------------------------------------------------------------

    /** Starts family rotting at pos when a web reaches it and the chunk has room. fresh: the block was just put there, so rot saved there is over. */
    private static Optional<RotSite> start(ServerLevel level, BlockPos pos, Identifier family, boolean fresh) {
        Graph g = WebGraph.graph(level);
        long key = pos.asLong();
        RotSite have = g.site(key);
        if (have != null && !fresh && have.family().equals(family)) return Optional.of(have);
        if (have != null) end(level, have, false, null);
        Rules rules = rules(level);
        if (colonisers(level, pos, rules).isEmpty()) return Optional.empty();
        if (g.sitesInChunk(Graph.chunkOf(key)).size() >= rules.perChunk()) return Optional.empty();
        RotSite site = new RotSite(key, family);
        g.putSite(site);
        return Optional.of(site);
    }

    /** A log at pos starts rotting when it lies on its side on web ground (or anywhere, with force: a spore used on it). */
    public static Optional<RotSite> startLog(ServerLevel level, BlockPos pos, boolean force) {
        BlockState state = level.getBlockState(pos);
        // the cheap checks first: this runs for every block an entity places
        if (!force) {
            boolean lying = state.hasProperty(RotatedPillarBlock.AXIS) && state.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
            if (!lying || !webGround(level.getBlockState(pos.below()))) return Optional.empty();
        }
        Optional<Identifier> family = familyFor(level, state);
        if (family.isEmpty() || WebGraph.node(level, pos.asLong()).isPresent()) return Optional.empty();
        return start(level, pos, family.get(), !force);
    }

    private static boolean webGround(BlockState state) {
        return state.is(Hyphae.ROT_GROUND) || state.is(Hyphae.WEBBED_SOIL.get()) || state.is(Hyphae.WEBBED_SOIL_DENSE.get());
    }

    /** How far below a mob that dies in the air its remains can land. */
    private static final int FALL = 8;

    /** Where the remains of a mob that died at pos come to lie: the first free spot on solid ground, never in water or lava. */
    private static Optional<BlockPos> settle(ServerLevel level, BlockPos pos, BlockState remains) {
        // a mob on farmland or a path stands inside that block, so its remains lie in the one above
        BlockPos at = free(level.getBlockState(pos)) ? pos : pos.above();
        for (int i = 0; i <= FALL && free(level.getBlockState(at)); i++, at = at.below()) {
            if (remains.canSurvive(level, at)) return Optional.of(at);
        }
        return Optional.empty();
    }

    private static boolean free(BlockState state) {
        return Threads.covers(state) || Threads.ownThread(state);
    }

    /** A mob that died at died, near a web, leaves remains there for the web to rot. */
    public static Optional<RotSite> startRemains(ServerLevel level, BlockPos died, EntityType<?> type) {
        if (Hyphae.REMAINS == null) return Optional.empty();
        Optional<Identifier> family = familyFor(level, type);
        if (family.isEmpty()) return Optional.empty();
        BlockState remains = Hyphae.REMAINS.get().defaultBlockState();
        Optional<BlockPos> spot = settle(level, died, remains);
        if (spot.isEmpty()) return Optional.empty();
        BlockPos pos = spot.get();
        if (colonisers(level, pos, rules(level)).isEmpty()) return Optional.empty();
        if (!level.setBlock(pos, remains, Block.UPDATE_ALL)) return Optional.empty();
        Optional<RotSite> site = start(level, pos, family.get(), true);
        if (site.isEmpty()) level.removeBlock(pos, false);
        return site;
    }

    // ---- events ---------------------------------------------------------------------------------------------

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) startLog(level, event.getPos(), false);
    }

    /** Runs with a mob's drops: that is after a death is final, so a villager turned into a zombie leaves none. */
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead instanceof Player) && dead.level() instanceof ServerLevel level && level.getGameRules().get(GameRules.MOB_DROPS)) {
            startRemains(level, dead.blockPosition(), dead.getType());
        }
    }

    /** The rotting thing at pos was dug up: its rot is over. */
    static void broken(ServerLevel level, BlockPos pos) {
        RotSite site = WebGraph.graph(level).site(pos.asLong());
        if (site != null) end(level, site, false, null);
    }

    public static void onTick(LevelTickEvent.Post event) {
        // while time is frozen this event still fires with the game time standing still
        if (!(event.getLevel() instanceof ServerLevel level) || !level.tickRateManager().runsNormally()) return;
        Rules rules = rules(level);
        if (level.getGameTime() % rules.every() != 0) return;
        pass(level, rules);
    }

    public static void stopped() {
        TURN.clear();
    }

    // ---- the rot pass ---------------------------------------------------------------------------------------

    /** One pass: up to budget rotting things in ticking chunks each move on by every ticks, or by more when there are more than budget, so each keeps its pace. */
    public static void pass(ServerLevel level, Rules rules) {
        Graph g = WebGraph.graph(level);
        if (g.sites().isEmpty()) return;
        List<Long> all = new ArrayList<>(g.sites.keySet());
        int from = TURN.getOrDefault(level, 0) % all.size();
        int done = 0;
        int i = 0;
        int ticking = 0;
        for (long key : all) if (Threads.ticking(level, Graph.chunkOf(key))) ticking++;
        int ticks = Math.round(rules.every() * Math.max(1f, ticking / (float) rules.budget()));
        Map<Long, String> species = null;
        for (; i < all.size() && done < rules.budget(); i++) {
            long key = all.get((from + i) % all.size());
            // only where blocks tick, so the fruits beside it and the ground under it are fully loaded too
            if (!Threads.ticking(level, Graph.chunkOf(key))) continue;
            if (species == null) species = Breeding.species(level);
            step(level, key, ticks, rules, species);
            done++;
        }
        TURN.put(level, from + i);
    }

    /** Moves the rotting thing at pos on by ticks. Public for tests. */
    public static void advance(ServerLevel level, BlockPos pos, int ticks) {
        step(level, pos.asLong(), ticks, rules(level), Breeding.species(level));
    }

    static void step(ServerLevel level, long key, int ticks, Rules rules, Map<Long, String> species) {
        Graph g = WebGraph.graph(level);
        RotSite site = g.site(key);
        if (site == null) return;
        BlockPos pos = BlockPos.of(key);
        Optional<RotFamily> fam = families(level).flatMap(r -> r.getOptional(site.family()));
        if (fam.isEmpty() || site.stage() >= fam.get().stages().size() || !groupOn(fam.get()) || !substrate(level, pos, fam.get())) {
            end(level, site, false, null);
            return;
        }
        RotFamily family = fam.get();
        List<Web.Node> trees = colonisers(level, pos, rules);
        if (trees.isEmpty()) return;
        RotFamily.Stage stage = family.stages().get(site.stage());
        RandomSource random = level.getRandom();

        RotSite now = site;
        if (now.fruits().stream().allMatch(RotSite.Fruit::child)) now = fruitWild(level, now, family, stage, trees.get(0), random);

        int fusion = now.fusion();
        Optional<Web.Node[]> pair = Config.fusion() ? fusingPair(level, trees) : Optional.empty();
        if (pair.isPresent() && now.children() < rules.fusionsPerStage()) {
            float power = Breeding.power(level, List.of(pair.get()), WebGraph.settings(level), species);
            fusion += Math.round(ticks * rules.speed(power));
            now = now.withProgress(now.progress(), fusion);
            if (fusion >= rules.fusionTicks()) now = fuse(level, now, family, stage, pair.get(), power, rules, random);
        }

        int progress = now.progress() + ticks;
        if (progress < stage.ticks()) {
            g.putSite(now.withProgress(progress, now.fusion()));
            return;
        }
        if (site.stage() + 1 >= family.stages().size()) {
            end(level, now, true, family);
        } else {
            clearFruits(level, now, false);
            g.putSite(now.nextStage());
        }
    }

    /** Whether the config group of family is on. A saved rotting thing whose group was switched off stops. */
    static boolean groupOn(RotFamily family) {
        return family.corpse() ? Config.rotCorpses() : Config.rotWood();
    }

    /** Whether what rots at pos is still there. */
    static boolean substrate(ServerLevel level, BlockPos pos, RotFamily family) {
        if (!level.isLoaded(pos)) return true;
        BlockState state = level.getBlockState(pos);
        if (family.corpse()) return Hyphae.REMAINS != null && state.is(Hyphae.REMAINS.get());
        return family.blocks().isPresent() && family.blocks().get().contains(state.typeHolder());
    }

    /** The first pair of colonising trees whose mating types fuse. */
    static Optional<Web.Node[]> fusingPair(ServerLevel level, List<Web.Node> trees) {
        for (int a = 0; a < trees.size(); a++) {
            for (int b = a + 1; b < trees.size(); b++) {
                Web.Node na = trees.get(a), nb = trees.get(b);
                if (na.mating().isPresent() && nb.mating().isPresent() && Breeding.fuses(level, na.mating().get(), nb.mating().get())) {
                    return Optional.of(new Web.Node[]{na, nb});
                }
            }
        }
        return Optional.empty();
    }

    /** The stage's first fruiting body: the leading tree's own strain when it is one of this stage's or the family's rare fungi, else one of the stage's fungi. */
    private static RotSite fruitWild(ServerLevel level, RotSite site, RotFamily family, RotFamily.Stage stage, Web.Node lead, RandomSource random) {
        Identifier fungus = lead.strain().filter(f -> stage.fungi().contains(f) || family.rare().contains(f))
                .orElseGet(() -> stage.fungi().get(random.nextInt(stage.fungi().size())));
        return place(level, site, family, fungus, lead.mating(), false, family.rare().contains(fungus) && Config.rareGlow());
    }

    private static RotSite fuse(ServerLevel level, RotSite site, RotFamily family, RotFamily.Stage stage, Web.Node[] pair,
                                float power, Rules rules, RandomSource random) {
        boolean rare = !family.rare().isEmpty() && random.nextFloat() < rules.rare(power);
        List<Identifier> pool = rare ? family.rare() : stage.fungi();
        Identifier child = pool.get(random.nextInt(pool.size()));
        // the weaker parent takes up the child strain, with a mating type that still fuses with the stronger one's
        boolean first = pair[0].vigour() <= pair[1].vigour();
        Web.Node weak = pair[first ? 0 : 1], strong = pair[first ? 1 : 0];
        Optional<Identifier> type = strong.mating().flatMap(m -> Breeding.childType(level, m, random));
        RotSite out = place(level, site, family, child, type, true, rare && Config.rareGlow());
        if (out == site) out = site.withChild(new RotSite.Fruit(Long.MIN_VALUE, child, type, true));
        Graph g = WebGraph.graph(level);
        Web.Node current = g.get(weak.root());
        if (current != null) g.put(current.withStrain(Optional.of(child)).withMating(type.isPresent() ? type : current.mating()));
        BlockPos pos = BlockPos.of(site.pos());
        if (Hyphae.WISP != null) {
            level.sendParticles(Hyphae.WISP.get(), pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 12, 0.4, 0.3, 0.4, 0.01);
        }
        return out;
    }

    /**
     * Places a fruiting body on a free face of a rotting log, sides first for shapes that grow from sides, or on top of a
     * mob's remains and then on the ground around them. The web's own threads give way when no spot is empty. A
     * fusion's child is counted even with no room. glow is the default the fungus's own glow setting overrides.
     */
    private static RotSite place(ServerLevel level, RotSite site, RotFamily family, Identifier fungus, Optional<Identifier> mating, boolean child,
                                 boolean glow) {
        BlockPos pos = BlockPos.of(site.pos());
        Optional<Fungus> f = fungus(level, fungus);
        Fungus.Shape shape = f.map(Fungus::shape).orElse(Fungus.Shape.DOMED_CAP);
        boolean glows = f.flatMap(Fungus::glow).orElse(glow);
        if (Hyphae.FRUIT == null) return site;
        for (boolean overThreads : new boolean[]{false, true}) for (Direction side : shape.wall() && !family.corpse() ? WALL_FIRST : FACES) {
            BlockPos at = pos.relative(side);
            if (!level.isLoaded(at) || site.fruitAt(at.asLong()).isPresent()) continue;
            BlockState there = level.getBlockState(at);
            if (!there.isAir() && !(overThreads && Threads.ownThread(there))) continue;
            Direction face = side;
            if (family.corpse()) {
                face = side == Direction.UP ? Direction.DOWN : Direction.UP;
                if (side != Direction.UP && !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
            }
            BlockState state = Hyphae.FRUIT.get().defaultBlockState()
                    .setValue(FruitBlock.FACE, face)
                    .setValue(FruitBlock.SHAPE, shape)
                    .setValue(FruitBlock.GLOW, glows)
                    .setValue(FruitBlock.CAP, f.map(Fungus::cap).orElse(net.minecraft.world.item.DyeColor.BROWN))
                    .setValue(FruitBlock.GILLS, mating.flatMap(m -> Breeding.type(level, m)).map(MatingType::gills)
                            .orElse(net.minecraft.world.item.DyeColor.WHITE));
            level.setBlock(at, state, Block.UPDATE_ALL);
            RotSite.Fruit fruit = new RotSite.Fruit(at.asLong(), fungus, mating, child);
            if (child) return site.withChild(fruit);
            List<RotSite.Fruit> fruits = new ArrayList<>(site.fruits());
            fruits.add(fruit);
            return site.withFruits(fruits);
        }
        return site;
    }

    /** Takes the fruiting bodies away, the children of a fusion only with children set, and lets threads close the gaps. */
    private static void clearFruits(ServerLevel level, RotSite site, boolean children) {
        List<BlockPos> gone = new ArrayList<>();
        if (children) gone.add(BlockPos.of(site.pos()));
        for (RotSite.Fruit f : site.fruits()) {
            if (f.pos() == Long.MIN_VALUE || f.child() && !children) continue;
            BlockPos at = BlockPos.of(f.pos());
            if (Hyphae.FRUIT != null && level.isLoaded(at) && level.getBlockState(at).is(Hyphae.FRUIT.get())) {
                level.removeBlock(at, false);
                gone.add(at);
            }
        }
        Threads.mendAt(level, gone);
    }

    /** The rotting thing is gone. Rotted all the way, it leaves nothing, and web ground under it is enriched. */
    private static void end(ServerLevel level, RotSite site, boolean rotted, RotFamily family) {
        WebGraph.graph(level).removeSite(site.pos());
        clearFruits(level, site, true);
        if (!rotted) return;
        BlockPos pos = BlockPos.of(site.pos());
        level.removeBlock(pos, false);
        BlockPos below = pos.below();
        if (family.enrich().isPresent() && level.getBlockState(below).is(Hyphae.ROT_GROUND)) {
            level.setBlock(below, family.enrich().get().defaultBlockState(), Block.UPDATE_ALL);
        }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPORE_BLOSSOM_AIR, pos.getX() + 0.5, pos.getY() + 0.3,
                pos.getZ() + 0.5, 8, 0.4, 0.2, 0.4, 0.0);
    }

    /** The fruiting body at pos, if a rotting thing nearby placed it. */
    public static Optional<RotSite.Fruit> fruitAt(ServerLevel level, BlockPos pos) {
        Graph g = WebGraph.graph(level);
        long key = pos.asLong();
        for (Direction face : FACES) {
            RotSite s = g.site(pos.relative(face.getOpposite()).asLong());
            if (s != null) {
                Optional<RotSite.Fruit> f = s.fruitAt(key);
                if (f.isPresent()) return f;
            }
        }
        return Optional.empty();
    }
}
