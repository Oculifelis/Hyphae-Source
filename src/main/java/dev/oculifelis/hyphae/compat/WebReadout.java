package dev.oculifelis.hyphae.compat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.oculifelis.hyphae.Graph;
import dev.oculifelis.hyphae.Rot;
import dev.oculifelis.hyphae.RotSite;
import dev.oculifelis.hyphae.Settings;
import dev.oculifelis.hyphae.SporeItem;
import dev.oculifelis.hyphae.WebGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.util.Optional;

/**
 * What a look at a linked tree shows: the size of its web, its thread stage, whether it is the mother, its links and
 * vigour. stage is the index in the settings' threads (-1 before the first), stages their count, and stageBlock the
 * stage's ground or thread block, whose name stands in when no hyphae.stage.N lang key names that stage.
 */
public final class WebReadout {
    private static final String KEY = "hyphae:web";

    public record Info(int size, int links, boolean mother, int vigour, int max, int stage, int stages, String stageBlock,
                       Optional<Identifier> mating, Optional<Identifier> strain, String strainName) {
        public static final Codec<Info> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("size").forGetter(Info::size),
                Codec.INT.fieldOf("links").forGetter(Info::links),
                Codec.BOOL.fieldOf("mother").forGetter(Info::mother),
                Codec.INT.fieldOf("vigour").forGetter(Info::vigour),
                Codec.INT.fieldOf("max").forGetter(Info::max),
                Codec.INT.fieldOf("stage").forGetter(Info::stage),
                Codec.INT.fieldOf("stages").forGetter(Info::stages),
                Codec.STRING.fieldOf("stage_block").forGetter(Info::stageBlock),
                Identifier.CODEC.optionalFieldOf("mating").forGetter(Info::mating),
                Identifier.CODEC.optionalFieldOf("strain").forGetter(Info::strain),
                Codec.STRING.optionalFieldOf("strain_name", "").forGetter(Info::strainName)).apply(i, Info::new));
    }

    /** What a look at a rotting thing shows: its family, its stage of the family's stages, and whether strains are fusing there. */
    public record RotInfo(Identifier family, int stage, int stages, boolean fusing) {
        public static final Codec<RotInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("family").forGetter(RotInfo::family),
                Codec.INT.fieldOf("stage").forGetter(RotInfo::stage),
                Codec.INT.fieldOf("stages").forGetter(RotInfo::stages),
                Codec.BOOL.fieldOf("fusing").forGetter(RotInfo::fusing)).apply(i, RotInfo::new));
    }

    private static final String ROT_KEY = "hyphae:rot";

    /** The readout for the rotting thing at pos, or the one the fruiting body at pos grows on. */
    public static Optional<RotInfo> findRot(ServerLevel level, BlockPos pos) {
        Graph g = WebGraph.graph(level);
        RotSite site = g.site(pos.asLong());
        if (site == null) {
            for (Direction d : Direction.values()) {
                RotSite s = g.site(pos.relative(d).asLong());
                if (s != null && s.fruitAt(pos.asLong()).isPresent()) { site = s; break; }
            }
        }
        if (site == null) return Optional.empty();
        RotSite found = site;
        int stages = Rot.families(level).flatMap(r -> r.getOptional(found.family())).map(f -> f.stages().size()).orElse(0);
        return Optional.of(new RotInfo(site.family(), site.stage(), stages, site.fusion() > 0));
    }

    private WebReadout() {}

    /** The readout for the tree that pos (its root, a log or a leaf) belongs to, when that tree is in a web. */
    public static Optional<Info> find(ServerLevel level, BlockPos pos) {
        Settings s = WebGraph.settings(level);
        return SporeItem.rootOf(level, pos)
                .flatMap(root -> WebGraph.node(level, root.asLong()))
                .map(n -> {
                    int size = WebGraph.pieceSize(level, n.root());
                    int stage = s.stageFor(size);
                    String block = stage < 0 ? "" : s.threads().get(stage).ground()
                            .orElse(s.threads().get(stage).block()).getDescriptionId();
                    return new Info(size, n.links().size(), n.mother(), Math.round(n.vigour()),
                            Math.round(s.maxVigour()), stage, s.threads().size(), block, n.mating(), n.strain(),
                            n.strain().map(f -> Rot.plainName(level, f)).orElse(""));
                });
    }

    public static void write(ServerLevel level, BlockPos pos, CompoundTag data) {
        find(level, pos).ifPresent(info -> data.store(KEY, Info.CODEC, info));
        findRot(level, pos).ifPresent(info -> data.store(ROT_KEY, RotInfo.CODEC, info));
    }

    public static Optional<RotInfo> readRot(CompoundTag data) {
        return data.read(ROT_KEY, RotInfo.CODEC);
    }

    public static Optional<Info> read(CompoundTag data) {
        return data.read(KEY, Info.CODEC);
    }
}
