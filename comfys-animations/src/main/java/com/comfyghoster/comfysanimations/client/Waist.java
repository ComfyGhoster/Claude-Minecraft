package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// LA CINTURA. El tronco se dobla siempre un poco en dos partes (el doblez de bendy-lib), para que se distingan el pecho y la cintura en vez de
// un bloque recto. Se SUMA a la postura que haya, solo en el cuerpo que se ve desde fuera: en primera persona nada (taparía la vista).
// Tumbado, nadando, gateando o volando con élitros se quita, y al jadear encorvado también (ya se dobla solo: Breathing)
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class Waist {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "waist");
    // (encima de la primera persona, 5000, y debajo de la respiración, 5100)
    private static final int LAYER_PRIORITY = 5050;

    // El doblez y lo que se inclina el tronco entero (radianes, con intensidad 1)
    // (el pecho hacia delante y arriba, y el tronco echado un poco atrás para que los hombros sigan sobre la cadera)
    private static final float BEND = -0.16f;
    private static final float TILT = 0.05f;

    private Waist() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer) {
                layer.update();
            }
        }
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        private float weight;
        private float weightO;
        private float w;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            weightO = weight;
            boolean upright = player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isSwimming()
                    && !player.isVisuallyCrawling() && !player.isFallFlying() && !player.isAutoSpinAttack();
            float target = upright ? 1.0f - Breathing.slumpOf(player) : 0.0f;
            weight += (target - weight) * 0.25f;
            if (weight < 0.002f && target == 0.0f) {
                weight = 0.0f;
            }
        }

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            Minecraft mc = Minecraft.getInstance();
            boolean firstPerson = player == mc.player && mc.getCameraEntity() == player && mc.options.getCameraType().isFirstPerson();
            w = firstPerson ? 0.0f : Mth.lerp(tickDelta, weightO, weight) * Config.WAIST.get().floatValue();
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (w == 0.0f) {
                return value0;
            }
            if (type == TransformType.BEND && modelName.equals("torso")) {
                return new Vec3f(value0.getX(), value0.getY() + BEND * w, value0.getZ());
            }
            if (type == TransformType.ROTATION && modelName.equals("torso")) {
                return new Vec3f(value0.getX() + TILT * w, value0.getY(), value0.getZ());
            }
            return value0;
        }
    }
}
