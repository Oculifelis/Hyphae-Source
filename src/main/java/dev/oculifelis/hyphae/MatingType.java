package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;

import java.util.List;
import java.util.Optional;

/**
 * One mating type, from data/<ns>/hyphae/mating_type/<name>.json. gills is the dye colour its fruiting bodies' gills
 * show. fuses_with lists the types it fuses with; left out, it fuses with every other type. A type never fuses with
 * itself, and a pair fuses only when each side allows the other.
 */
public record MatingType(DyeColor gills, Optional<List<Identifier>> fusesWith) {
    public static final Codec<MatingType> CODEC = RecordCodecBuilder.create(i -> i.group(
            DyeColor.CODEC.fieldOf("gills").forGetter(MatingType::gills),
            Identifier.CODEC.listOf().optionalFieldOf("fuses_with").forGetter(MatingType::fusesWith)
    ).apply(i, MatingType::new));

    boolean lists(Identifier other) {
        return fusesWith.map(l -> l.contains(other)).orElse(true);
    }
}
