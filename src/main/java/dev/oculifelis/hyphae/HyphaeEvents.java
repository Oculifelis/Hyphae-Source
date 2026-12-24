package dev.oculifelis.hyphae;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = Hyphae.MODID)
public final class HyphaeEvents {
    /** Ticks between validity checks of loaded trees. */
    private static final int CHECK_EVERY = 20;

    private HyphaeEvents() {}

    /** Cutting a joined tree at its root takes it out of the web, and digging up a rotting thing ends its rot. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BreakBlockEvent event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel level) {
            WebGraph.unlink(level, event.getPos().asLong(), WebGraph.settings(level));
            if (Config.rot()) Rot.broken(level, event.getPos());
        }
    }

    /** Queued thread work, a few links a tick, and a light check that every loaded tree is still standing. */
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        // while time is frozen this event still fires with the game time standing still
        if (!(event.getLevel() instanceof ServerLevel level) || !level.tickRateManager().runsNormally()) return;
        Threads.tick(level);
        if (level.getGameTime() % CHECK_EVERY == 0) WebGraph.check(level);
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) WebGraph.loaded(level, chunk);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk) WebGraph.unloaded(level, chunk);
    }

    /** Complicated Trees changed in a way Hyphae's hooks no longer fit: the mod keeps running, without growth joins or sharing. */
    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        if (!WebGraph.hooked()) {
            LogUtils.getLogger().warn("Hyphae could not hook into this Complicated Trees build. Trees will not join webs as they grow and vigour will not be shared.");
        }
    }

    /** Bone meal used on the trunk of a linked tree feeds it. */
    @SubscribeEvent
    public static void onBonemeal(BonemealEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.getState().is(BlockTags.LOGS)) return;
        Settings s = WebGraph.settings(level);
        if (s.vigour().boneMeal() <= 0) return;
        SporeItem.rootOf(level, event.getPos()).ifPresent(root -> {
            if (!WebGraph.feed(level, root.asLong(), s.vigour().boneMeal(), s)) return;
            event.getStack().shrink(1);
            event.setSuccessful(true);
        });
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WebGraph.stopped();
    }
}
