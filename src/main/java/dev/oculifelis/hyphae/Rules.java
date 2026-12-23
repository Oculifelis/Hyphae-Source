package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Breeding and rot tuning, from data/<ns>/hyphae/rules/default.json.
 * reach: how far (blocks) a web tree's root reaches to colonise a rotting thing; colonisers: the most trees that colonise one.
 * every / budget: the rot pass runs every this many ticks over at most budget loaded rotting things.
 * per_chunk: the most rotting things one chunk holds.
 * fusion_ticks: ticks two compatible strains need to fuse at no vigour; full vigour divides it by max_speed.
 * rare_chance to rare_chance_max: the chance a child is one of the family's rare fungi, from no vigour to full.
 * fusions_per_stage: the most children one rotting thing fruits in each stage.
 */
public record Rules(int reach, int colonisers, int every, int budget, int perChunk, int fusionTicks, float maxSpeed,
                    float rareChance, float rareChanceMax, int fusionsPerStage) {
    public static final Rules DEFAULT = new Rules(8, 4, 100, 32, 16, 2400, 2f, 0.05f, 0.25f, 1);

    public static final Codec<Rules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 32).optionalFieldOf("reach", DEFAULT.reach).forGetter(Rules::reach),
            Codec.intRange(1, 16).optionalFieldOf("colonisers", DEFAULT.colonisers).forGetter(Rules::colonisers),
            Codec.intRange(1, 12000).optionalFieldOf("every", DEFAULT.every).forGetter(Rules::every),
            Codec.intRange(1, 4096).optionalFieldOf("budget", DEFAULT.budget).forGetter(Rules::budget),
            Codec.intRange(1, 1024).optionalFieldOf("per_chunk", DEFAULT.perChunk).forGetter(Rules::perChunk),
            Codec.intRange(20, 1_000_000).optionalFieldOf("fusion_ticks", DEFAULT.fusionTicks).forGetter(Rules::fusionTicks),
            Codec.floatRange(1f, 16f).optionalFieldOf("max_speed", DEFAULT.maxSpeed).forGetter(Rules::maxSpeed),
            Codec.floatRange(0f, 1f).optionalFieldOf("rare_chance", DEFAULT.rareChance).forGetter(Rules::rareChance),
            Codec.floatRange(0f, 1f).optionalFieldOf("rare_chance_max", DEFAULT.rareChanceMax).forGetter(Rules::rareChanceMax),
            Codec.intRange(0, 16).optionalFieldOf("fusions_per_stage", DEFAULT.fusionsPerStage).forGetter(Rules::fusionsPerStage)
    ).apply(i, Rules::new));

    /** How much faster fusion runs at power (0 to 1): 1 at none, max_speed at full. */
    public float speed(float power) {
        return 1f + (maxSpeed - 1f) * clamp(power);
    }

    /** The chance a child is rare at power (0 to 1). */
    public float rare(float power) {
        return rareChance + (rareChanceMax - rareChance) * clamp(power);
    }

    private static float clamp(float p) {
        return Math.max(0f, Math.min(1f, p));
    }
}
