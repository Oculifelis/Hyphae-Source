package dev.oculifelis.hyphae.test;

import dev.complicatedtrees.Genome;
import dev.complicatedtrees.TreeWorld;
import dev.oculifelis.hyphae.Breeding;
import dev.oculifelis.hyphae.Config;
import dev.oculifelis.hyphae.FruitBlock;
import dev.oculifelis.hyphae.Fungus;
import dev.oculifelis.hyphae.Graph;
import dev.oculifelis.hyphae.MatingType;
import dev.oculifelis.hyphae.Hyphae;
import dev.oculifelis.hyphae.Rot;
import dev.oculifelis.hyphae.RotFamily;
import dev.oculifelis.hyphae.RotSite;
import dev.oculifelis.hyphae.Rules;
import dev.oculifelis.hyphae.Settings;
import dev.oculifelis.hyphae.SporeItem;
import dev.oculifelis.hyphae.ThreadBlock;
import dev.oculifelis.hyphae.Threads;
import dev.oculifelis.hyphae.Web;
import dev.oculifelis.hyphae.WebGraph;
import dev.oculifelis.hyphae.WebbedSoilBlock;
import dev.oculifelis.hyphae.compat.WebReadout;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Link on grow, unlink on cut, mother handover, no ticking, the Jade readout and the soil blend. Each test has its own environment so the batches run
 * one after another. They still share one level and so one web, and their areas stand closer together than trees link, so each
 * test starts from an empty web: a tree left standing by a failed test would join the next one's and change its stage.
 */
public final class HyphaeGameTests {
    private static final DeferredRegister<Consumer<GameTestHelper>> FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, Hyphae.MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = Map.ofEntries(
            Map.entry("link_on_grow", HyphaeGameTests::linkOnGrow),
            Map.entry("unlink_on_cut", HyphaeGameTests::unlinkOnCut),
            Map.entry("mother_handover", HyphaeGameTests::motherHandover),
            Map.entry("no_ticking", HyphaeGameTests::noTicking),
            Map.entry("web_readout", HyphaeGameTests::webReadout),
            Map.entry("soil_blend", HyphaeGameTests::soilBlend),
            Map.entry("thread_blocks", HyphaeGameTests::threadBlocks),
            Map.entry("web_threads", HyphaeGameTests::webThreads),
            Map.entry("web_wisps", HyphaeGameTests::webWisps),
            Map.entry("web_soil", HyphaeGameTests::webSoil),
            Map.entry("web_fading", HyphaeGameTests::webFading),
            Map.entry("fading_off_axis", HyphaeGameTests::fadingOffAxis),
            Map.entry("orphan_root_gone", HyphaeGameTests::orphanRootGone),
            Map.entry("spore_rejects_stale_tree", HyphaeGameTests::sporeRejectsStaleTree),
            Map.entry("orphan_trunk_cut", HyphaeGameTests::orphanTrunkCut),
            Map.entry("orphan_untracked_cut", HyphaeGameTests::orphanUntrackedCut),
            Map.entry("lay_spread", HyphaeGameTests::laySpread),
            Map.entry("unloaded_web", HyphaeGameTests::unloadedWeb),
            Map.entry("saved_work_order", HyphaeGameTests::savedWorkOrder),
            Map.entry("large_stored_web", HyphaeGameTests::largeStoredWeb),
            Map.entry("large_web_cut", HyphaeGameTests::largeWebCut),
            Map.entry("soil_is_dirt", HyphaeGameTests::soilIsDirt),
            Map.entry("vigour_grows", HyphaeGameTests::vigourGrows),
            Map.entry("config_groups", HyphaeGameTests::configGroups),
            Map.entry("settings_ranges", HyphaeGameTests::settingsRanges));
    /** Breeding and rot tests, each needing the config groups named beside it. */
    private static final Map<String, Consumer<GameTestHelper>> BREEDING = Map.ofEntries(
            Map.entry("mating_types_data", HyphaeGameTests::matingTypesData),
            Map.entry("growth_takes_type", HyphaeGameTests::growthTakesType),
            Map.entry("tree_kind_vigour", HyphaeGameTests::treeKindVigour),
            Map.entry("rot_codec", HyphaeGameTests::rotCodec));
    private static final Map<String, Consumer<GameTestHelper>> ROT_WOOD = Map.ofEntries(
            Map.entry("family_data", HyphaeGameTests::familyData),
            Map.entry("rot_wood_site", HyphaeGameTests::rotWoodSite),
            Map.entry("rot_needs_web", HyphaeGameTests::rotNeedsWeb),
            Map.entry("spore_starts_rot", HyphaeGameTests::sporeStartsRot),
            Map.entry("grown_web_breeds", HyphaeGameTests::grownWebBreeds),
            Map.entry("pair_keeps_fusing", HyphaeGameTests::pairKeepsFusing),
            Map.entry("children_stay", HyphaeGameTests::childrenStay),
            Map.entry("fresh_log_starts_over", HyphaeGameTests::freshLogStartsOver),
            Map.entry("fusion_child", HyphaeGameTests::fusionChild),
            Map.entry("no_fusion_same_type", HyphaeGameTests::noFusionSameType),
            Map.entry("vigour_speeds_fusion", HyphaeGameTests::vigourSpeedsFusion));
    private static final Map<String, Consumer<GameTestHelper>> ROT_CORPSES = Map.ofEntries(
            Map.entry("corpse_families", HyphaeGameTests::corpseFamilies),
            Map.entry("corpse_rot", HyphaeGameTests::corpseRot),
            Map.entry("remains_land", HyphaeGameTests::remainsLand),
            Map.entry("remains_need_drops", HyphaeGameTests::remainsNeedDrops),
            Map.entry("remains_keep_water", HyphaeGameTests::remainsKeepWater));
    private static final BlockPos A = new BlockPos(1, 1, 1), B = new BlockPos(4, 1, 4), C = new BlockPos(1, 1, 5);

    private HyphaeGameTests() {}

