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
    // Hacia dónde mira leyendo (hacia abajo, radianes)
    static final float READ_PITCH = 0.42f;
    // Acercándoselo a la cara
    static final float FACE_FORWARD = -0.95f;
    static final float FACE_ELBOW = -1.15f;
    // Con el libro contra el pecho
    static final float HUG_FORWARD = -0.1f;
    static final float HUG_INWARD = 0.5f;
    static final float HUG_ELBOW = -1.45f;

    private BookHold() {
    }

    private static boolean looked;
    private static java.lang.reflect.Method atlasOpening;

    // Por dónde va la animación de sacar el libro, según el Atlas (por reflexión: no es obligatorio): { abierto, la otra mano en la tapa, fuera del bolsillo }
    private static float[] opening(AbstractClientPlayer player, float tickDelta) {
        if (!looked) {
            looked = true;
            if (net.neoforged.fml.ModList.get().isLoaded("comfysatlas")) {
                try {
                    atlasOpening = Class.forName("com.comfyghoster.comfysatlas.client.BookHold").getMethod("opening", AbstractClientPlayer.class, float.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    atlasOpening = null;
                }
            }
        }
        if (atlasOpening == null) {
            return null;
        }
        try {
            return (float[]) atlasOpening.invoke(null, player, tickDelta);
        } catch (ReflectiveOperationException e) {
            return null;
        }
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
        // La izquierda va a su aire: llega después, a la tapa
        private float kLeft;
        private float look;
        private float hug;
        private float near;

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
            // (al sacar y guardar el libro, cada mano va cuando le toca)
            float[] opening = opening(player, tickDelta);
            // (desde los ojos, solo con el libro contra el pecho: ahí Comfy's First Person enseña estos brazos)
            if (player == mc.player && mc.options.getCameraType().isFirstPerson() && (opening == null || opening.length < 4 || opening[3] <= 0.0f)) {
                k = 0.0f;
            }
            // (pegando con él, los brazos son del golpe)
            if (opening != null && opening.length > 5) {
                k *= 1.0f - opening[5];
            }
            kLeft = k * (opening == null ? 1.0f : opening[1]);
            k *= opening == null ? 1.0f : opening[2];
            // (agachado, el libro contra el pecho: brazos recogidos, antebrazos cruzados sobre él)
            hug = opening == null || opening.length < 4 ? 0.0f : opening[3];
            if (hug > 0.0f && player == mc.player && mc.options.getCameraType().isFirstPerson()) {
                // (desde los ojos se ve solo ya en el pecho: sin pasar por la postura de leer, que lo cruzaba por delante de la cara al levantarse)
                hug = 1.0f;
            }
            // (leyendo en grande, a la cara)
            near = opening == null || opening.length < 5 ? 0.0f : opening[4];
            float pitch = player.getViewXRot(tickDelta) * Mth.DEG_TO_RAD;
            look = Mth.clamp(pitch, -0.6f, 0.9f) * LOOK_FOLLOW;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if ("head".equals(modelName)) {
                // Leyendo en grande, la cabeza mira al libro hasta que lo cierre (con el vaivén de los ojos siguiendo las líneas). La cámara no se toca
                float read = near * k;
                if (read <= 0.0f || type != TransformType.ROTATION) {
                    return value0;
                }
                float time = player.tickCount + tickDelta;
                return new Vec3f(Mth.lerp(read, value0.getX(), READ_PITCH + 0.04f * Mth.sin(time * 0.05f)), Mth.lerp(read, value0.getY(), 0.14f * Mth.sin(time * 0.09f)),
                        Mth.lerp(read, value0.getZ(), 0.0f));
            }
            boolean right = "rightArm".equals(modelName);
            if (!right && !"leftArm".equals(modelName)) {
                return value0;
            }
            float k = right ? this.k : kLeft;
            if (k <= 0.0f) {
                return value0;
            }
            if (type == TransformType.ROTATION) {
                float s = right ? -1.0f : 1.0f;
                return new Vec3f(Mth.lerp(k, value0.getX(), Mth.lerp(near, Mth.lerp(hug, ARM_FORWARD + look, HUG_FORWARD), FACE_FORWARD + look)), Mth.lerp(k, value0.getY(), s * Mth.lerp(hug, ARM_INWARD, HUG_INWARD)),
                        Mth.lerp(k, value0.getZ(), 0.0f));
            }
            if (type == TransformType.BEND) {
                return new Vec3f(value0.getX(), Mth.lerp(k, value0.getY(), Mth.lerp(near, Mth.lerp(hug, ELBOW, HUG_ELBOW), FACE_ELBOW)), value0.getZ());
            }
            return value0;
        }
    }
}
