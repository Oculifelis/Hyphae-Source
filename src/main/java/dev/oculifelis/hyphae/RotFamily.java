package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Optional;

/**
 * One decay succession family, from data/<ns>/hyphae/rot_family/<name>.json. A family rots either blocks (a wood
 * type's logs) or the remains of entities (a mob kind); fallback marks the family for mobs no other family names.
 * stages run in order, each for ticks game ticks while a web reaches the rotting thing, and each lists the fungi that
 * fruit there in that stage. rare lists the fungi a fusion can give instead, by chance. When the last stage ends the
 * rotting thing is gone, and the ground under it becomes enrich when it is in hyphae:rot_ground.
 */
public record RotFamily(Optional<HolderSet<Block>> blocks, Optional<HolderSet<EntityType<?>>> entities, boolean fallback,
                        List<Stage> stages, List<Identifier> rare, Optional<Block> enrich) {
    public record Stage(int ticks, List<Identifier> fungi) {
        public static final Codec<Stage> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(20, 1_000_000).fieldOf("ticks").forGetter(Stage::ticks),
                Identifier.CODEC.listOf(1, 64).fieldOf("fungi").forGetter(Stage::fungi)
        ).apply(i, Stage::new));
    }

    public static final Codec<RotFamily> CODEC = RecordCodecBuilder.create(i -> i.group(
            RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("blocks").forGetter(RotFamily::blocks),
            RegistryCodecs.homogeneousList(Registries.ENTITY_TYPE).optionalFieldOf("entities").forGetter(RotFamily::entities),
            Codec.BOOL.optionalFieldOf("fallback", false).forGetter(RotFamily::fallback),
            Stage.CODEC.listOf(1, 16).fieldOf("stages").forGetter(RotFamily::stages),
            Identifier.CODEC.listOf().optionalFieldOf("rare", List.of()).forGetter(RotFamily::rare),
            BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf("enrich").forGetter(RotFamily::enrich)
    ).apply(i, RotFamily::new));

    public boolean corpse() {
        return blocks.isEmpty();
    }
}
