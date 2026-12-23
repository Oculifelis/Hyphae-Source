package dev.oculifelis.hyphae.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** A pale wisp that rises slowly, fades in and out, glows faintly and cycles through its four frames. */
public class WispParticle extends SingleQuadParticle {
    private final SpriteSet sprites;

    WispParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, RandomSource random) {
        super(level, x, y, z, sprites.first());
        this.sprites = sprites;
        this.lifetime = 40 + random.nextInt(40);
        this.xd = (random.nextDouble() - 0.5) * 0.01;
        this.yd = 0.004 + random.nextDouble() * 0.006;
        this.zd = (random.nextDouble() - 0.5) * 0.01;
        this.hasPhysics = false;
        this.gravity = 0f;
        this.friction = 0.99f;
        this.quadSize = 0.06f + random.nextFloat() * 0.04f;
        this.alpha = 0f;
        setSpriteFromAge(sprites);
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        if (!isAlive()) return;
        setSpriteFromAge(sprites);
        float t = (float) age / lifetime;
        alpha = 0.8f * (t < 0.2f ? t / 0.2f : (1f - t) / 0.8f);
    }

    @Override
    protected int getLightCoords(float partialTick) {
        return 0xF000F0;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType options, ClientLevel level, double x, double y, double z,
                                       double xAux, double yAux, double zAux, RandomSource random) {
            return new WispParticle(level, x, y, z, sprites, random);
        }
    }
}
