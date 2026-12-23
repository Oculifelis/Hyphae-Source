package dev.oculifelis.hyphae.mixin;

import dev.complicatedtrees.Genome;
import dev.complicatedtrees.TreeWorld;
import dev.oculifelis.hyphae.WebGraph;
import dev.oculifelis.hyphae.WebHooks;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

/**
 * Complicated Trees fires no event when a tree grows, so a new tree joins a nearby web here.
 * Sharing rides on its existing 200-tick cleanup. Both hooks are optional: a Complicated Trees build they no longer
 * fit leaves Hyphae running without them, with a warning in the log.
 */
@Mixin(value = TreeWorld.class, remap = false)
public abstract class TreeWorldMixin implements WebHooks {
    @Inject(method = "grown", at = @At("TAIL"), require = 0)
    private void hyphae$grown(BlockPos pos, Genome genome, Set<Long> leaves, Set<Long> logs, CallbackInfo ci) {
        WebGraph.grown(((TreeWorld) (Object) this).level, pos);
    }

    @Inject(method = "cleanup", at = @At("TAIL"), require = 0)
    private void hyphae$share(CallbackInfo ci) {
        WebGraph.share(((TreeWorld) (Object) this).level);
    }
}
