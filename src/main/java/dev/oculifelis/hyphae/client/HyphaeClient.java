package dev.oculifelis.hyphae.client;

import dev.oculifelis.hyphae.FruitBlock;
import dev.oculifelis.hyphae.Hyphae;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GrassColor;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

import java.util.List;
import java.util.Set;

@EventBusSubscriber(modid = Hyphae.MODID, value = Dist.CLIENT)
public final class HyphaeClient {
    private HyphaeClient() {}

    /** The grass fringe over webbed soil (tint index 0) takes the biome's grass colour, like a grass block's top. */
    private static final class GrassTint implements BlockTintSource {
        @Override
        public int color(BlockState state) {
            return GrassColor.getDefaultColor();
        }

        @Override
        public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
            return BiomeColors.getAverageGrassColor(level, pos);
        }
    }

    /** A fruiting body's cap (tint index 0) or gills (tint index 1) take the dye colour in its state. */
    private record DyeTint(EnumProperty<DyeColor> property) implements BlockTintSource {
        @Override
        public int color(BlockState state) {
            return state.hasProperty(property) ? state.getValue(property).getTextureDiffuseColor() : -1;
        }

        @Override
        public Set<Property<?>> relevantProperties() {
            return Set.of(property);
        }
    }

    @SubscribeEvent
    public static void tints(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(List.of(new GrassTint()), Hyphae.WEBBED_SOIL.get(), Hyphae.WEBBED_SOIL_DENSE.get());
        if (Hyphae.FRUIT != null) event.register(List.of(new DyeTint(FruitBlock.CAP), new DyeTint(FruitBlock.GILLS)), Hyphae.FRUIT.get());
    }

    @SubscribeEvent
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(Hyphae.WISP.get(), WispParticle.Provider::new);
    }
}
