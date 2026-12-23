package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Optional;

/**
 * What one kind of tree gives the web it is part of, from data/<ns>/hyphae/tree_kind/<name>.json. A tree matches by its
 * Complicated Trees species (species) first, else by its root block (logs). vigour scales that tree's share of a web's
 * strength on a rotting thing: 1 is plain, above 1 fuses faster and gives rarer children.
 */
public record TreeKind(List<String> species, Optional<HolderSet<Block>> logs, float vigour) {
    public static final Codec<TreeKind> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("species", List.of()).forGetter(TreeKind::species),
            RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("logs").forGetter(TreeKind::logs),
            Codec.floatRange(0f, 4f).fieldOf("vigour").forGetter(TreeKind::vigour)
    ).apply(i, TreeKind::new));
}
