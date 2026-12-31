package com.comfyghoster.comfyscombat.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfyscombat.ComfysCombat;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// La pose de quien reanima a un derribado: arrodillado a su lado (una pierna adelante con el pie en el suelo y la rodilla
// de la otra apoyada detrás), inclinado hacia él y con las dos manos sobre el caído, apretando a ritmo (como un masaje
// cardíaco). La cabeza sigue mirando adonde mira el jugador (al caído).
// Animación "procedural" (calculada con fórmulas en cada fotograma), con entrada y salida suaves.
// Ángulos "visibles" (los que se ven en el mundo): la pieza lleva ese ángulo MÁS la inclinación del cuerpo (va pegada a él).
// Brazos y piernas: negativo = hacia delante
public final class RevivePose {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "revive");
    // Por encima del escudo (1050) y por debajo de los golpes (1100): reanimando no se golpea
    private static final int LAYER_PRIORITY = 1060;

    // Cuentas (bloques, con el tamaño del modelo: la pierna mide 0,70): la cadera baja a 0,45 del suelo, así que cada pierna,
    // abierta 48° de la vertical (una adelante y otra atrás), llega justo al suelo
    private static final float BODY_PITCH = -30.0f;
    private static final float BODY_DROP = 0.25f;
    private static final float FRONT_LEG = -48.0f;
    private static final float BACK_LEG = 48.0f;
    // Las manos hacia delante y abajo, hacia el caído, algo juntas
    private static final float ARMS = -45.0f;
    private static final float ARMS_INWARD = 8.0f;
    // El apretón rítmico: grados y ticks por apretón; el cuerpo baja un poco con cada uno (bloques)
    private static final float PUSH = 7.0f;
    private static final float PUSH_TICKS = 10.0f;
    private static final float PUSH_DROP = 0.02f;
    private static final float BLEND_TICKS = 3.0f;

    private RevivePose() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    private static Layer layerOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer ? layer : null;
    }

    // Cada tick (lo llama DownedClient): todos los jugadores que se ven
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Layer layer = layerOf(player);
            if (layer != null) {
                layer.update(DownedClient.isReviving(player));
            }
        }
    }

    // ¿Tiene puesta la pose (contando la entrada y la salida)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    private static final class Layer implements IAnimation {
        private float weight;
        private float weightO;
        private int age;
        private float w;
        private float push;

        Layer(AbstractClientPlayer player) {
        }

        void update(boolean reviving) {
            age++;
            weightO = weight;
            weight = reviving ? Math.min(1.0f, weight + 1.0f / BLEND_TICKS) : Math.max(0.0f, weight - 1.0f / BLEND_TICKS);
        }

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private void compute(float delta) {
            float blend = Mth.lerp(delta, weightO, weight);
            w = blend * blend * (3.0f - 2.0f * blend);
            // 0 = brazos arriba, 1 = apretando (más rápido al bajar que al subir)
            float phase = ((age + delta) % PUSH_TICKS) / PUSH_TICKS;
            push = phase < 0.35f ? phase / 0.35f : 1.0f - (phase - 0.35f) / 0.65f;
            push = push * push * (3.0f - 2.0f * push);
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta,
                @NotNull Vec3f value0) {
            if (type == TransformType.BEND || type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.0f) {
                return value0;
            }
            boolean rotation = type == TransformType.ROTATION;
            float arms = ARMS + PUSH * push;
            return switch (modelName) {
                case "body" -> rotation ? mix(value0, rad(BODY_PITCH), 0.0f, 0.0f)
                        : mix(value0, 0.0f, -BODY_DROP - PUSH_DROP * push, 0.0f);
                case "rightLeg" -> rotation ? mix(value0, rad(FRONT_LEG + BODY_PITCH), 0.0f, rad(3.0f)) : value0;
                case "leftLeg" -> rotation ? mix(value0, rad(BACK_LEG + BODY_PITCH), 0.0f, rad(-3.0f)) : value0;
                case "rightArm" -> rotation ? mix(value0, rad(arms + BODY_PITCH), 0.0f, rad(-ARMS_INWARD)) : value0;
                case "leftArm" -> rotation ? mix(value0, rad(arms + BODY_PITCH), 0.0f, rad(ARMS_INWARD)) : value0;
                // La cabeza: lo que mira el jugador, quitando la inclinación del cuerpo
                case "head" -> rotation ? new Vec3f(value0.getX() + rad(BODY_PITCH) * w, value0.getY(), value0.getZ()) : value0;
                default -> value0;
            };
        }

        private Vec3f mix(Vec3f value0, float x, float y, float z) {
            return new Vec3f(Mth.lerp(w, value0.getX(), x), Mth.lerp(w, value0.getY(), y), Mth.lerp(w, value0.getZ(), z));
        }

        private static float rad(float degrees) {
            return degrees * Mth.DEG_TO_RAD;
        }
    }
}
