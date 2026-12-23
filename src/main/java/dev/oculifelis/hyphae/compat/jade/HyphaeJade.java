package dev.oculifelis.hyphae.compat.jade;

import dev.oculifelis.hyphae.Config;
import dev.oculifelis.hyphae.Hyphae;
import dev.oculifelis.hyphae.compat.WebReadout;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Optional Jade readout on the logs and leaves of a tree that is part of a web, and on what the web rots. */
@WailaPlugin
public final class HyphaeJade implements IWailaPlugin {
    static final Identifier ID = Hyphae.id("web_readout");

    static boolean treePart(BlockState state) {
        return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(Hyphae.SHOWS_ROT) || rotPart(state);
    }

    static boolean rotPart(BlockState state) {
        return (Hyphae.FRUIT != null && state.is(Hyphae.FRUIT.get())) || (Hyphae.REMAINS != null && state.is(Hyphae.REMAINS.get()));
    }

    @Override
    public void register(IWailaCommonRegistration registration) {
        if (!Config.jade()) return;
        registration.registerBlockDataProvider(new WebData(), Block.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        if (!Config.jade()) return;
        registration.registerBlockComponent(new WebTooltip(), Block.class);
    }

    private static final class WebData implements IServerDataProvider<BlockAccessor> {
        @Override public Identifier getUid() { return ID; }

        @Override
        public boolean shouldRequestData(BlockAccessor accessor) {
            return treePart(accessor.getBlockState());
        }

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getLevel() instanceof ServerLevel level && treePart(accessor.getBlockState())) {
                WebReadout.write(level, accessor.getPosition(), data);
            }
        }
    }
}
