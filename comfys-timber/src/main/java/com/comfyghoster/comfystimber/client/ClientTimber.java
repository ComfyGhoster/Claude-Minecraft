package com.comfyghoster.comfystimber.client;

import com.comfyghoster.comfystimber.ComfysTimber;
import com.comfyghoster.comfystimber.FallingTreeEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

// Lo del cliente: registrar los dibujos (árbol cayendo, tocón) y el golpe del árbol contra el suelo (polvo, hojas, temblor de cámara)
public final class ClientTimber {
    private static long shakeUntil;
    private static float shakePower;

    private ClientTimber() {
    }

    @EventBusSubscriber(modid = ComfysTimber.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Registration {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ComfysTimber.FALLING_TREE.get(), FallingTreeRenderer::new);
            event.registerBlockEntityRenderer(ComfysTimber.STUMP_ENTITY.get(), StumpRenderer::new);
            NeoForge.EVENT_BUS.addListener(ClientTimber::onCamera);
        }
    }

    // El árbol se estrella: polvo y astillas a lo largo del tronco, hojas por donde caen las ramas, y la cámara tiembla si estás cerca
    public static void onTreeLanded(FallingTreeEntity tree) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        RandomSource random = mc.level.random;
        float angle = tree.angle();
        int i = 0;
        for (FallingTreeEntity.Part part : tree.parts()) {
            if (i++ % 3 != 0) {
                continue;
            }
            Vec3 c = tree.rotated(part, angle);
            int count = part.log() ? 4 : 2;
            for (int k = 0; k < count; k++) {
                mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, part.state()), c.x + random.nextGaussian() * 0.4,
                        c.y + random.nextFloat() * 0.5, c.z + random.nextGaussian() * 0.4, 0.0, 0.15, 0.0);
            }
            if (part.log()) {
                mc.level.addParticle(ParticleTypes.CLOUD, c.x, c.y - 0.3, c.z, random.nextGaussian() * 0.05, 0.03, random.nextGaussian() * 0.05);
            }
        }
        if (mc.player != null) {
            double dist = mc.player.position().distanceTo(tree.position());
            if (dist < 28.0) {
                shakeUntil = System.currentTimeMillis() + 450L;
                shakePower = (float) Mth.clamp(1.0 - dist / 28.0, 0.15, 1.0) * Math.min(1.0f, tree.parts().size() / 40.0f + 0.4f);
            }
        }
        DevTimberTest.onLanded();
    }

    private static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        long left = shakeUntil - System.currentTimeMillis();
        if (left <= 0L) {
            return;
        }
        float k = left / 450.0f * shakePower;
        double t = System.currentTimeMillis() / 18.0;
        event.setPitch(event.getPitch() + (float) Math.sin(t * 1.7) * 2.2f * k);
        event.setRoll(event.getRoll() + (float) Math.sin(t * 2.3) * 1.6f * k);
    }
}
