package dev.oculifelis.hyphae;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * On/off switches by group, read once at startup (config/hyphae-startup.toml). A group that is off registers nothing:
 * no blocks, no data registries, no event listeners. Everything below the group level is set by datapacks. Groups that
 * add blocks (rot) change the block registry, so a server and the players joining it need the same rot switches.
 */
public final class Config {
    private static final ModConfigSpec.BooleanValue MATING;
    private static final ModConfigSpec.BooleanValue FUSION;
    private static final ModConfigSpec.BooleanValue ROT_WOOD;
    private static final ModConfigSpec.BooleanValue ROT_CORPSES;
    private static final ModConfigSpec.BooleanValue RARE_GLOW;
    private static final ModConfigSpec.BooleanValue JADE;
    static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Breeding: mating types carried by web trees, and fusion of two strains on rotting things.").push("breeding");
        MATING = b.comment("Mating types (gill colours) on web trees. Off also turns fusion off.").define("mating_types", true);
        FUSION = b.comment("Two different mating types meeting on a rotting thing fuse and fruit a child strain.").define("fusion", true);
        b.pop();
        b.comment("Rot: decay succession families. The families, stages and species themselves are datapack entries.",
                "These switches add or remove blocks, so a server and the players joining it need the same values.").push("rot");
        ROT_WOOD = b.comment("Fallen logs near a web rot through their wood type's family.").define("wood", true);
        ROT_CORPSES = b.comment("Mobs that die near a web leave remains that rot through their kind's family.").define("corpses", true);
        RARE_GLOW = b.comment("Rare children of a fusion glow at night. A fungus's own \"glow\" field in its datapack entry wins over this.").define("rare_glow", true);
        b.pop();
        b.comment("Compat modules. Each only loads when its mod is present.").push("compat");
        JADE = b.comment("Jade readout for web trees and fruiting bodies.").define("jade", true);
        b.pop();
        SPEC = b.build();
    }

    private static boolean loaded;

    private Config() {}

    static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.STARTUP, SPEC);
        loaded = true;
    }

    private static boolean on(ModConfigSpec.BooleanValue v) {
        // tests and tools that load classes without a mod container see the defaults
        return !loaded || !SPEC.isLoaded() || v.get();
    }

    public static boolean mating() {
        return on(MATING);
    }

    public static boolean fusion() {
        return mating() && on(FUSION);
    }

    public static boolean rotWood() {
        return on(ROT_WOOD);
    }

    public static boolean rotCorpses() {
        return on(ROT_CORPSES);
    }

    /** Any rot family group is on: fruiting bodies, the family data and the rot pass exist. */
    public static boolean rot() {
        return rotWood() || rotCorpses();
    }

    public static boolean rareGlow() {
        return on(RARE_GLOW);
    }

    public static boolean jade() {
        return on(JADE);
    }
}
