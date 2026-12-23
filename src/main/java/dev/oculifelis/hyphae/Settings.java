package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Web tuning from data. Range is in blocks between roots; vigour runs 0 to max_vigour.
 * start_vigour is what a tree has with no neighbours, age or food; vigour_from is what raises it from there.
 * share_rate is the part of the vigour gap two linked trees close each time they share.
 * max_nodes caps how many joined trees may stand in one chunk.
 * budget caps how many nodes one sharing pass visits, and how many joined trees one validity check looks at.
 * lay_budget caps how many links get their threads and soil laid or cleared in one tick; the rest wait for later ticks.
 * threads lists the thread block a web lays along its links once it holds at least min_trees trees; later entries
 * are higher stages and replace lower ones. A stage may also name a ground block that replaces the soil under its
 * links (only blocks in hyphae:web_soil_replaceable), spread about width blocks to each side in a ragged, wandering
 * strip, or in blobs along the link when blobs is set.
 */
public record Settings(int range, int maxLinks, int maxNodes, float shareRate, float startVigour, float maxVigour,
                       float motherFloor, float fallDrop, int budget, List<ThreadStage> threads, int layBudget,
                       VigourFrom vigour) {
    /**
     * What raises a linked tree's vigour: per_link for each tree it links to, age for a tree linked for age_days days
     * (less before that), and feeding: spore and bone_meal are what one of each gives, which wears off by feed_loss a day.
     * Each time a tree shares it closes drift of the gap to that sum. The mother of a web of two or more goes to max_vigour.
     */
    public record VigourFrom(float perLink, float age, float ageDays, float spore, float boneMeal, float feedLoss, float drift) {
        public static final VigourFrom DEFAULT = new VigourFrom(5f, 30f, 14f, 25f, 5f, 5f, 0.05f);
        public static final Codec<VigourFrom> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0f, 1_000_000f).optionalFieldOf("per_link", DEFAULT.perLink).forGetter(VigourFrom::perLink),
                Codec.floatRange(0f, 1_000_000f).optionalFieldOf("age", DEFAULT.age).forGetter(VigourFrom::age),
                Codec.floatRange(0.01f, 100_000f).optionalFieldOf("age_days", DEFAULT.ageDays).forGetter(VigourFrom::ageDays),
                Codec.floatRange(0f, 1_000_000f).optionalFieldOf("spore", DEFAULT.spore).forGetter(VigourFrom::spore),
                Codec.floatRange(0f, 1_000_000f).optionalFieldOf("bone_meal", DEFAULT.boneMeal).forGetter(VigourFrom::boneMeal),
                Codec.floatRange(0f, 1_000_000f).optionalFieldOf("feed_loss", DEFAULT.feedLoss).forGetter(VigourFrom::feedLoss),
                Codec.floatRange(0f, 1f).optionalFieldOf("drift", DEFAULT.drift).forGetter(VigourFrom::drift)
        ).apply(i, VigourFrom::new));
    }

    /** One thread stage: the block laid once a web holds min_trees trees, and the ground it webs, if any. */
    public record ThreadStage(int minTrees, Block block, Optional<Block> ground, int width, boolean blobs) {
        public ThreadStage(int minTrees, Block block) {
            this(minTrees, block, Optional.empty(), 0, false);
        }

        public ThreadStage(int minTrees, Block block, Optional<Block> ground, int width) {
            this(minTrees, block, ground, width, false);
        }

        public static final Codec<ThreadStage> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(2, 4096).fieldOf("min_trees").forGetter(ThreadStage::minTrees),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("block").forGetter(ThreadStage::block),
                BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf("ground").forGetter(ThreadStage::ground),
                Codec.intRange(0, 4).optionalFieldOf("width", 0).forGetter(ThreadStage::width),
                Codec.BOOL.optionalFieldOf("blobs", false).forGetter(ThreadStage::blobs)
        ).apply(i, ThreadStage::new));
    }

    public static final int LAY_BUDGET = 16;
    public static final Settings DEFAULT = new Settings(12, 8, 64, 0.1f, 30f, 100f, 40f, 20f, 64, List.of());

    public Settings {
        threads = threads.stream().sorted(Comparator.comparingInt(ThreadStage::minTrees)).toList();
    }

    public Settings(int range, int maxLinks, int maxNodes, float shareRate, float startVigour, float maxVigour,
                    float motherFloor, float fallDrop, int budget, List<ThreadStage> threads) {
        this(range, maxLinks, maxNodes, shareRate, startVigour, maxVigour, motherFloor, fallDrop, budget, threads, LAY_BUDGET, VigourFrom.DEFAULT);
    }

    public Settings withLayBudget(int lay) {
        return new Settings(range, maxLinks, maxNodes, shareRate, startVigour, maxVigour, motherFloor, fallDrop, budget, threads, lay, vigour);
    }

    /** The highest stage a web of size trees has reached, as its index in threads; -1 for none. */
    public int stageFor(int size) {
        int stage = -1;
        for (int i = 0; i < threads.size(); i++) if (size >= threads.get(i).minTrees()) stage = i;
        return stage;
    }

    /** The index in threads of block, or -1 when it is no thread stage. */
    public int stageOf(Block block) {
        for (int i = 0; i < threads.size(); i++) if (threads.get(i).block() == block) return i;
        return -1;
    }

    /** The first stage index whose ground is block, or -1; a higher rank replaces a lower one. */
    public int groundRank(Block block) {
        for (int i = 0; i < threads.size(); i++) if (threads.get(i).ground().orElse(null) == block) return i;
        return -1;
    }

    /** The widest ground spread of any stage, which is how far fading looks to each side of a link. */
    public int maxWidth() {
        return threads.stream().filter(t -> t.ground().isPresent()).mapToInt(ThreadStage::width).max().orElse(0);
    }

    public Optional<Block> threadBlock(int stage) {
        return stage < 0 || stage >= threads.size() ? Optional.empty() : Optional.of(threads.get(stage).block());
    }

    public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 64).optionalFieldOf("range", DEFAULT.range).forGetter(Settings::range),
            Codec.intRange(1, 32).optionalFieldOf("max_links", DEFAULT.maxLinks).forGetter(Settings::maxLinks),
            Codec.intRange(1, 1024).optionalFieldOf("max_nodes", DEFAULT.maxNodes).forGetter(Settings::maxNodes),
            Codec.floatRange(0f, 1f).optionalFieldOf("share_rate", DEFAULT.shareRate).forGetter(Settings::shareRate),
            Codec.floatRange(0f, 1_000_000f).optionalFieldOf("start_vigour", DEFAULT.startVigour).forGetter(Settings::startVigour),
            Codec.floatRange(0f, 1_000_000f).optionalFieldOf("max_vigour", DEFAULT.maxVigour).forGetter(Settings::maxVigour),
            Codec.floatRange(0f, 1_000_000f).optionalFieldOf("mother_floor", DEFAULT.motherFloor).forGetter(Settings::motherFloor),
            Codec.floatRange(0f, 1_000_000f).optionalFieldOf("fall_drop", DEFAULT.fallDrop).forGetter(Settings::fallDrop),
            Codec.intRange(1, 4096).optionalFieldOf("budget", DEFAULT.budget).forGetter(Settings::budget),
            ThreadStage.CODEC.listOf().optionalFieldOf("threads", List.of()).forGetter(Settings::threads),
            Codec.intRange(1, 4096).optionalFieldOf("lay_budget", LAY_BUDGET).forGetter(Settings::layBudget),
            VigourFrom.CODEC.optionalFieldOf("vigour_from", VigourFrom.DEFAULT).forGetter(Settings::vigour)
    ).apply(i, Settings::new));
}
