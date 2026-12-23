package dev.oculifelis.hyphae;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;

import java.util.Optional;

/**
 * One fungus species, from data/<ns>/hyphae/fungus/<name>.json. cap is the dye colour of its fruiting body and shape
 * how it grows on what it rots. glow, when set, says whether its fruiting bodies glow at night (true always, false
 * never); left out, only rare children of a fusion glow. Its name comes from the lang key hyphae.fungus.<ns>.<name>,
 * else from name.
 */
public record Fungus(DyeColor cap, Shape shape, Optional<Boolean> glow, Optional<String> name) {
    /** How a fruiting body grows. Wall shapes grow out of the sides of what they rot before its top. */
    public enum Shape implements StringRepresentable {
        SMOOTH_CRUST(false), BEADED_CRUST(false), CUP(false),
        RINGED_SHELF(true), HOOF_CONK(true), ROSETTE(true), LACQUER_FAN(true), OYSTER_FAN(true), TOOTH(true),
        DOMED_CAP(false), SPOTTED_CAP(false), PARASOL(false), INK_CAP(false), TUFT(false), PUFFBALL(false),
        MOREL(false), FUNNEL(false), CLUB(false), VEILED_LADY(false);

        public static final Codec<Shape> CODEC = StringRepresentable.fromEnum(Shape::values);

        private final boolean wall;

        Shape(boolean wall) {
            this.wall = wall;
        }

        public boolean wall() {
            return wall;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final Codec<Fungus> CODEC = RecordCodecBuilder.create(i -> i.group(
            DyeColor.CODEC.fieldOf("cap").forGetter(Fungus::cap),
            Shape.CODEC.optionalFieldOf("shape", Shape.DOMED_CAP).forGetter(Fungus::shape),
            Codec.BOOL.optionalFieldOf("glow").forGetter(Fungus::glow),
            Codec.STRING.optionalFieldOf("name").forGetter(Fungus::name)
    ).apply(i, Fungus::new));
}
