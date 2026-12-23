package dev.oculifelis.hyphae.compat.jade;

import dev.oculifelis.hyphae.Breeding;
import dev.oculifelis.hyphae.Rot;
import dev.oculifelis.hyphae.compat.WebReadout;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

final class WebTooltip implements IBlockComponentProvider {
    @Override public Identifier getUid() { return HyphaeJade.ID; }

    /** The stage name from hyphae.stage.N when the pack names it, else the stage block's own name. */
    static Component stageLine(WebReadout.Info info) {
        if (info.stage() < 0) return Component.translatable("hyphae.jade.no_stage");
        String key = "hyphae.stage." + (info.stage() + 1);
        Component name = Language.getInstance().has(key) ? Component.translatable(key) : Component.translatable(info.stageBlock());
        return Component.translatable("hyphae.jade.stage", name, info.stage() + 1, info.stages());
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!HyphaeJade.treePart(accessor.getBlockState())) return;
        WebReadout.read(accessor.getServerData()).ifPresent(info -> {
            tooltip.add(Component.translatable("hyphae.jade.web", info.size(), info.links()));
            tooltip.add(stageLine(info));
            if (info.mother()) tooltip.add(Component.translatable("hyphae.jade.mother"));
            tooltip.add(Component.translatable("hyphae.jade.vigour", info.vigour(), info.max()));
            info.mating().ifPresent(m -> tooltip.add(Component.translatable("hyphae.jade.mating", Breeding.typeName(m))));
            info.strain().ifPresent(f -> tooltip.add(Component.translatable("hyphae.jade.strain", Rot.fungusName(f, info.strainName()))));
        });
        WebReadout.readRot(accessor.getServerData()).ifPresent(rot -> {
            Identifier f = rot.family();
            tooltip.add(Component.translatable("hyphae.jade.rot",
                    Component.translatableWithFallback("hyphae.rot_family." + f.getNamespace() + "." + f.getPath(), f.getPath()),
                    rot.stage() + 1, rot.stages()));
            if (rot.fusing()) tooltip.add(Component.translatable("hyphae.jade.fusing"));
        });
    }
}
