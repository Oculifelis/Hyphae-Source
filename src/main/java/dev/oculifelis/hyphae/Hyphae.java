package dev.oculifelis.hyphae;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

@Mod(Hyphae.MODID)
public final class Hyphae {
    public static final String MODID = "hyphae";

    /** Web tuning, read from data/<ns>/hyphae/settings/default.json. */
    public static final ResourceKey<Registry<Settings>> SETTINGS = ResourceKey.createRegistryKey(id("settings"));
    /** Trees whose root block is in this tag never join a web. */
    public static final TagKey<Block> NEVER_JOINS = TagKey.create(Registries.BLOCK, id("never_joins"));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);
    /** The level's whole web, saved with the level, and the thread work waiting on unloaded chunks. */
    public static final Supplier<AttachmentType<Graph>> WEB = ATTACHMENTS.register("web",
            () -> AttachmentType.builder(() -> new Graph()).serialize(Graph.CODEC).build());

    /** Blocks that webbed soil blends into at its edges (grass by default). */
    public static final TagKey<Block> BLENDS_INTO = TagKey.create(Registries.BLOCK, id("blends_into"));

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    /** Stage 5-6 and stage 7 ground. No item: only the web places them. */
    public static final DeferredBlock<WebbedSoilBlock> WEBBED_SOIL = BLOCKS.registerBlock("webbed_soil", WebbedSoilBlock::new,
            () -> BlockBehaviour.Properties.ofFullCopy(Blocks.ROOTED_DIRT));
    public static final DeferredBlock<WebbedSoilBlock> WEBBED_SOIL_DENSE = BLOCKS.registerBlock("webbed_soil_dense", WebbedSoilBlock::new,
            () -> BlockBehaviour.Properties.ofFullCopy(Blocks.ROOTED_DIRT));

    /** Blocks a thread draws a strand towards: other threads and tree trunks by default. */
    public static final TagKey<Block> THREADS_CONNECT_TO = TagKey.create(Registries.BLOCK, id("threads_connect_to"));

    /** Ground the web may turn into webbed soil (grass and dirt by default). Nothing else is ever converted. */
    public static final TagKey<Block> WEB_SOIL_REPLACEABLE = TagKey.create(Registries.BLOCK, id("web_soil_replaceable"));

    /** Wild plants a thread or a mob's remains may take the place of. Nothing else but air and one layer of snow. */
    public static final TagKey<Block> WEB_COVERS = TagKey.create(Registries.BLOCK, id("web_covers"));

    /** Ground a log starts rotting on, and that a rotted thing turns into podzol or mycelium. */
    public static final TagKey<Block> ROT_GROUND = TagKey.create(Registries.BLOCK, id("rot_ground"));

    /** Rotting blocks besides logs whose rot Jade shows. */
    public static final TagKey<Block> SHOWS_ROT = TagKey.create(Registries.BLOCK, id("shows_rot"));

    /** Mobs that leave no remains (golems by default). */
    public static final TagKey<EntityType<?>> LEAVES_NO_REMAINS = TagKey.create(Registries.ENTITY_TYPE, id("leaves_no_remains"));

    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, MODID);
    /** The drifting wisp a stage 1 web shows along its links. */
    public static final Supplier<SimpleParticleType> WISP = PARTICLES.register("wisp", () -> new SimpleParticleType(false));

    /** Stage 1: an invisible marker along the links that only gives off wisps on the client. */
    public static final DeferredBlock<WispBlock> THREAD_WISP = BLOCKS.registerBlock("thread_wisp", WispBlock::new,
            () -> BlockBehaviour.Properties.of().noCollision().replaceable().noLootTable().noOcclusion()
                    .pushReaction(PushReaction.DESTROY));

    /** Stages 2-4, laid by the web along its links. No items: only the web places them. */
    public static final DeferredBlock<ThreadBlock> THREAD_THIN = thread("thread_thin", 1.0);
    public static final DeferredBlock<ThreadBlock> THREAD_THICK = thread("thread_thick", 1.0);
    public static final DeferredBlock<ThreadBlock> THREAD_RAISED = thread("thread_raised", 2.0);

    private static DeferredBlock<ThreadBlock> thread(String name, double height) {
        return BLOCKS.registerBlock(name, p -> new ThreadBlock(p, height), () -> BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOL).noCollision().instabreak().replaceable().noOcclusion()
                .sound(SoundType.ROOTS).pushReaction(PushReaction.DESTROY));
    }

    /** Mating types, tree kinds, fungi, rot families and breeding rules: data/<ns>/hyphae/<name>/*.json. */
    public static final ResourceKey<Registry<MatingType>> MATING_TYPE = ResourceKey.createRegistryKey(id("mating_type"));
    public static final ResourceKey<Registry<TreeKind>> TREE_KIND = ResourceKey.createRegistryKey(id("tree_kind"));
    public static final ResourceKey<Registry<Fungus>> FUNGUS = ResourceKey.createRegistryKey(id("fungus"));
    public static final ResourceKey<Registry<RotFamily>> ROT_FAMILY = ResourceKey.createRegistryKey(id("rot_family"));
    public static final ResourceKey<Registry<Rules>> RULES = ResourceKey.createRegistryKey(id("rules"));

    /** A fungus fruiting on a rotting thing. Registered only while a rot group is on. */
    public static DeferredBlock<FruitBlock> FRUIT;
    /** A mob's remains near a web. Registered only while rot.corpses is on. */
    public static DeferredBlock<RemainsBlock> REMAINS;

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<SporeItem> SPORE = ITEMS.registerItem("hyphae_spore", SporeItem::new);

    public Hyphae(IEventBus bus, ModContainer container) {
        Config.register(container);
        if (Config.rot()) {
            FRUIT = BLOCKS.registerBlock("fruiting_body", FruitBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_WHITE).noCollision().instabreak().noOcclusion().noLootTable()
                    .sound(SoundType.FUNGUS).pushReaction(PushReaction.DESTROY));
        }
        if (Config.rotCorpses()) {
            REMAINS = BLOCKS.registerBlock("remains", RemainsBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_BROWN).strength(0.5f).noOcclusion().forceSolidOff()
                    .sound(SoundType.BONE_BLOCK).pushReaction(PushReaction.DESTROY));
        }
        ATTACHMENTS.register(bus);
        BLOCKS.register(bus);
        PARTICLES.register(bus);
        ITEMS.register(bus);
        bus.addListener((DataPackRegistryEvent.NewRegistry event) -> {
            event.dataPackRegistry(SETTINGS, Settings.CODEC);
            if (Config.mating()) event.dataPackRegistry(MATING_TYPE, MatingType.CODEC);
            if (Config.fusion()) event.dataPackRegistry(TREE_KIND, TreeKind.CODEC);
            if (Config.rot()) {
                event.dataPackRegistry(FUNGUS, Fungus.CODEC);
                event.dataPackRegistry(ROT_FAMILY, RotFamily.CODEC);
                event.dataPackRegistry(RULES, Rules.CODEC);
            }
        });
        if (Config.rot()) {
            NeoForge.EVENT_BUS.addListener(Rot::onTick);
            NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> Rot.stopped());
        }
        if (Config.rotWood()) NeoForge.EVENT_BUS.addListener(Rot::onPlace);
        // last, so drops another mod cancels leave no remains
        if (Config.rotCorpses()) NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDropsEvent.class, Rot::onDrops);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) event.accept(SPORE.get());
        });
        registerGameTests(bus);
    }

    /** The GameTests live only in the dev run's classes; the released jar leaves them out. */
    private static void registerGameTests(IEventBus bus) {
        try {
            Class.forName("dev.oculifelis.hyphae.test.HyphaeGameTests").getMethod("register", IEventBus.class).invoke(null, bus);
        } catch (ClassNotFoundException e) {
            // released jar: no tests
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Hyphae GameTests failed to register", e);
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MODID, path);
    }
}