    public static void register(IEventBus bus) {
        Map<String, Consumer<GameTestHelper>> all = new java.util.LinkedHashMap<>(TESTS);
        if (Config.fusion() && Config.rot()) all.putAll(BREEDING);
        if (Config.fusion() && Config.rotWood()) all.putAll(ROT_WOOD);
        if (Config.rotCorpses()) all.putAll(ROT_CORPSES);
        all.forEach((name, fn) -> FUNCTIONS.register(name, () -> h -> {
            emptyWeb(h.getLevel(), name);
            fn.accept(h);
        }));
        FUNCTIONS.register(bus);
        bus.addListener((RegisterGameTestsEvent event) -> all.keySet().forEach(name -> {
            Holder<TestEnvironmentDefinition<?>> env = event.registerEnvironment(Hyphae.id("env_" + name), new TestEnvironmentDefinition.AllOf(List.of()));
            int timeout = name.equals("no_ticking") || name.equals("unloaded_web") ? 400 : name.equals("orphan_untracked_cut") ? 240 : name.startsWith("orphan") ? 160 : 200;
            event.registerTest(Hyphae.id(name), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, Hyphae.id(name)),
                    new TestData<>(env, Hyphae.id("empty7"), timeout, 0, true)));
        }));
    }

    /** Takes out every tree, rotting thing and piece of saved work earlier tests left, and says so in the log. */
    private static void emptyWeb(ServerLevel level, String name) {
        Graph g = WebGraph.graph(level);
        Set<Long> roots = g.roots();
        if (!roots.isEmpty() || !g.sites().isEmpty()) {
            LogUtils.getLogger().warn("{}: clearing {} trees {} and {} rotting things left by an earlier test", name, roots.size(),
                    roots.stream().map(BlockPos::of).toList(), g.sites().size());
        }
        for (long root : roots) WebGraph.unlink(level, root, WebGraph.settings(level));
        Threads.drain(level);
        level.setData(Hyphae.WEB, new Graph());
    }

    private static Genome genome() {
        return new Genome(Map.of("complicated_trees:species", List.of("complicated_trees:oak", "complicated_trees:oak")), false);
    }

    /** Grows a Complicated Trees tree at rel the way its growth code does, with a log at the root. */
    private static BlockPos grow(GameTestHelper h, BlockPos rel) {
        h.setBlock(rel, Blocks.OAK_LOG);
        BlockPos abs = h.absolutePos(rel);
        TreeWorld.of(h.getLevel()).grown(abs, genome(), Set.of(), Set.of(abs.asLong()));
        Threads.drain(h.getLevel());
        return abs;
    }

    private static BlockPos start(GameTestHelper h, BlockPos rel) {
        h.setBlock(rel, Blocks.OAK_LOG);
        BlockPos abs = h.absolutePos(rel);
        h.assertTrue(joined(h, abs, Settings.DEFAULT, true), "a spore starts a web at " + rel);
        return abs;
    }

    private static Web.Node node(GameTestHelper h, BlockPos abs) {
        Web.Node n = WebGraph.node(h.getLevel(), abs.asLong()).orElse(null);
        h.assertTrue(n != null, "a node at " + abs);
        return n;
    }

    private static void clear(ServerLevel level, BlockPos... roots) {
        for (BlockPos r : roots) WebGraph.unlink(level, r.asLong(), Settings.DEFAULT);
        Threads.drain(level);
    }

    /** Joins and finishes the queued thread work, so the blocks can be checked at once. */
    private static boolean joined(GameTestHelper h, BlockPos abs, Settings s, boolean start) {
        boolean in = WebGraph.join(h.getLevel(), abs, s, start).isPresent();
        Threads.drain(h.getLevel());
        return in;
    }

    /** Unlinks and finishes the queued thread work. */
    private static void unlink(GameTestHelper h, BlockPos abs, Settings s) {
        WebGraph.unlink(h.getLevel(), abs.asLong(), s);
        Threads.drain(h.getLevel());
    }

    public static void linkOnGrow(GameTestHelper h) {
        BlockPos a = start(h, A);
        h.assertTrue(node(h, a).mother(), "the first tree of a web is its mother");
        BlockPos b = grow(h, B);
        Web.Node nb = node(h, b);
        h.assertTrue(nb.links().contains(a.asLong()), "a tree grown in range links to the web");
        h.assertTrue(node(h, a).links().contains(b.asLong()), "the link is stored on both ends");
        h.assertTrue(!nb.mother(), "a joining tree is not a mother");
        clear(h.getLevel(), a, b);
        BlockPos far = grow(h, C);
        h.assertTrue(WebGraph.node(h.getLevel(), far.asLong()).isEmpty(), "a tree with no web in range stays plain");
        h.succeed();
    }

    public static void unlinkOnCut(GameTestHelper h) {
        BlockPos a = start(h, A);
        BlockPos b = grow(h, B);
        FakePlayerFactory.getMinecraft(h.getLevel()).gameMode.destroyBlock(b);
        Threads.drain(h.getLevel());
        h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isEmpty(), "cutting the root removes the node");
        h.assertTrue(node(h, a).links().isEmpty(), "the cut tree's link is gone from its neighbour");
        clear(h.getLevel(), a);
        h.succeed();
    }

    public static void motherHandover(GameTestHelper h) {
        BlockPos a = start(h, A);
        BlockPos b = grow(h, B);
        BlockPos c = grow(h, C);
        h.assertTrue(node(h, c).links().containsAll(List.of(a.asLong(), b.asLong())), "a third tree links to both");
        unlink(h, a, Settings.DEFAULT);
        Web.Node nb = node(h, b), nc = node(h, c);
        h.assertTrue(nb.mother() && !nc.mother(), "the oldest survivor is the new mother");
        float expected = Settings.DEFAULT.startVigour() - Settings.DEFAULT.fallDrop();
        h.assertTrue(nb.vigour() == expected && nc.vigour() == expected, "the mother's fall drops vigour once, got " + nb.vigour() + " and " + nc.vigour());
        clear(h.getLevel(), b, c);
        h.succeed();
    }

    public static void noTicking(GameTestHelper h) {
        long passes = WebGraph.PASSES.get();
        long visits = WebGraph.VISITS.get();
        h.runAfterDelay(210, () -> {
            long ran = WebGraph.PASSES.get() - passes;
            h.assertTrue(ran >= 1 && ran <= 6, "sharing runs only on the 200-tick cleanup, ran " + ran + " passes");
            h.assertTrue(WebGraph.VISITS.get() == visits, "no node is visited while nothing is linked, visited " + (WebGraph.VISITS.get() - visits));
            h.succeed();
        });
    }

    public static void webReadout(GameTestHelper h) {
        BlockPos a = grow(h, A);
        h.assertTrue(joined(h, a, Settings.DEFAULT, true), "a spore starts a web on a grown tree");
        BlockPos b = grow(h, B);
        WebReadout.Info info = WebReadout.find(h.getLevel(), a).orElse(null);
        h.assertTrue(info != null, "a linked tree has a readout");
        h.assertTrue(info.size() == 2 && info.links() == 1 && info.mother(), "readout shows 2 trees, 1 link, mother, got " + info);
        h.assertTrue(info.max() > 0 && info.vigour() <= info.max(), "vigour sits under its cap, got " + info);
        Settings live = WebGraph.settings(h.getLevel());
        h.assertTrue(info.stage() == live.stageFor(2) && info.stages() == live.threads().size()
                && (info.stage() < 0 || !info.stageBlock().isEmpty()), "readout shows the web's stage, got " + info);
        WebReadout.Info other = WebReadout.find(h.getLevel(), b).orElse(null);
        h.assertTrue(other != null && !other.mother() && other.size() == 2, "the joined tree reads the same web, got " + other);
        CompoundTag data = new CompoundTag();
        WebReadout.write(h.getLevel(), a, data);
        h.assertTrue(WebReadout.read(data).equals(java.util.Optional.of(info)), "the readout survives the trip to the client");
        h.assertTrue(WebReadout.find(h.getLevel(), h.absolutePos(new BlockPos(6, 1, 1))).isEmpty(), "a plain block has no readout");
        clear(h.getLevel(), a, b);
        h.succeed();
    }

    public static void soilBlend(GameTestHelper h) {
        BlockPos mid = new BlockPos(3, 1, 3);
        h.setBlock(mid.north(), Blocks.GRASS_BLOCK);
        h.setBlock(mid.south().east(), Blocks.GRASS_BLOCK);
        h.setBlock(mid.west().south(), Blocks.DIRT);
        h.setBlock(mid, Hyphae.WEBBED_SOIL.get());
        BlockState s = WebbedSoilBlock.blend(h.getBlockState(mid), h.getLevel(), h.absolutePos(mid));
        h.assertTrue(s.getValue(WebbedSoilBlock.NORTH) && !s.getValue(WebbedSoilBlock.SOUTH), "grass to the north sets that edge only");
        h.assertTrue(s.getValue(WebbedSoilBlock.SOUTH_EAST), "grass on a lone diagonal sets that corner");
        h.assertTrue(!s.getValue(WebbedSoilBlock.NORTH_EAST) && !s.getValue(WebbedSoilBlock.SOUTH_WEST), "no corner beside a set edge or over dirt");
        h.setBlock(mid, s);
        h.setBlock(mid.east(), Blocks.GRASS_BLOCK);
        BlockState after = h.getBlockState(mid);
        h.assertTrue(after.getValue(WebbedSoilBlock.EAST) && !after.getValue(WebbedSoilBlock.SOUTH_EAST), "a new side neighbour refreshes edges and corners");
        h.succeed();
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    }

    private static boolean sides(BlockState s, boolean n, boolean e, boolean so, boolean w) {
        return s.getValue(ThreadBlock.NORTH) == n && s.getValue(ThreadBlock.EAST) == e
                && s.getValue(ThreadBlock.SOUTH) == so && s.getValue(ThreadBlock.WEST) == w;
    }

    /** A thread placed by hand joins threads and trunks beside it; a laid one keeps its route's sides; both drop off with their ground. */
    public static void threadBlocks(GameTestHelper h) {
        floor(h);
        List<Block> blocks = List.of(Hyphae.THREAD_THIN.get(), Hyphae.THREAD_THICK.get(), Hyphae.THREAD_RAISED.get());
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            String name = block.getDescriptionId();
            int z = 1 + 2 * i;
            BlockPos a = new BlockPos(2, 1, z), b = a.east(), log = a.west();
            h.setBlock(a, ThreadBlock.connect(block.defaultBlockState(), h.getLevel(), h.absolutePos(a)));
            h.assertTrue(sides(h.getBlockState(a), false, false, false, false), name + " alone sets no side");
            h.setBlock(b, ThreadBlock.connect(block.defaultBlockState(), h.getLevel(), h.absolutePos(b)));
            h.assertTrue(sides(h.getBlockState(b), false, false, false, true), name + " placed beside a thread joins it");
            h.assertTrue(sides(h.getBlockState(a), false, false, false, false), name + " keeps its own sides when a thread is placed beside it");
            h.setBlock(log, Blocks.OAK_LOG);
            h.setBlock(a, ThreadBlock.connect(block.defaultBlockState(), h.getLevel(), h.absolutePos(a)));
            h.assertTrue(sides(h.getBlockState(a), false, true, false, true), name + " placed between a trunk and a thread joins both");
            h.setBlock(b.below(), Blocks.AIR);
            h.assertTrue(h.getBlockState(b).isAir(), name + " drops off when its ground goes");
            h.assertTrue(!h.getBlockState(a).getValue(ThreadBlock.EAST), name + " lets go of a thread that went");
            h.assertTrue(!block.defaultBlockState().canSurvive(h.getLevel(), h.absolutePos(new BlockPos(5, 3, z))), name + " needs ground under it");
        }
        h.succeed();
    }

    /** The shipped settings name the three stages; a web lays threads along its links and thickens them as it grows. */
    /** The thread columns of the link a to b (absolute roots), relative to the test, at the height the threads lie. */
    private static List<BlockPos> route(GameTestHelper h, BlockPos a, BlockPos b) {
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        List<BlockPos> out = new java.util.ArrayList<>();
        for (BlockPos c : Threads.path(a, b)) out.add(c.subtract(o));
        return out;
    }

    /** The middle column of a link's route. */
    private static BlockPos middle(GameTestHelper h, BlockPos a, BlockPos b) {
        List<BlockPos> r = route(h, a, b);
        return r.get(r.size() / 2);
    }

    /** Whether the thread at from shows an arm (side or corner) toward the column next to it at to. */
    private static boolean faces(BlockState st, BlockPos from, BlockPos to) {
        return st.getValue(ThreadBlock.Arm.of(Integer.signum(to.getX() - from.getX()), Integer.signum(to.getZ() - from.getZ())).property());
    }

    private static int cheb(BlockPos p, BlockPos q) {
        return Math.max(Math.abs(p.getX() - q.getX()), Math.abs(p.getZ() - q.getZ()));
    }

    public static void webThreads(GameTestHelper h) {
        Settings shipped = WebGraph.settings(h.getLevel());
        h.assertTrue(shipped.threadBlock(shipped.stageFor(2)).orElse(null) == Hyphae.THREAD_WISP.get(), "2 trees show wisps");
        h.assertTrue(shipped.threadBlock(shipped.stageFor(3)).orElse(null) == Hyphae.THREAD_THIN.get(), "3 trees lay thin threads");
        h.assertTrue(shipped.threadBlock(shipped.stageFor(5)).orElse(null) == Hyphae.THREAD_THICK.get(), "5 trees lay thick threads");
        h.assertTrue(shipped.threadBlock(shipped.stageFor(9)).orElse(null) == Hyphae.THREAD_RAISED.get(), "9 trees lay raised threads");
        h.assertTrue(shipped.stageFor(1) < 0, "a lone tree lays nothing");
        h.assertTrue(shipped.threads().get(shipped.stageFor(12)).ground().orElse(null) == Hyphae.WEBBED_SOIL.get()
                && shipped.threads().get(shipped.stageFor(12)).width() == 0, "12 trees web the soil under the links");
        h.assertTrue(shipped.threads().get(shipped.stageFor(16)).width() == 1, "16 trees spread the soil");
        h.assertTrue(shipped.threads().get(shipped.stageFor(24)).ground().orElse(null) == Hyphae.WEBBED_SOIL_DENSE.get(), "24 trees make it dense");
        h.assertTrue(shipped.stageFor(11) == shipped.stageFor(9), "no soil before 12 trees");

        Settings d = Settings.DEFAULT;
        Settings s = new Settings(d.range(), d.maxLinks(), d.maxNodes(), d.shareRate(), d.startVigour(), d.maxVigour(), d.motherFloor(),
                d.fallDrop(), d.budget(), List.of(new Settings.ThreadStage(2, Hyphae.THREAD_THIN.get()),
                new Settings.ThreadStage(3, Hyphae.THREAD_THICK.get()), new Settings.ThreadStage(4, Hyphae.THREAD_RAISED.get())));
        floor(h);
        BlockPos[] roots = {new BlockPos(1, 1, 1), new BlockPos(5, 1, 1), new BlockPos(1, 1, 5), new BlockPos(5, 1, 5)};
        BlockPos[] abs = new BlockPos[roots.length];
        for (int i = 0; i < roots.length; i++) {
            h.setBlock(roots[i], Blocks.OAK_LOG);
            abs[i] = h.absolutePos(roots[i]);
        }
        List<BlockPos> r01 = route(h, abs[0], abs[1]);
        h.assertTrue(r01.size() >= 3, "a link has a route between its trunks, got " + r01);
        for (int i = 1; i < r01.size(); i++) {
            h.assertTrue(cheb(r01.get(i), r01.get(i - 1)) == 1, "a route steps to a side or corner neighbour, " + r01);
        }
        int mi = r01.size() / 2;
        BlockPos mid = r01.get(mi), first = r01.get(0);
        h.assertTrue(joined(h, abs[0], s, true), "a spore starts the web");
        h.assertTrue(h.getBlockState(mid).isAir(), "a lone tree lays no threads");
        h.assertTrue(joined(h, abs[1], s, false), "a second tree joins");
        BlockState thin = h.getBlockState(mid);
        h.assertTrue(thin.is(Hyphae.THREAD_THIN.get()), "2 trees lay thin threads between them, got " + thin);
        for (BlockPos c : r01) h.assertTrue(h.getBlockState(c).is(Hyphae.THREAD_THIN.get()), "the thread follows its route, missing at " + c);
        h.assertTrue(faces(thin, mid, r01.get(mi - 1)) && faces(thin, mid, r01.get(mi + 1)), "the thread joins the columns before and after it, got " + thin);
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        for (java.util.Map.Entry<BlockPos, java.util.EnumSet<ThreadBlock.Arm>> e : Threads.route(abs[0], abs[1]).entrySet()) {
            BlockState st = h.getBlockState(e.getKey().subtract(o));
            for (ThreadBlock.Arm arm : ThreadBlock.Arm.values()) {
                h.assertTrue(st.getValue(arm.property()) == e.getValue().contains(arm),
                        "a thread draws only its route's arms, at " + e.getKey().subtract(o) + " route " + e.getValue() + " got " + st);
            }
        }
        BlockPos trunk = cheb(r01.get(0), new BlockPos(1, 1, 1)) == 1 ? new BlockPos(1, 1, 1) : new BlockPos(5, 1, 1);
        h.assertTrue(faces(h.getBlockState(first), first, trunk), "the end of the thread reaches into the trunk");
        h.assertTrue(joined(h, abs[2], s, false), "a third tree joins");
        h.assertTrue(h.getBlockState(mid).is(Hyphae.THREAD_THICK.get()), "3 trees thicken the old threads, got " + h.getBlockState(mid));
        h.assertTrue(h.getBlockState(middle(h, abs[0], abs[2])).is(Hyphae.THREAD_THICK.get()), "the new link gets thick threads");
        h.assertTrue(joined(h, abs[3], s, false), "a fourth tree joins");
        h.assertTrue(h.getBlockState(mid).is(Hyphae.THREAD_RAISED.get()), "4 trees raise the threads, got " + h.getBlockState(mid));
        h.assertTrue(h.getBlockState(middle(h, abs[2], abs[3])).is(Hyphae.THREAD_RAISED.get()), "the newest link is raised too");
        for (BlockPos r : abs) unlink(h, r, s);
        h.assertTrue(h.getBlockState(mid).isAir(), "no thread is left once every tree has left the web");
        h.succeed();
    }

    private static Settings with(List<Settings.ThreadStage> stages) {
        Settings d = Settings.DEFAULT;
        return new Settings(d.range(), d.maxLinks(), d.maxNodes(), d.shareRate(), d.startVigour(), d.maxVigour(), d.motherFloor(),
                d.fallDrop(), d.budget(), stages);
    }

    /** Logs at the four corners, ready to join; returns their absolute positions. */
    private static BlockPos[] corners(GameTestHelper h) {
        BlockPos[] roots = {new BlockPos(1, 1, 1), new BlockPos(5, 1, 1), new BlockPos(1, 1, 5), new BlockPos(5, 1, 5)};
        BlockPos[] abs = new BlockPos[roots.length];
        for (int i = 0; i < roots.length; i++) {
            h.setBlock(roots[i], Blocks.OAK_LOG);
            abs[i] = h.absolutePos(roots[i]);
        }
        return abs;
    }

    private static void join(GameTestHelper h, BlockPos abs, Settings s, boolean start) {
        h.assertTrue(joined(h, abs, s, start), "the tree at " + abs + " joins");
    }

    /** The wisp particle is registered, and a stage 1 web lays its invisible wisp marker, which goes with the link. */
    public static void webWisps(GameTestHelper h) {
        h.assertTrue(Hyphae.id("wisp").equals(BuiltInRegistries.PARTICLE_TYPE.getKey(Hyphae.WISP.get())), "the wisp particle is registered");
        Settings shipped = WebGraph.settings(h.getLevel());
        floor(h);
        BlockPos[] abs = corners(h);
        BlockPos mid = middle(h, abs[0], abs[1]);
        join(h, abs[0], shipped, true);
        join(h, abs[1], shipped, false);
        BlockState wisp = h.getBlockState(mid);
        h.assertTrue(wisp.is(Hyphae.THREAD_WISP.get()), "2 trees show wisps along their link, got " + wisp);
        h.assertTrue(wisp.getRenderShape() == RenderShape.INVISIBLE, "the wisp marker draws nothing itself");
        h.assertTrue(wisp.getShape(h.getLevel(), h.absolutePos(mid)).isEmpty(), "the wisp marker cannot be aimed at");
        unlink(h, abs[1], shipped);
        h.assertTrue(h.getBlockState(mid).isAir(), "the wisps go when the link goes");
        unlink(h, abs[0], shipped);
        h.succeed();
    }

    private static boolean soil(GameTestHelper h, BlockPos pos, Block block, boolean grassy) {
        BlockState s = h.getBlockState(pos);
        return s.is(block) && s.getValue(WebbedSoilBlock.GRASSY) == grassy;
    }

    /** The columns (relative, y 0) right under the threads of every link among the given roots. */
    private static Set<BlockPos> under(GameTestHelper h, BlockPos... roots) {
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        Set<BlockPos> out = new java.util.HashSet<>();
        for (int i = 0; i < roots.length; i++)
            for (int j = i + 1; j < roots.length; j++)
                for (BlockPos c : Threads.path(roots[i], roots[j])) out.add(new BlockPos(c.getX() - o.getX(), 0, c.getZ() - o.getZ()));
        return out;
    }

    /** The ground cells (relative, y 0) a soil stage of the given shape webs along the link a to b (absolute roots). */
    private static Set<BlockPos> ground(GameTestHelper h, BlockPos a, BlockPos b, int width, boolean blobs) {
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        Set<BlockPos> out = new java.util.HashSet<>();
        for (BlockPos c : Threads.soilCells(a, b, width, blobs)) out.add(new BlockPos(c.getX() - o.getX(), 0, c.getZ() - o.getZ()));
        return out;
    }

    /** Every webbed soil block (either kind) at relative y 0 in a wide square around the test area. */
    private static Set<BlockPos> webbed(GameTestHelper h) {
        Set<BlockPos> out = new java.util.HashSet<>();
        for (int x = -5; x <= 11; x++) {
            for (int z = -5; z <= 11; z++) {
                BlockPos p = new BlockPos(x, 0, z);
                if (h.getBlockState(p).getBlock() instanceof WebbedSoilBlock) out.add(p);
            }
        }
        return out;
    }

    /** Soil stages web the ground under the links, spread it in a ragged strip, then make it dense in blobs, and only ever touch replaceable soil. */
    public static void webSoil(GameTestHelper h) {
        Block soil = Hyphae.WEBBED_SOIL.get(), dense = Hyphae.WEBBED_SOIL_DENSE.get(), raised = Hyphae.THREAD_RAISED.get();
        Settings s = with(List.of(
                new Settings.ThreadStage(2, raised, Optional.of(soil), 0),
                new Settings.ThreadStage(3, raised, Optional.of(soil), 1),
                new Settings.ThreadStage(4, raised, Optional.of(dense), 1, true)));
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
        BlockPos[] abs = corners(h);
        List<BlockPos> r01 = route(h, abs[0], abs[1]);
        BlockPos onGrass = r01.get(r01.size() / 2).below(), onDirt = r01.get(r01.size() / 2 - 1).below();
        BlockPos underTrunk = new BlockPos(1, 0, 1), stone = null;
        // the routes depend on where the test stands; now and then the first link has no cell beside it, so the others count too
        Set<BlockPos> wideAny = new java.util.LinkedHashSet<>(ground(h, abs[0], abs[1], 1, false));
        wideAny.addAll(ground(h, abs[0], abs[2], 1, false));
        wideAny.addAll(ground(h, abs[1], abs[2], 1, false));
        for (BlockPos root : abs) wideAny.remove(root.subtract(h.absolutePos(BlockPos.ZERO)).below());
        for (BlockPos c : wideAny) {
            if (c.getX() >= 0 && c.getX() < 7 && c.getZ() >= 0 && c.getZ() < 7 && r01.stream().noneMatch(q -> q.getX() == c.getX() && q.getZ() == c.getZ())) {
                stone = c;
                break;
            }
        }
        h.assertTrue(stone != null, "the second soil stage reaches beside the route");
        h.setBlock(onDirt, Blocks.DIRT);
        h.setBlock(stone, Blocks.STONE);
        join(h, abs[0], s, true);
        join(h, abs[1], s, false);
        Set<BlockPos> w0 = ground(h, abs[0], abs[1], 0, false);
        h.assertTrue(soil(h, onGrass, soil, true), "grass under the link turns into webbed soil, got " + h.getBlockState(onGrass));
        h.assertTrue(soil(h, onDirt, soil, false), "dirt under the link turns into webbed soil, got " + h.getBlockState(onDirt));
        h.assertTrue(w0.containsAll(webbed(h)), "the first soil stage stays inside its own shape");
        h.assertTrue(h.getBlockState(underTrunk).is(Blocks.GRASS_BLOCK), "the ground under a trunk is left alone");
        h.assertTrue(h.getBlockState(onGrass.above()).is(raised), "the thread lies on the webbed soil");
        join(h, abs[2], s, false);
        Set<BlockPos> wide = new java.util.HashSet<>();
        for (int[] l : new int[][] {{0, 1}, {0, 2}, {1, 2}}) {
            wide.addAll(ground(h, abs[l[0]], abs[l[1]], 0, false));
            wide.addAll(ground(h, abs[l[0]], abs[l[1]], 1, false));
        }
        Set<BlockPos> now = webbed(h);
        h.assertTrue(wide.containsAll(now), "the second soil stage stays inside its links' shapes");
        Set<BlockPos> under3 = under(h, abs[0], abs[1], abs[2]);
        h.assertTrue(now.stream().anyMatch(p -> !under3.contains(p)), "the second soil stage spreads beside the links");
        h.assertTrue(h.getBlockState(stone).is(Blocks.STONE), "stone is never webbed");
        join(h, abs[3], s, false);
        h.assertTrue(soil(h, onGrass, dense, true), "the third soil stage makes it dense and keeps its grass memory, got " + h.getBlockState(onGrass));
        Set<BlockPos> under4 = under(h, abs);
        h.assertTrue(webbed(h).stream().anyMatch(p -> h.getBlockState(p).is(dense) && !under4.contains(p)),
                "the dense soil spreads off the links");
        unlink(h, abs[3], s);
        h.assertTrue(soil(h, onGrass, soil, true), "losing a tree steps dense soil back down, got " + h.getBlockState(onGrass));
        h.assertTrue(webbed(h).stream().noneMatch(p -> h.getBlockState(p).is(dense)), "no dense soil outlives its stage");
        unlink(h, abs[2], s);
        h.assertTrue(w0.containsAll(webbed(h)), "the spread soil turns back into grass");
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                BlockPos p = new BlockPos(x, 0, z);
                if (!w0.contains(p) && !p.equals(stone) && !p.equals(onDirt))
                    h.assertTrue(h.getBlockState(p).is(Blocks.GRASS_BLOCK), "spread soil at " + x + "," + z + " turns back into grass, got " + h.getBlockState(p));
            }
        }
        h.assertTrue(soil(h, onGrass, soil, true), "the soil under the live link stays");
        unlink(h, abs[1], s);
        h.assertTrue(h.getBlockState(onGrass).is(Blocks.GRASS_BLOCK), "soil that was grass turns back into grass, got " + h.getBlockState(onGrass));
        h.assertTrue(h.getBlockState(onDirt).is(Blocks.DIRT), "soil that was dirt turns back into dirt, got " + h.getBlockState(onDirt));
        h.assertTrue(webbed(h).isEmpty(), "no webbed soil outlives the web, left " + webbed(h));
        h.assertTrue(h.getBlockState(onGrass.above()).isAir(), "the thread goes with its link");
        unlink(h, abs[0], s);
        h.succeed();
    }

    /** Threads step down a stage as the web shrinks, a cut tree takes its own threads, and shared columns are mended. */
    public static void webFading(GameTestHelper h) {
        Settings s = with(List.of(new Settings.ThreadStage(2, Hyphae.THREAD_THIN.get()),
                new Settings.ThreadStage(3, Hyphae.THREAD_THICK.get()), new Settings.ThreadStage(4, Hyphae.THREAD_RAISED.get())));
        floor(h);
        BlockPos[] abs = corners(h);
        for (int i = 0; i < abs.length; i++) join(h, abs[i], s, i == 0);
        BlockPos ab = middle(h, abs[0], abs[1]), ac = middle(h, abs[0], abs[2]), cd = middle(h, abs[2], abs[3]);
        h.assertTrue(h.getBlockState(cd).is(Hyphae.THREAD_RAISED.get()), "4 trees raise every link, got " + h.getBlockState(cd));
        unlink(h, abs[3], s);
        Set<BlockPos> live = new java.util.HashSet<>();
        for (int[] l : new int[][] {{0, 1}, {0, 2}, {1, 2}}) live.addAll(route(h, abs[l[0]], abs[l[1]]));
        h.assertTrue(h.getBlockState(ab).is(Hyphae.THREAD_THICK.get()), "3 trees left step the threads down to thick, got " + h.getBlockState(ab));
        for (int[] l : new int[][] {{0, 3}, {1, 3}, {2, 3}}) {
            for (BlockPos c : route(h, abs[l[0]], abs[l[1]])) {
                BlockState st = h.getBlockState(c);
                if (st.is(Blocks.OAK_LOG)) continue;
                if (live.contains(c)) h.assertTrue(st.is(Hyphae.THREAD_THICK.get()), "a column shared with a live link is mended, got " + st + " at " + c);
                else h.assertTrue(st.isAir(), "the cut tree's links lose their threads, got " + st + " at " + c);
            }
        }
        unlink(h, abs[2], s);
        h.assertTrue(h.getBlockState(ab).is(Hyphae.THREAD_THIN.get()), "2 trees left step them down to thin, got " + h.getBlockState(ab));
        Set<BlockPos> last = new java.util.HashSet<>(route(h, abs[0], abs[1]));
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                BlockPos c = new BlockPos(x, 1, z);
                if (!last.contains(c)) h.assertTrue(s.stageOf(h.getBlockState(c).getBlock()) < 0, "no thread outlives its link, got " + h.getBlockState(c) + " at " + c);
            }
        }
        unlink(h, abs[1], s);
        h.assertTrue(h.getBlockState(ab).isAir() && h.getBlockState(ac).isAir(), "a lone tree keeps no threads");
        unlink(h, abs[0], s);
        h.succeed();
    }

    /** A link laid from one end and cleared from the other leaves nothing behind, at any angle, soil included. */
    public static void fadingOffAxis(GameTestHelper h) {
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                BlockPos a = new BlockPos(0, 0, 0), b = new BlockPos(dx, 0, dz);
                h.assertTrue(new java.util.HashSet<>(Threads.path(a, b)).equals(new java.util.HashSet<>(Threads.path(b, a))),
                        "a link's columns are the same from both ends, " + dx + "," + dz);
                for (int w = 0; w <= 2; w++) {
                    for (boolean blobs : new boolean[] {false, true}) {
                        h.assertTrue(new java.util.HashSet<>(Threads.soilCells(a, b, w, blobs)).equals(new java.util.HashSet<>(Threads.soilCells(b, a, w, blobs))),
                                "a link's soil is the same from both ends, " + dx + "," + dz + " width " + w + (blobs ? " blobs" : ""));
                    }
                }
            }
        }
        Settings s = with(List.of(new Settings.ThreadStage(2, Hyphae.THREAD_THIN.get())));
        floor(h);
        BlockPos a = new BlockPos(0, 1, 0), b = new BlockPos(5, 1, 2);
        h.setBlock(a, Blocks.OAK_LOG);
        h.setBlock(b, Blocks.OAK_LOG);
        BlockPos absA = h.absolutePos(a), absB = h.absolutePos(b);
        join(h, absA, s, true);
        join(h, absB, s, false);
        unlink(h, absA, s);
        for (int x = 0; x < 7; x++) {
            for (int z = 0; z < 7; z++) {
                BlockState st = h.getBlockState(new BlockPos(x, 1, z));
                h.assertTrue(s.stageOf(st.getBlock()) < 0, "no thread outlives its link, got " + st + " at " + x + "," + z);
            }
        }
        unlink(h, absB, s);
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
        Block raised = Hyphae.THREAD_RAISED.get();
        for (Settings soil : List.of(with(List.of(new Settings.ThreadStage(2, raised, Optional.of(Hyphae.WEBBED_SOIL.get()), 1))),
                with(List.of(new Settings.ThreadStage(2, raised, Optional.of(Hyphae.WEBBED_SOIL_DENSE.get()), 1, true))))) {
            join(h, absA, soil, true);
            join(h, absB, soil, false);
            h.assertTrue(!webbed(h).isEmpty(), "the soil stage webs the ground");
            unlink(h, absB, soil);
            h.assertTrue(webbed(h).isEmpty(), "no webbed soil outlives its link, left " + webbed(h));
            unlink(h, absA, soil);
        }
        h.succeed();
    }

    /** Complicated Trees can still list the leaves immediately after the root has been removed. */
    public static void sporeRejectsStaleTree(GameTestHelper h) {
        BlockPos leaf = A.above();
        h.setBlock(A, Blocks.OAK_LOG);
        h.setBlock(leaf, Blocks.OAK_LEAVES);
        BlockPos root = h.absolutePos(A);
        BlockPos clicked = h.absolutePos(leaf);
        ServerLevel level = h.getLevel();
        TreeWorld.of(level).grown(root, genome(), Set.of(clicked.asLong()), Set.of(root.asLong()));
        h.assertTrue(WebGraph.node(level, root.asLong()).isEmpty(), "isolated tree does not join automatically");
        h.setBlock(A, Blocks.AIR);
        h.assertTrue(SporeItem.rootOf(level, clicked).equals(Optional.of(root)), "leaf is still in the tree record");
        h.assertTrue(WebGraph.join(level, root, Settings.DEFAULT, true).isEmpty(), "a record without a root log cannot accept a spore");
        h.assertTrue(WebGraph.node(level, root.asLong()).isEmpty(), "refused spore leaves the web unchanged");
        h.succeed();
    }

    /** A tree whose root goes without a player breaking it (set to air, or to stone) leaves the web on the next check. */
    public static void orphanRootGone(GameTestHelper h) {
        BlockPos a = start(h, A);
        BlockPos b = h.absolutePos(B), c = h.absolutePos(C);
        h.setBlock(B, Blocks.OAK_LOG);
        h.setBlock(C, Blocks.OAK_LOG);
        join(h, b, Settings.DEFAULT, false);
        join(h, c, Settings.DEFAULT, false);
        h.setBlock(B, Blocks.AIR);
        h.setBlock(C, Blocks.STONE);
        h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isPresent(), "setting a block fires no break event");
        h.runAfterDelay(60, () -> {
            Threads.drain(h.getLevel());
            h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isEmpty(), "a root set to air leaves the web");
            h.assertTrue(WebGraph.node(h.getLevel(), c.asLong()).isEmpty(), "a root turned to stone leaves the web");
            h.assertTrue(node(h, a).links().isEmpty(), "the gone trees' links are gone from the tree left");
            clear(h.getLevel(), a);
            h.succeed();
        });
    }

    /** A tracked tree cut above its root leaves the web; a whole one beside it stays. */
    public static void orphanTrunkCut(GameTestHelper h) {
        BlockPos a = start(h, A);
        BlockPos b = trunk(h, B), c = trunk(h, C);
        h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isPresent() || joined(h, b, Settings.DEFAULT, false), "the cut tree joined");
        h.assertTrue(WebGraph.node(h.getLevel(), c.asLong()).isPresent() || joined(h, c, Settings.DEFAULT, false), "the whole tree joined");
        h.setBlock(B.above(), Blocks.AIR);
        h.runAfterDelay(60, () -> {
            Threads.drain(h.getLevel());
            h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isEmpty(), "a trunk cut above its root leaves the web");
            h.assertTrue(WebGraph.node(h.getLevel(), c.asLong()).isPresent(), "a whole tree stays in the web");
            h.assertTrue(WebGraph.node(h.getLevel(), a.asLong()).isPresent(), "a plain log stays in the web");
            clear(h.getLevel(), a, c);
            h.succeed();
        });
    }

    /**
     * A tree Complicated Trees does not track (plain logs and leaves, as another mod would grow) cut above its root leaves
     * the web through the log walk; a whole one beside it and a single plain log stay.
     */
    public static void orphanUntrackedCut(GameTestHelper h) {
        BlockPos a = start(h, A);
        BlockPos b = plainTree(h, B), c = plainTree(h, C);
        h.assertTrue(joined(h, b, Settings.DEFAULT, false), "the untracked tree to cut joined");
        h.assertTrue(joined(h, c, Settings.DEFAULT, false), "the whole untracked tree joined");
        h.assertTrue(node(h, b).trunk() == 5, "the walk counts the five trunk logs, got " + node(h, b).trunk());
        h.assertTrue(WebGraph.trunkStanding(h.getLevel(), c.asLong()), "a whole untracked tree stands");
        h.setBlock(B.above(), Blocks.AIR);
        h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isPresent(), "setting a block fires no break event");
        h.assertTrue(!WebGraph.trunkStanding(h.getLevel(), b.asLong()), "the walk sees the cut trunk");
        h.runAfterDelay(140, () -> {
            Threads.drain(h.getLevel());
            h.assertTrue(WebGraph.node(h.getLevel(), b.asLong()).isEmpty(), "an untracked trunk cut above its root leaves the web");
            h.assertTrue(WebGraph.node(h.getLevel(), c.asLong()).isPresent(), "a whole untracked tree stays in the web");
            h.assertTrue(WebGraph.node(h.getLevel(), a.asLong()).isPresent(), "a single plain log stays in the web");
            h.assertTrue(!node(h, a).links().contains(b.asLong()), "the cut tree's link is gone");
            clear(h.getLevel(), a, c);
            h.succeed();
        });
    }

    /** A five-log oak trunk with a leaf crown at rel, placed block by block with no Complicated Trees record. */
    private static BlockPos plainTree(GameTestHelper h, BlockPos rel) {
        for (int y = 0; y < 5; y++) h.setBlock(rel.above(y), Blocks.OAK_LOG);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos leaf = rel.offset(dx, 5, dz);
            if (leaf.getX() >= 0 && leaf.getZ() >= 0 && leaf.getX() < 7 && leaf.getZ() < 7) h.setBlock(leaf, Blocks.OAK_LEAVES);
        }
        return h.absolutePos(rel);
    }

    /** A four-log trunk at rel, grown as Complicated Trees grows a tree. */
    private static BlockPos trunk(GameTestHelper h, BlockPos rel) {
        Set<Long> logs = new java.util.HashSet<>();
        for (int y = 0; y < 4; y++) {
            h.setBlock(rel.above(y), Blocks.OAK_LOG);
            logs.add(h.absolutePos(rel.above(y)).asLong());
        }
        BlockPos abs = h.absolutePos(rel);
        TreeWorld.of(h.getLevel()).grown(abs, genome(), Set.of(), logs);
        Threads.drain(h.getLevel());
        return abs;
    }

    /** Thread work is queued and done a set number of links a tick, ending with the same blocks as doing it all at once. */
    public static void laySpread(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Settings s = with(List.of(new Settings.ThreadStage(2, Hyphae.THREAD_THIN.get()),
                new Settings.ThreadStage(3, Hyphae.THREAD_THICK.get()), new Settings.ThreadStage(4, Hyphae.THREAD_RAISED.get())));
        floor(h);
        BlockPos[] abs = corners(h);
        int budget = WebGraph.settings(level).layBudget();
        for (int i = 0; i < 3; i++) Threads.queueLay(level, abs[0], abs[1], 0, s);
        h.assertTrue(Threads.queued(level) == 1, "the same link is queued once, got " + Threads.queued(level));
        // links straight up have no route, so they only fill the queue
        for (int i = 1; i < budget + 8; i++) Threads.queueLay(level, abs[0], abs[0].above(i), 0, s);
        int before = Threads.queued(level);
        Threads.tick(level);
        h.assertTrue(before - Threads.queued(level) == budget, "one tick does lay_budget links, did " + (before - Threads.queued(level)));
        Threads.drain(level);
        for (BlockPos c : route(h, abs[0], abs[1])) h.setBlock(c, Blocks.AIR);
        for (int i = 0; i < abs.length; i++) h.assertTrue(WebGraph.join(level, abs[i], s, i == 0).isPresent(), "tree " + i + " joins");
        h.assertTrue(Threads.queued(level) > 0, "joining queues thread work instead of laying it at once");
        BlockPos mid = middle(h, abs[0], abs[1]);
        h.assertTrue(h.getBlockState(mid).isAir(), "no thread is laid in the joining tick");
        h.runAfterDelay(5, () -> {
            h.assertTrue(Threads.queued(level) == 0, "the queue empties over the next ticks, left " + Threads.queued(level));
            for (int[] l : new int[][] {{0, 1}, {0, 2}, {0, 3}, {1, 2}, {1, 3}, {2, 3}}) {
                if (!node(h, abs[l[0]]).links().contains(abs[l[1]].asLong())) continue;
                for (BlockPos c : route(h, abs[l[0]], abs[l[1]])) {
                    h.assertTrue(h.getBlockState(c).is(Hyphae.THREAD_RAISED.get()), "4 trees end with raised threads, got " + h.getBlockState(c) + " at " + c);
                }
            }
            for (BlockPos r : abs) unlink(h, r, s);
            h.assertTrue(h.getBlockState(mid).isAir(), "no thread is left once every tree has left");
            h.succeed();
        });
    }

    /** Cutting one tree of a big orchard lays only the links around it again, and the queue survives a save. */
    public static void largeWebCut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Graph g = WebGraph.graph(level);
        Settings s = WebGraph.settings(level);
        int side = 17;
        BlockPos start = h.absolutePos(A).offset(16384, 0, 0);
        List<BlockPos> all = new java.util.ArrayList<>();
        for (int x = 0; x < side; x++) for (int z = 0; z < side; z++) all.add(start.offset(x * 6, 0, z * 6));
        long r2 = (long) s.range() * s.range();
        for (BlockPos p : all) {
            List<Web.Node> near = all.stream().map(o -> g.get(o.asLong())).filter(n -> n != null && n.links().size() < s.maxLinks()
                    && BlockPos.of(n.root()).distSqr(p) <= r2)
                    .sorted(java.util.Comparator.comparingDouble(n -> BlockPos.of(n.root()).distSqr(p))).limit(s.maxLinks()).toList();
            g.put(new Web.Node(p.asLong(), 50, 0, near.isEmpty(), near.stream().map(Web.Node::root).toList()));
            for (Web.Node n : near) {
                List<Long> back = new java.util.ArrayList<>(n.links());
                back.add(p.asLong());
                g.put(n.withLinks(back));
            }
        }
        int links = all.stream().mapToInt(p -> g.get(p.asLong()).links().size()).sum() / 2;
        h.assertTrue(WebGraph.pieceSize(level, start.asLong()) == all.size() && links > 700, "one web of 289 trees, got " + links + " links");
        BlockPos middle = all.get(all.size() / 2);
        WebGraph.unlink(level, middle.asLong(), s);
        int one = Threads.queued(level);
        h.assertTrue(one > 0 && one < links / 4, "cutting one of 289 trees lays only nearby links again, queued " + one + " of " + links);
        for (int i = 0; i < 40; i++) WebGraph.unlink(level, all.get(i * 7).asLong(), s);
        h.assertTrue(Threads.queued(level) < 2 * links, "work on one link is queued once, got " + Threads.queued(level) + " for " + links + " links");
        var codec = Graph.CODEC.codec();
        Graph back = codec.parse(net.minecraft.nbt.NbtOps.INSTANCE, codec.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, g).getOrThrow()).getOrThrow();
        int before = Threads.queued(level);
        level.setData(Hyphae.WEB, back);
        int after = Threads.queued(level);
        level.setData(Hyphae.WEB, new Graph());
        h.assertTrue(before == after, "the queue survives a save, " + before + " before and " + after + " after");
        h.succeed();
    }

    /** Webbed soil digs like dirt, drops dirt and takes plants, and the web leaves podzol and other special ground alone. */
    public static void soilIsDirt(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(3, 1, 3);
        for (Block soil : List.of(Hyphae.WEBBED_SOIL.get(), Hyphae.WEBBED_SOIL_DENSE.get())) {
            h.setBlock(rel, soil);
            BlockState st = h.getBlockState(rel);
            var drops = Block.getDrops(st, level, h.absolutePos(rel), null);
            h.assertTrue(drops.size() == 1 && drops.get(0).is(net.minecraft.world.item.Items.DIRT), "webbed soil drops dirt, got " + drops);
            h.assertTrue(st.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_SHOVEL), "a shovel digs webbed soil");
            h.assertTrue(Blocks.OAK_SAPLING.defaultBlockState().canSurvive(level, h.absolutePos(rel.above())), "a sapling stands on webbed soil");
        }
        h.setBlock(rel, Blocks.AIR);
        Settings s = with(List.of(new Settings.ThreadStage(2, Hyphae.THREAD_RAISED.get(), Optional.of(Hyphae.WEBBED_SOIL.get()), 1)));
        Block[] kept = {Blocks.PODZOL, Blocks.MYCELIUM, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT};
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(new BlockPos(x, 0, z), kept[(x + z) % 4]);
        BlockPos[] abs = corners(h);
        join(h, abs[0], s, true);
        join(h, abs[1], s, false);
        h.assertTrue(h.getBlockState(middle(h, abs[0], abs[1])).is(Hyphae.THREAD_RAISED.get()), "threads lie on podzol and the like");
        unlink(h, abs[1], s);
        unlink(h, abs[0], s);
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) {
            h.assertTrue(h.getBlockState(new BlockPos(x, 0, z)).is(kept[(x + z) % 4]), "special ground is left alone, got " + h.getBlockState(new BlockPos(x, 0, z)));
        }
        h.succeed();
    }

    /** Uses one of item on the block at at, as a player's click on face does. Returns how many are left of two. */
    private static int use(GameTestHelper h, net.minecraft.world.item.Item item, BlockPos at, net.minecraft.core.Direction face) {
        var player = FakePlayerFactory.getMinecraft(h.getLevel());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(item, 2));
        var stack = player.getItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), face, at, false);
        stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        return stack.getCount();
    }

    /** Web size, age and feeding each raise vigour, and a plain grown web passes its starting vigour by itself. */
    public static void vigourGrows(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Settings s = WebGraph.settings(level);
        Settings.VigourFrom from = s.vigour();
        long day = 24000, old = (long) (from.ageDays() * day);
        Web.Node lone = new Web.Node(1L, 0, 0, true, List.of());
        Web.Node two = new Web.Node(1L, 0, 0, false, List.of(2L, 3L));
        h.assertTrue(WebGraph.target(lone, s, old) == s.startVigour(), "a lone tree stays at its start");
        h.assertTrue(WebGraph.target(two, s, 0) == s.startVigour() + 2 * from.perLink(), "each link adds vigour");
        h.assertTrue(Math.abs(WebGraph.target(two, s, old / 2) - WebGraph.target(two, s, 0) - from.age() / 2) < 1e-2, "half the days give half the age's vigour");
        h.assertTrue(WebGraph.target(two.withMother(true), s, 0) == s.maxVigour(), "the mother has it all");
        Web.Node fed = two.withFed(25, 0);
        h.assertTrue(Math.abs(WebGraph.target(fed, s, 0) - WebGraph.target(two, s, 0) - 25) < 1e-2, "food adds vigour");
        h.assertTrue(Math.abs(WebGraph.target(fed, s, day) - WebGraph.target(two, s, day) - (25 - from.feedLoss())) < 1e-2, "food wears off by the day");

        BlockPos a = grow(h, A);
        h.assertTrue(use(h, Hyphae.SPORE.get(), a, net.minecraft.core.Direction.UP) == 1, "a spore starts the web");
        BlockPos b = grow(h, B), c = grow(h, C);
        float v = node(h, b).vigour();
        h.assertTrue(use(h, net.minecraft.world.item.Items.BONE_MEAL, b, net.minecraft.core.Direction.NORTH) == 1, "feeding takes one bone meal");
        h.assertTrue(Math.abs(node(h, b).vigour() - v - from.boneMeal()) < 1e-3, "bone meal feeds a linked tree, got " + node(h, b).vigour());
        for (int i = 0; i < 300; i++) WebGraph.share(level);
        float now = node(h, b).vigour();
        h.assertTrue(now > 50, "a web of three passes 50 vigour by itself, got " + now);
        for (int i = 0; i < 40; i++) use(h, net.minecraft.world.item.Items.BONE_MEAL, b, net.minecraft.core.Direction.NORTH);
        h.assertTrue(Math.round(node(h, b).vigour()) == Math.round(s.maxVigour()), "food fills a tree up, got " + node(h, b).vigour());
        h.assertTrue(use(h, net.minecraft.world.item.Items.BONE_MEAL, b, net.minecraft.core.Direction.NORTH) == 2, "a full tree takes no more");
        clear(level, a, b, c);
        h.succeed();
    }

    public static void largeStoredWeb(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var graph = WebGraph.graph(level);
        int size = WebGraph.settings(level).maxNodes() * 16 + 2;
        BlockPos start = h.absolutePos(A).offset(8192, 0, 0);
        List<Long> roots = java.util.stream.IntStream.range(0, size)
                .mapToObj(i -> start.offset(i * 2, 0, 0).asLong()).toList();
        try {
            for (int i = 0; i < size; i++) {
                var links = new java.util.ArrayList<Long>(2);
                if (i > 0) links.add(roots.get(i - 1));
                if (i + 1 < size) links.add(roots.get(i + 1));
                graph.put(new Web.Node(roots.get(i), 1, i, i == 0, List.copyOf(links)));
            }
            h.assertTrue(WebGraph.pieceSize(level, roots.getFirst()) == size,
                "a stored web spanning many chunks retains all " + size + " roots");
        } finally {
            roots.forEach(graph::remove);
        }
        h.succeed();
    }

    /**
     * A web reaching into an unloaded chunk counts the tree there, keeps one mother, saves the thread work it could
     * not do there, and does it once that chunk ticks.
     */
    public static void unloadedWeb(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        dev.oculifelis.hyphae.Graph g = WebGraph.graph(level);
        BlockPos a = h.absolutePos(A);
        BlockPos far = null;
        for (int d : new int[] {512, 1024, 2048, 4096}) {
            BlockPos p = new BlockPos(((a.getX() + d) & ~15) + 8, a.getY(), a.getZ());
            if (!level.hasChunk(p.getX() >> 4, p.getZ() >> 4)) {
                far = p;
                break;
            }
        }
        h.assertTrue(far != null, "an unloaded chunk to put a tree in");
        long farPos = far.asLong(); // the lambda below needs a value that is set once
        long farChunk = dev.oculifelis.hyphae.Graph.chunkOf(farPos);
        Settings s = with(List.of(new Settings.ThreadStage(3, Hyphae.THREAD_THIN.get())));
        floor(h);
        h.setBlock(A, Blocks.OAK_LOG);
        g.put(new Web.Node(far.asLong(), s.startVigour(), 0, true, List.of(a.asLong())));
        g.put(new Web.Node(a.asLong(), s.startVigour(), 1, false, List.of(far.asLong())));
        h.setBlock(B, Blocks.OAK_LOG);
        BlockPos b = h.absolutePos(B);
        join(h, b, s, false);
        h.assertTrue(WebGraph.pieceSize(level, b.asLong()) == 3, "the tree in the unloaded chunk counts, got " + WebGraph.pieceSize(level, b.asLong()));
        long mothers = WebGraph.piece(level, b.asLong()).stream().filter(Web.Node::mother).count();
        h.assertTrue(mothers == 1, "a web with its mother unloaded keeps one mother, got " + mothers);
        h.assertTrue(h.getBlockState(middle(h, a, b)).is(Hyphae.THREAD_THIN.get()), "the loaded link is laid");
        h.assertTrue(g.hasPending(farChunk), "thread work for the unloaded chunk is saved");
        dev.oculifelis.hyphae.Graph back = dev.oculifelis.hyphae.Graph.CODEC.codec()
                .parse(net.minecraft.nbt.NbtOps.INSTANCE, dev.oculifelis.hyphae.Graph.CODEC.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, g).getOrThrow())
                .getOrThrow();
        h.assertTrue(java.util.Objects.equals(back.get(far.asLong()), g.get(far.asLong())) && back.inChunk(farChunk).contains(far.asLong())
                && back.hasPending(farChunk), "the web and its saved work survive a save");
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        level.getChunk(fx, fz);
        // the far tree needs its root log now that the chunk is loaded, or the check for standing trees rightly takes it out
        level.setBlock(far, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Threads.drain(level);
        h.assertTrue(g.hasPending(farChunk), "a chunk that is loaded but not ticking keeps its saved work");
        level.setChunkForced(fx, fz, true);
        // a chunk ticks once the chunks around it are loaded; load them here so the wait does not hang on worker threads
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) level.getChunk(fx + dx, fz + dz);
        h.succeedWhen(() -> {
            Threads.drain(level);
            h.assertTrue(!g.hasPending(farChunk) && Threads.queued(level) == 0, "the saved work is done once its chunk ticks");
            h.assertTrue(g.get(farPos) != null, "the far tree is still in the web once its chunk ticks");
            level.setChunkForced(fx, fz, false);
            unlink(h, a, s);
            Web.Node nb = node(h, b), nf = g.get(farPos);
            h.assertTrue(nb.mother() && nf != null && nf.mother() && nf.links().isEmpty(), "each piece left has its own one mother, got " + nb + " and " + nf);
            g.remove(farPos);
            unlink(h, b, s);
        });
    }

    /**
     * Work saved while a chunk did not tick is older than the work queued since, so it is done first. A saved lay done after
     * the clear of the same link would leave threads that nothing takes away again.
     */
    public static void savedWorkOrder(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Graph g = WebGraph.graph(level);
        Settings s = with(List.of(new Settings.ThreadStage(2, Hyphae.THREAD_WISP.get())));
        floor(h);
        BlockPos[] abs = corners(h);
        BlockPos a = abs[0], b = abs[1];
        join(h, a, s, true);
        for (boolean ticked : new boolean[] {false, true}) {
            join(h, b, s, false);
            for (BlockPos c : route(h, a, b)) h.assertTrue(h.getBlockState(c).is(Hyphae.THREAD_WISP.get()), "the link is laid at " + c);
            for (BlockPos c : Threads.path(a, b)) {
                long chunk = net.minecraft.world.level.ChunkPos.pack(c);
                if (!g.hasPending(chunk)) g.addPending(chunk, new Graph.Pending(false, a.asLong(), b.asLong(), 0));
            }
            WebGraph.unlink(level, b.asLong(), s);
            if (ticked) Threads.tick(level);
            Threads.drain(level);
            for (BlockPos c : route(h, a, b)) {
                h.assertTrue(h.getBlockState(c).isAir(), "a saved lay is not done after the newer clear" + (ticked ? " in a tick" : "")
                        + ", got " + h.getBlockState(c) + " at " + c);
            }
        }
        unlink(h, a, s);
        h.succeed();
    }

    // ---- breeding and rot ----------------------------------------------------------------------------------

    private static final net.minecraft.resources.Identifier RED = Hyphae.id("red"), BLUE = Hyphae.id("blue");
    private static final BlockPos LOG = new BlockPos(4, 1, 2);

    private static void setType(GameTestHelper h, BlockPos abs, net.minecraft.resources.Identifier type) {
        Breeding.setType(h.getLevel(), abs.asLong(), type);
    }

    /** A log lying east-west on grass at rel. */
    private static BlockPos lyingLog(GameTestHelper h, BlockPos rel, Block log) {
        h.setBlock(rel.below(), Blocks.GRASS_BLOCK);
        h.setBlock(rel, log.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X));
        return h.absolutePos(rel);
    }

    /** A vanilla entity type by id (the constants moved class between game versions). */
    @SuppressWarnings("unchecked")
    private static <T extends net.minecraft.world.entity.Entity> net.minecraft.world.entity.EntityType<T> mob(String id) {
        return (net.minecraft.world.entity.EntityType<T>) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
    }

    private static RotSite site(GameTestHelper h, BlockPos abs) {
        RotSite s = WebGraph.graph(h.getLevel()).site(abs.asLong());
        h.assertTrue(s != null, "a rotting thing at " + abs);
        return s;
    }

    private static void clearSites(GameTestHelper h, BlockPos... at) {
        for (BlockPos p : at) WebGraph.graph(h.getLevel()).removeSite(p.asLong());
    }

    private static RotFamily family(GameTestHelper h, net.minecraft.resources.Identifier id) {
        RotFamily f = Rot.families(h.getLevel()).flatMap(r -> r.getOptional(id)).orElse(null);
        h.assertTrue(f != null, "a rot family " + id);
        return f;
    }

    /** Each config group that is off left nothing behind: no block, no data registry. Runs with any mix of groups. */
    public static void configGroups(GameTestHelper h) {
        var access = h.getLevel().registryAccess();
        h.assertTrue(access.lookup(Hyphae.SETTINGS).isPresent(), "web settings always load");
        h.assertTrue(access.lookup(Hyphae.MATING_TYPE).isPresent() == Config.mating(), "mating types load only with breeding.mating_types on");
        h.assertTrue(access.lookup(Hyphae.TREE_KIND).isPresent() == Config.fusion(), "tree kinds load only with breeding.fusion on");
        h.assertTrue(access.lookup(Hyphae.FUNGUS).isPresent() == Config.rot(), "fungi load only with a rot group on");
        h.assertTrue(access.lookup(Hyphae.ROT_FAMILY).isPresent() == Config.rot(), "rot families load only with a rot group on");
        h.assertTrue(access.lookup(Hyphae.RULES).isPresent() == Config.rot(), "breeding rules load only with a rot group on");
        h.assertTrue(BuiltInRegistries.BLOCK.containsKey(Hyphae.id("fruiting_body")) == Config.rot(), "fruiting bodies exist only with a rot group on");
        h.assertTrue((Hyphae.FRUIT != null) == Config.rot(), "the fruiting body handle matches its group");
        h.assertTrue(BuiltInRegistries.BLOCK.containsKey(Hyphae.id("remains")) == Config.rotCorpses(), "remains exist only with rot.corpses on");
        h.assertTrue((Hyphae.REMAINS != null) == Config.rotCorpses(), "the remains handle matches its group");
        h.assertTrue(Breeding.typeIds(h.getLevel()).isEmpty() != Config.mating(), "mating types read as none when their group is off");
        h.assertTrue(Rot.families(h.getLevel()).isPresent() == Config.rot(), "rot families read as none when their groups are off");
        if (!Config.rotWood()) {
            h.assertTrue(Rot.familyFor(h.getLevel(), Blocks.OAK_LOG.defaultBlockState()).isEmpty(), "with rot.wood off no log rots");
        }
        if (!Config.rotCorpses()) {
            h.assertTrue(Rot.familyFor(h.getLevel(), mob("cow")).isEmpty(), "with rot.corpses off no mob rots");
        }
        BlockPos a = start(h, A);
        h.assertTrue(node(h, a).mating().isPresent() == Config.mating(), "a spored tree carries a mating type only with its group on");
        clear(h.getLevel(), a);
        h.succeed();
    }

    public static void matingTypesData(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<net.minecraft.resources.Identifier> types = Breeding.typeIds(level);
        h.assertTrue(types.size() == 4, "four mating types by default, got " + types);
        h.assertTrue(Breeding.fuses(level, RED, BLUE), "two different types fuse");
        h.assertTrue(!Breeding.fuses(level, RED, RED), "a type never fuses with itself");
        MatingType red = Breeding.type(level, RED).orElseThrow();
        h.assertTrue(red.gills() == net.minecraft.world.item.DyeColor.RED, "red gills are red");
        BlockPos a = start(h, A);
        h.assertTrue(node(h, a).mating().filter(types::contains).isPresent(), "a spore gives its tree a mating type");
        clear(level, a);
        h.succeed();
    }

    public static void growthTakesType(GameTestHelper h) {
        BlockPos a = start(h, A);
        setType(h, a, BLUE);
        BlockPos b = grow(h, B);
        h.assertTrue(node(h, b).mating().equals(Optional.of(BLUE)), "a tree grown into a web takes its neighbour's type");
        clear(h.getLevel(), a, b);
        h.succeed();
    }

    public static void treeKindVigour(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.setBlock(A, Blocks.OAK_LOG);
        h.setBlock(B, Blocks.BIRCH_LOG);
        long a = h.absolutePos(A).asLong(), b = h.absolutePos(B).asLong();
        h.assertTrue(Math.abs(Breeding.kindFactor(level, a, Map.of(a, "complicated_trees:cherry")) - 1.3f) < 1e-4, "a cherry tree's kind is read by species");
        h.assertTrue(Math.abs(Breeding.kindFactor(level, a, Map.of()) - 1.0f) < 1e-4, "an oak root reads as oak");
        h.assertTrue(Math.abs(Breeding.kindFactor(level, b, Map.of()) - 0.9f) < 1e-4, "a birch root reads as birch");
        Settings s = WebGraph.settings(level);
        Web.Node full = new Web.Node(a, s.maxVigour(), 0, true, List.of());
        Web.Node none = new Web.Node(b, 0, 0, false, List.of());
        h.assertTrue(Math.abs(Breeding.power(level, List.of(full), s, Map.of()) - 1f) < 1e-4, "a full-vigour oak gives full power");
        h.assertTrue(Breeding.power(level, List.of(none), s, Map.of()) == 0f, "no vigour gives no power");
        // what makes up the web counts: at the same vigour a cherry pair is stronger than a birch pair
        Web.Node halfA = new Web.Node(a, s.maxVigour() / 2f, 0, true, List.of());
        Web.Node halfB = new Web.Node(b, s.maxVigour() / 2f, 0, false, List.of());
        float cherry = Breeding.power(level, List.of(halfA, halfB), s, Map.of(a, "complicated_trees:cherry", b, "complicated_trees:cherry"));
        float birch = Breeding.power(level, List.of(halfA, halfB), s, Map.of(a, "complicated_trees:birch", b, "complicated_trees:birch"));
        h.assertTrue(Math.abs(cherry - 0.65f) < 1e-3 && Math.abs(birch - 0.45f) < 1e-3, "half vigour gives cherry 0.65 and birch 0.45, got " + cherry + " and " + birch);
        Rules rules = Rot.rules(level);
        h.assertTrue(rules.speed(cherry) > rules.speed(birch) && rules.rare(cherry) > rules.rare(birch),
                "the stronger web fuses faster and gives rare children more often");
        h.succeed();
    }

    public static void rotCodec(GameTestHelper h) {
        Graph g = new Graph();
        g.put(new Web.Node(5L, 3f, 1, true, List.of()).withMating(Optional.of(RED)).withStrain(Optional.of(Hyphae.id("oyster"))));
        RotSite site = new RotSite(7L, Hyphae.id("oak"), 1, 40, 12, 1,
                List.of(new RotSite.Fruit(8L, Hyphae.id("turkey_tail"), Optional.of(BLUE), true)));
        g.putSite(site);
        Graph back = Graph.CODEC.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE,
                Graph.CODEC.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, g).getOrThrow()).getOrThrow();
        h.assertTrue(site.equals(back.site(7L)), "a rotting thing saves and loads whole");
        h.assertTrue(back.get(5L).mating().equals(Optional.of(RED)) && back.get(5L).strain().equals(Optional.of(Hyphae.id("oyster"))),
                "a tree's mating type and strain save and load");
        h.succeed();
    }

    public static void familyData(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Block[] woods = {Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG, Blocks.JUNGLE_LOG, Blocks.ACACIA_LOG, Blocks.DARK_OAK_LOG,
                Blocks.MANGROVE_LOG, Blocks.CHERRY_LOG, Blocks.PALE_OAK_LOG, Blocks.CRIMSON_STEM, Blocks.WARPED_STEM, Blocks.STRIPPED_OAK_LOG};
        java.util.Set<net.minecraft.resources.Identifier> seen = new java.util.HashSet<>();
        for (Block w : woods) {
            Optional<net.minecraft.resources.Identifier> f = Rot.familyFor(level, w.defaultBlockState());
            h.assertTrue(f.isPresent(), "every vanilla wood rots: " + w);
            seen.add(f.get());
        }
        h.assertTrue(seen.size() == 11, "each wood type has its own family, got " + seen);
        h.assertTrue(Rot.familyFor(level, Blocks.STONE.defaultBlockState()).isEmpty(), "stone does not rot");
        var all = Rot.families(level).orElseThrow();
        for (net.minecraft.resources.Identifier id : all.keySet()) {
            RotFamily f = all.getOptional(id).orElseThrow();
            h.assertTrue(f.stages().size() >= 3, id + " has three stages or more");
            for (RotFamily.Stage st : f.stages()) for (var fungus : st.fungi())
                h.assertTrue(Rot.fungus(level, fungus).isPresent(), id + " names a known fungus " + fungus);
            for (var fungus : f.rare()) h.assertTrue(Rot.fungus(level, fungus).isPresent(), id + " names a known rare fungus " + fungus);
        }
        h.succeed();
    }

    public static void rotWoodSite(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        setType(h, a, RED);
        BlockPos log = lyingLog(h, LOG, Blocks.OAK_LOG);
        h.assertTrue(Rot.startLog(level, log, false).isPresent(), "a log lying on grass near a web starts rotting");
        h.assertTrue(site(h, log).family().equals(Hyphae.id("oak")), "an oak log rots as oak");
        Rot.advance(level, log, 20);
        RotSite s = site(h, log);
        h.assertTrue(s.fruits().size() == 1, "the first stage fruits at once");
        RotSite.Fruit fruit = s.fruits().get(0);
        BlockState fs = level.getBlockState(BlockPos.of(fruit.pos()));
        h.assertTrue(fs.is(Hyphae.FRUIT.get()), "a fruiting body stands on the log");
        Fungus fungus = Rot.fungus(level, fruit.fungus()).orElseThrow();
        h.assertTrue(fs.getValue(FruitBlock.CAP) == fungus.cap() && fs.getValue(FruitBlock.SHAPE) == fungus.shape(), "its cap and shape come from the fungus");
        h.assertTrue(fs.getValue(FruitBlock.GILLS) == net.minecraft.world.item.DyeColor.RED, "its gills show the web's mating type");
        h.assertTrue(fs.getValue(FruitBlock.GLOW) == fungus.glow().orElse(false), "a wild fruit glows only when its fungus says so");
        h.assertTrue(family(h, Hyphae.id("oak")).stages().get(0).fungi().contains(fruit.fungus()), "the fruit belongs to the first stage");
        RotFamily oak = family(h, Hyphae.id("oak"));
        Rot.advance(level, log, oak.stages().get(0).ticks());
        h.assertTrue(site(h, log).stage() == 1, "the log moves to the second stage");
        h.assertTrue(!level.getBlockState(BlockPos.of(fruit.pos())).is(Hyphae.FRUIT.get()), "the first stage's fruit is gone");
        for (int i = 1; i < oak.stages().size(); i++) Rot.advance(level, log, oak.stages().get(i).ticks());
        h.assertTrue(WebGraph.graph(level).site(log.asLong()) == null, "a log rotted through is done");
        h.assertTrue(level.getBlockState(log).isAir(), "nothing is left of the log");
        h.assertTrue(level.getBlockState(log.below()).is(Blocks.PODZOL), "the grass under it becomes podzol");
        clear(level, a);
        h.succeed();
    }

    public static void rotNeedsWeb(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos log = lyingLog(h, LOG, Blocks.BIRCH_LOG);
        h.assertTrue(Rot.startLog(level, log, false).isEmpty(), "with no web, a log does not start rotting");
        h.setBlock(new BlockPos(5, 1, 5), Blocks.OAK_LOG);
        BlockPos upright = h.absolutePos(new BlockPos(5, 1, 5));
        BlockPos a = start(h, A);
        h.assertTrue(Rot.startLog(level, upright, false).isEmpty(), "a standing log does not rot");
        h.assertTrue(Rot.startLog(level, log, false).isPresent(), "a web in reach starts it");
        h.assertTrue(Rot.startLog(level, a, true).isEmpty(), "a web tree's own root never rots");
        clear(level, a);
        Rot.advance(level, log, 5000);
        h.assertTrue(site(h, log).progress() == 0, "with its web gone a log stops rotting");
        clearSites(h, log);
        h.succeed();
    }

    public static void sporeStartsRot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        h.setBlock(new BlockPos(4, 1, 1), Blocks.SPRUCE_LOG);
        BlockPos log = h.absolutePos(new BlockPos(4, 1, 1));
        var player = FakePlayerFactory.getMinecraft(level);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Hyphae.SPORE.get()));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(log), net.minecraft.core.Direction.UP, log, false);
        Hyphae.SPORE.get().useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        h.assertTrue(site(h, log).family().equals(Hyphae.id("spruce")), "a spore sets a standing spruce log rotting");
        clearSites(h, log);
        clear(level, a);
        h.succeed();
    }

    /** Two web trees of the given types next to a lying oak log; returns {a, c, log}. */
    private static BlockPos[] pair(GameTestHelper h, net.minecraft.resources.Identifier ta, net.minecraft.resources.Identifier tc) {
        floor(h);
        BlockPos a = start(h, A);
        h.setBlock(C, Blocks.OAK_LOG);
        BlockPos c = h.absolutePos(C);
        h.assertTrue(joined(h, c, Settings.DEFAULT, true), "a second tree joins");
        setType(h, a, ta);
        setType(h, c, tc);
        BlockPos log = lyingLog(h, LOG, Blocks.OAK_LOG);
        h.assertTrue(Rot.startLog(h.getLevel(), log, false).isPresent(), "the log starts rotting");
        return new BlockPos[]{a, c, log};
    }

    /**
     * The main loop the way a player does it: a spore on one tree, more trees grown into the web, a log laid down, and a
     * spore on one of the linked trees. No type or vigour is set by hand.
     */
    public static void grownWebBreeds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
        var up = net.minecraft.core.Direction.UP;
        BlockPos a = grow(h, A);
        h.assertTrue(use(h, Hyphae.SPORE.get(), a, up) == 1, "a spore starts the web");
        BlockPos b = grow(h, B), c = grow(h, C);
        h.assertTrue(node(h, a).mating().isPresent() && node(h, a).mating().equals(node(h, b).mating()) && node(h, a).mating().equals(node(h, c).mating()),
                "trees grown into a web copy its type");
        h.setBlock(LOG.west(), Blocks.DIRT);
        use(h, net.minecraft.world.item.Items.OAK_LOG, h.absolutePos(LOG.west()), net.minecraft.core.Direction.EAST);
        h.setBlock(LOG.west(), Blocks.AIR);
        BlockPos log = h.absolutePos(LOG);
        h.assertTrue(site(h, log).family().equals(Hyphae.id("oak")), "a log laid on its side starts rotting");
        int ticks = Rot.rules(level).fusionTicks();
        Rot.advance(level, log, ticks);
        h.assertTrue(site(h, log).children() == 0, "one type alone does not fuse");
        h.assertTrue(use(h, Hyphae.SPORE.get(), b, up) == 1, "a spore on a linked tree is used up");
        var ta = node(h, a).mating().orElseThrow();
        var tb = node(h, b).mating().orElseThrow();
        h.assertTrue(Breeding.fuses(level, ta, tb), "it gives the tree a type that fuses with its old one, got " + ta + " and " + tb);
        Rot.advance(level, log, ticks);
        h.assertTrue(site(h, log).children() == 1, "the web now breeds a child");
        level.removeBlock(log, false);
        Rot.advance(level, log, 1);
        clear(level, a, b, c);
        h.succeed();
    }

    /** A pair still fuses after any number of children. */
    public static void pairKeepsFusing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos[] p = pair(h, RED, BLUE);
        int ticks = Rot.rules(level).fusionTicks();
        for (int i = 0; i < 40; i++) {
            h.assertTrue(Rot.startLog(level, p[2], false).isPresent() && site(h, p[2]).stage() == 0, "a new log starts rotting");
            Rot.advance(level, p[2], ticks);
            h.assertTrue(site(h, p[2]).children() == 1, "the pair fuses again after " + i + " children, types " + node(h, p[0]).mating() + " and " + node(h, p[1]).mating());
        }
        level.removeBlock(p[2], false);
        Rot.advance(level, p[2], 1);
        clear(level, p[0], p[1]);
        h.succeed();
    }

    /** A child stands until its log is gone, and a tree that carries a rare fungus fruits it again. */
    public static void childrenStay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos[] p = pair(h, RED, BLUE);
        RotFamily oak = family(h, Hyphae.id("oak"));
        Rot.advance(level, p[2], Rot.rules(level).fusionTicks());
        RotSite.Fruit child = site(h, p[2]).fruits().stream().filter(RotSite.Fruit::child).findFirst().orElseThrow();
        BlockPos at = BlockPos.of(child.pos());
        h.assertTrue(level.getBlockState(at).is(Hyphae.FRUIT.get()), "the child stands on the log");
        Rot.advance(level, p[2], oak.stages().get(0).ticks());
        h.assertTrue(site(h, p[2]).stage() == 1 && level.getBlockState(at).is(Hyphae.FRUIT.get()), "the child outlives its stage");
        level.removeBlock(p[2], false);
        Rot.advance(level, p[2], 1);
        h.assertTrue(level.getBlockState(at).isAir(), "the child goes with its log");
        var rare = oak.rare().get(0);
        for (int i = 0; i < 2; i++) WebGraph.graph(level).put(node(h, p[i]).withStrain(Optional.of(rare)));
        lyingLog(h, LOG, Blocks.OAK_LOG);
        h.assertTrue(Rot.startLog(level, p[2], false).isPresent(), "a new log starts rotting");
        Rot.advance(level, p[2], 20);
        h.assertTrue(site(h, p[2]).fruits().get(0).fungus().equals(rare), "a carried rare fungus fruits again, got " + site(h, p[2]).fruits());
        level.removeBlock(p[2], false);
        Rot.advance(level, p[2], 1);
        clear(level, p[0], p[1]);
        h.succeed();
    }

    /** Digging a rotting log up ends its rot, and a new block in its place starts its own. */
    public static void freshLogStartsOver(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        BlockPos log = lyingLog(h, LOG, Blocks.OAK_LOG);
        Rot.startLog(level, log, false);
        Rot.advance(level, log, family(h, Hyphae.id("oak")).stages().get(0).ticks());
        h.assertTrue(site(h, log).stage() == 1, "the log is in its second stage");
        FakePlayerFactory.getMinecraft(level).gameMode.destroyBlock(log);
        h.assertTrue(WebGraph.graph(level).site(log.asLong()) == null, "a log dug up is no longer rotting");
        lyingLog(h, LOG, Blocks.OAK_LOG);
        Rot.startLog(level, log, false);
        Rot.advance(level, log, family(h, Hyphae.id("oak")).stages().get(0).ticks());
        lyingLog(h, LOG, Blocks.BIRCH_LOG);
        Rot.startLog(level, log, false);
        h.assertTrue(site(h, log).family().equals(Hyphae.id("birch")) && site(h, log).stage() == 0, "a birch log in its place rots as birch from the start");
        level.removeBlock(log, false);
        Rot.advance(level, log, 1);
        clear(level, a);
        h.succeed();
    }

    public static void fusionChild(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos[] p = pair(h, RED, BLUE);
        Rules rules = Rot.rules(level);
        Rot.advance(level, p[2], rules.fusionTicks());
        RotSite s = site(h, p[2]);
        h.assertTrue(s.children() == 1, "red and blue fuse within fusion_ticks");
        RotSite.Fruit child = s.fruits().stream().filter(RotSite.Fruit::child).findFirst().orElse(null);
        h.assertTrue(child != null, "the child strain fruits on the log");
        RotFamily oak = family(h, Hyphae.id("oak"));
        h.assertTrue(oak.stages().get(0).fungi().contains(child.fungus()) || oak.rare().contains(child.fungus()), "the child is a stage or rare fungus");
        if (child.pos() != Long.MIN_VALUE) {
            BlockState cs = level.getBlockState(BlockPos.of(child.pos()));
            boolean glows = Rot.fungus(level, child.fungus()).orElseThrow().glow().orElse(oak.rare().contains(child.fungus()));
            h.assertTrue(cs.getValue(FruitBlock.GLOW) == glows, "a rare child glows at night, a common one does not");
        }
        boolean taken = node(h, p[0]).strain().equals(Optional.of(child.fungus())) || node(h, p[1]).strain().equals(Optional.of(child.fungus()));
        h.assertTrue(taken, "a parent tree takes up the child strain");
        Rot.advance(level, p[2], rules.fusionTicks());
        h.assertTrue(site(h, p[2]).children() == 1, "one child per stage by default");
        clearSites(h, p[2]);
        clear(level, p[0], p[1]);
        h.succeed();
    }

    public static void noFusionSameType(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos[] p = pair(h, RED, RED);
        Rot.advance(level, p[2], Rot.rules(level).fusionTicks() * 2);
        RotSite s = site(h, p[2]);
        h.assertTrue(s.children() == 0 && s.fusion() == 0, "trees of one type never fuse");
        clearSites(h, p[2]);
        clear(level, p[0], p[1]);
        h.succeed();
    }

    public static void vigourSpeedsFusion(GameTestHelper h) {
        Rules d = Rules.DEFAULT;
        h.assertTrue(d.speed(0) == 1f && d.speed(1) == 2f, "full vigour halves fusion time");
        h.assertTrue(Math.abs(d.rare(0) - 0.05f) < 1e-6 && Math.abs(d.rare(1) - 0.25f) < 1e-6, "the rare chance runs 5% to 25%");
        ServerLevel level = h.getLevel();
        BlockPos[] p = pair(h, RED, BLUE);
        Graph g = WebGraph.graph(level);
        for (int i = 0; i < 2; i++) g.put(node(h, p[i]).withVigour(0));
        int half = Rot.rules(level).fusionTicks() / 2;
        Rot.advance(level, p[2], half);
        h.assertTrue(site(h, p[2]).children() == 0, "with no vigour, half the time is not enough");
        clearSites(h, p[2]);
        h.assertTrue(Rot.startLog(level, p[2], false).isPresent(), "the log starts again");
        float max = WebGraph.settings(level).maxVigour();
        for (int i = 0; i < 2; i++) g.put(node(h, p[i]).withVigour(max));
        Rot.advance(level, p[2], half);
        h.assertTrue(site(h, p[2]).children() == 1, "at full vigour, half the time is enough");
        clearSites(h, p[2]);
        clear(level, p[0], p[1]);
        h.succeed();
    }

    public static void corpseFamilies(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.assertTrue(Rot.familyFor(level, mob("zombie")).equals(Optional.of(Hyphae.id("undead"))), "a zombie rots as undead");
        h.assertTrue(Rot.familyFor(level, mob("spider")).equals(Optional.of(Hyphae.id("arthropod"))), "a spider rots as arthropod");
        h.assertTrue(Rot.familyFor(level, mob("cow")).equals(Optional.of(Hyphae.id("livestock"))), "a cow rots as livestock");
        h.assertTrue(Rot.familyFor(level, mob("breeze")).equals(Optional.of(Hyphae.id("carrion"))), "anything else rots as carrion");
        h.assertTrue(Rot.familyFor(level, mob("iron_golem")).isEmpty(), "a golem leaves no remains");
        h.succeed();
    }

    public static void corpseRot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        BlockPos rel = new BlockPos(4, 1, 2);
        h.setBlock(rel.below(), Blocks.GRASS_BLOCK);
        net.minecraft.world.entity.Entity pig = h.spawn(mob("pig"), rel);
        pig.kill(level);
        BlockPos at = h.absolutePos(rel);
        h.assertTrue(level.getBlockState(at).is(Hyphae.REMAINS.get()), "a pig that dies near a web leaves remains");
        h.assertTrue(site(h, at).family().equals(Hyphae.id("livestock")), "the remains rot as livestock");
        RotFamily f = family(h, Hyphae.id("livestock"));
        for (RotFamily.Stage st : f.stages()) Rot.advance(level, at, st.ticks());
        h.assertTrue(level.getBlockState(at).isAir(), "the remains rot away");
        h.assertTrue(level.getBlockState(at.below()).is(Blocks.MYCELIUM), "the ground under them becomes mycelium");
        clear(level, a);
        h.succeed();
    }

    /** Remains fall to the ground, lie on farmland, and carry their fungi on top of the heap. */
    public static void remainsLand(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        BlockPos rel = new BlockPos(4, 1, 2), at = h.absolutePos(rel);
        h.assertTrue(Rot.startRemains(level, at.above(3), mob("phantom")).isPresent() && level.getBlockState(at).is(Hyphae.REMAINS.get()),
                "a phantom killed in the air leaves remains on the ground");
        Rot.advance(level, at, 20);
        BlockState top = level.getBlockState(at.above());
        h.assertTrue(top.is(Hyphae.FRUIT.get()) && top.getValue(FruitBlock.FACE) == net.minecraft.core.Direction.DOWN, "its fungus sits on the low heap, got " + top);
        level.removeBlock(at, false);
        Rot.advance(level, at, 1);
        h.assertTrue(level.getBlockState(at.above()).isAir(), "its fungus goes with it");
        h.setBlock(rel.below(), Blocks.FARMLAND);
        h.assertTrue(Rot.startRemains(level, at.below(), mob("cow")).isPresent() && level.getBlockState(at).is(Hyphae.REMAINS.get()),
                "a cow that dies on farmland leaves remains on it");
        h.assertTrue(level.getBlockState(at.below()).is(Blocks.FARMLAND) && Blocks.FARMLAND.defaultBlockState().canSurvive(level, at.below()), "the farmland stays");
        level.removeBlock(at, false);
        Rot.advance(level, at, 1);
        clear(level, a);
        h.succeed();
    }

    /** With mob drops switched off no remains are left. */
    public static void remainsNeedDrops(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        BlockPos rel = new BlockPos(4, 1, 2);
        var rule = net.minecraft.world.level.gamerules.GameRules.MOB_DROPS;
        level.getGameRules().set(rule, false, level.getServer());
        h.spawn(mob("pig"), rel).kill(level);
        level.getGameRules().set(rule, true, level.getServer());
        h.assertTrue(h.getBlockState(rel).isAir(), "no remains with mob drops off");
        clear(level, a);
        h.succeed();
    }

    /** A mob that dies in water near a web leaves no remains, and the water stays. */
    public static void remainsKeepWater(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos a = start(h, A);
        BlockPos rel = new BlockPos(4, 1, 2);
        h.setBlock(rel, Blocks.WATER);
        BlockPos at = h.absolutePos(rel);
        h.assertTrue(Rot.startRemains(level, at, mob("pig")).isEmpty(), "no remains in water");
        h.assertTrue(level.getBlockState(at).is(Blocks.WATER), "the water is still there");
        h.setBlock(rel, Blocks.AIR);
        clear(level, a);
        h.succeed();
    }

    /** Vigour settings below zero are refused by the datapack reader. */
    public static void settingsRanges(GameTestHelper h) {
        for (String field : List.of("start_vigour", "max_vigour", "mother_floor", "fall_drop")) {
            com.google.gson.JsonObject json = new com.google.gson.JsonObject();
            json.addProperty(field, -5);
            h.assertTrue(Settings.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).isError(), field + " below zero is refused");
        }
        h.assertTrue(Settings.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonObject()).isSuccess(),
                "empty settings take the defaults");
        h.succeed();
    }
}
