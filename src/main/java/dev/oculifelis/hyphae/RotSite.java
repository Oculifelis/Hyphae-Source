package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One rotting thing on the web: a log or a mob's remains at pos, rotting through family. stage is the index in the
 * family's stages, progress the ticks spent in it, fusion the ticks two compatible strains have spent fusing there, and
 * children how many children fruited there this stage. fruits are the fruiting bodies standing on it.
 */
public record RotSite(long pos, Identifier family, int stage, int progress, int fusion, int children, List<Fruit> fruits) {
    /** A fruiting body at pos: its fungus, the mating type its gills show, and whether a fusion made it. */
    public record Fruit(long pos, Identifier fungus, Optional<Identifier> mating, boolean child) {
        public static final Codec<Fruit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("pos").forGetter(Fruit::pos),
                Identifier.CODEC.fieldOf("fungus").forGetter(Fruit::fungus),
                Identifier.CODEC.optionalFieldOf("mating").forGetter(Fruit::mating),
                Codec.BOOL.optionalFieldOf("child", false).forGetter(Fruit::child)
        ).apply(i, Fruit::new));
    }

    public static final Codec<RotSite> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("pos").forGetter(RotSite::pos),
            Identifier.CODEC.fieldOf("family").forGetter(RotSite::family),
            Codec.INT.optionalFieldOf("stage", 0).forGetter(RotSite::stage),
            Codec.INT.optionalFieldOf("progress", 0).forGetter(RotSite::progress),
            Codec.INT.optionalFieldOf("fusion", 0).forGetter(RotSite::fusion),
            Codec.INT.optionalFieldOf("children", 0).forGetter(RotSite::children),
            Fruit.CODEC.listOf().optionalFieldOf("fruits", List.of()).forGetter(RotSite::fruits)
    ).apply(i, RotSite::new));

    public RotSite {
        fruits = List.copyOf(fruits);
    }

    public RotSite(long pos, Identifier family) {
        this(pos, family, 0, 0, 0, 0, List.of());
    }

    public RotSite withProgress(int p, int f) {
        return new RotSite(pos, family, stage, p, f, children, fruits);
    }

    /** The next stage, with progress, fusion and children reset. Its wild fruits are cleared; children of a fusion stay. */
    public RotSite nextStage() {
        return new RotSite(pos, family, stage + 1, 0, 0, 0, fruits.stream().filter(f -> f.child() && f.pos() != Long.MIN_VALUE).toList());
    }

    public RotSite withFruits(List<Fruit> f) {
        return new RotSite(pos, family, stage, progress, fusion, children, f);
    }

    public RotSite withChild(Fruit child) {
        List<Fruit> f = new ArrayList<>(fruits);
        f.add(child);
        return new RotSite(pos, family, stage, progress, 0, children + 1, f);
    }

    public Optional<Fruit> fruitAt(long at) {
        return fruits.stream().filter(f -> f.pos() == at).findFirst();
    }
}
