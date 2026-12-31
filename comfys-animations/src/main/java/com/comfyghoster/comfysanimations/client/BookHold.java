package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;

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

// SOSTENER EL ATLAS (Comfy's Atlas) CON LAS DOS MANOS, en tercera persona. El Atlas pide a Minecraft su postura "leer el libro"
// (AtlasArmPose), pero las capas de esta librería (pasos, postura heroica, cojera...) colocan los brazos después y la pisaban: el libro
// quedaba en una mano y los brazos colgando. Esta capa va por ENCIMA de todas las de tercera persona (prioridad 4600: también de los
// saltos y carreras de Movements, de los muelles y del contacto con paredes), para que las manos estén FIJAS y se pueda leer el mapa, y pone los dos brazos al frente, un poco
// hacia dentro, agarrando las tapas; si miras abajo, el libro baja contigo. Cede al golpear o usar algo. En primera persona no hace nada
// (allí lo resuelve Comfy's First Person con su propia postura)
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class BookHold {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "book_hold");
    private static final int LAYER_PRIORITY = 4600;

    // La postura (como AtlasArmPose del Atlas, pero con los codos doblados: las manos, más cerca del pecho)
    static final float ARM_FORWARD = -0.65f;
    static final float ARM_INWARD = 0.42f;
    static final float LOOK_FOLLOW = 0.35f;
    // (codos doblados)
    static final float ELBOW = -0.8f;

    private BookHold() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Hold::new);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 64.0 * 64.0) {
                // (lejos, quieto como estaba: sin repetir el último tramo)
                if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Hold hold) {
                    hold.wO = hold.w;
                }
                continue;
            }
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Hold hold) {
                hold.update();
            }
        }
    }

    private static final class Hold implements IAnimation {
        private final AbstractClientPlayer player;
        private float w;
        // Ticks que le quedan a un golpe: mientras, los brazos son de la animación del golpe
        private int strike;
        private float wO;
        // (del fotograma)
        private float k;
        private float look;

        Hold(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            wO = w;
            strike = player.swinging ? 8 : Math.max(0, strike - 1);
            // (de pie o agachado: gateando, nadando, planeando o trepando las manos hacen falta)
            boolean upright = player.getPose() == net.minecraft.world.entity.Pose.STANDING
                    || player.getPose() == net.minecraft.world.entity.Pose.CROUCHING;
            boolean holding = StepAnimator.holdsAtlasTwoHanded(player) && !player.isUsingItem() && strike == 0 && upright
                    && !player.onClimbable() && player.isAlive();
            float target = holding ? 1.0f : 0.0f;
            w += (target - w) * 0.3f;
            if (Math.abs(w - target) < 0.01f) {
                w = target;
            }
        }

        @Override
        public boolean isActive() {
            return w > 0.0f || wO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            k = Mth.lerp(tickDelta, wO, w);
            Minecraft mc = Minecraft.getInstance();
            if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                k = 0.0f;
            }
            float pitch = player.getViewXRot(tickDelta) * Mth.DEG_TO_RAD;
            look = Mth.clamp(pitch, -0.6f, 0.9f) * LOOK_FOLLOW;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (k <= 0.0f) {
                return value0;
            }
            boolean right = "rightArm".equals(modelName);
            if (!right && !"leftArm".equals(modelName)) {
                return value0;
            }
            if (type == TransformType.ROTATION) {
                float s = right ? -1.0f : 1.0f;
                return new Vec3f(Mth.lerp(k, value0.getX(), ARM_FORWARD + look), Mth.lerp(k, value0.getY(), s * ARM_INWARD),
                        Mth.lerp(k, value0.getZ(), 0.0f));
            }
            if (type == TransformType.BEND) {
                return new Vec3f(value0.getX(), Mth.lerp(k, value0.getY(), ELBOW), value0.getZ());
            }
            return value0;
        }
    }
}
