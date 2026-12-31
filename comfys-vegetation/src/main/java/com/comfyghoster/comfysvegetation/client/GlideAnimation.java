package com.comfyghoster.comfysvegetation.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Glide;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// LA POSTURA AL PLANEAR (Player Animator, para todos los jugadores que se ven):
//  - con la HOJA: los dos brazos estirados hacia arriba sujetando su tallo (codos casi rectos), el cuerpo algo inclinado hacia delante
//    y las piernas colgando, balanceándose despacio como un péndulo (alternas, con las rodillas un poco dobladas)
//  - con los PÉTALOS: los brazos arriba y abiertos en V (un pétalo en cada mano), el cuerpo meciéndose de lado y las piernas juntas
//    que se balancean al ritmo
// Va por encima de las acciones de Comfy's Movements (900): mientras se planea, manda esta postura
public final class GlideAnimation implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysVegetation.MODID, "glide");
    private static final int LAYER_PRIORITY = 950;
    private static final float ARM_BEND_SIGN = -1.0f;

    private final AbstractClientPlayer player;
    private float weight;
    private int mode;
    private float time;

    private GlideAnimation(AbstractClientPlayer player) {
        this.player = player;
    }

    static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, GlideAnimation::new);
    }

    @Override
    public boolean isActive() {
        return GlideClient.open(player, 1.0f) > 0.001f;
    }

    @Override
    public void setupAnim(float tickDelta) {
        weight = Mth.clamp(GlideClient.open(player, tickDelta), 0.0f, 1.0f);
        int now = GlideClient.mode(player);
        if (now != Glide.NONE) {
            mode = now;
        }
        time = player.tickCount + tickDelta;
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (weight <= 0.001f || (type != TransformType.ROTATION && type != TransformType.BEND)) {
            return value0;
        }
        boolean petals = mode == Glide.PETALS;
        float swing = Mth.sin(time * 0.11f);
        if (type == TransformType.BEND) {
            return switch (modelName) {
                case "rightArm", "leftArm" -> bend(value0, (petals ? 0.1f : 0.18f) * ARM_BEND_SIGN);
                case "rightLeg" -> bend(value0, petals ? 0.25f : 0.35f + 0.15f * Math.max(0.0f, swing));
                case "leftLeg" -> bend(value0, petals ? 0.25f : 0.35f + 0.15f * Math.max(0.0f, -swing));
                default -> value0;
            };
        }
        return switch (modelName) {
            // Brazos arriba: con la hoja juntos sobre la cabeza (sujetando el tallo); con los pétalos abiertos en V
            // (con el brazo levantado, el giro de lado va al revés que con el brazo abajo: negativo = hacia fuera en el derecho)
            case "rightArm" -> mix(value0, -2.95f + 0.04f * swing, 0.0f, petals ? -0.5f - 0.08f * swing : 0.12f);
            case "leftArm" -> mix(value0, -2.95f - 0.04f * swing, 0.0f, petals ? 0.5f + 0.08f * swing : -0.12f);
            // Piernas colgando: péndulo lento (alternas con la hoja; juntas con los pétalos)
            case "rightLeg" -> mix(value0, petals ? 0.12f + 0.18f * swing : 0.1f + 0.3f * swing, 0.0f, petals ? -0.06f : 0.04f);
            case "leftLeg" -> mix(value0, petals ? 0.12f + 0.18f * swing : 0.1f - 0.3f * swing, 0.0f, petals ? 0.06f : -0.04f);
            // El cuerpo: inclinado hacia delante con la hoja; meciéndose de lado con los pétalos
            case "body" -> mix(value0, petals ? 0.05f : 0.16f, petals ? 0.25f * Mth.sin(time * 0.07f) : 0.0f,
                    petals ? 0.12f * Mth.sin(time * 0.09f) : 0.05f * swing);
            default -> value0;
        };
    }

    private Vec3f bend(Vec3f value0, float radians) {
        return new Vec3f(Mth.lerp(weight, value0.getX(), 0.0f), Mth.lerp(weight, value0.getY(), radians), 0.0f);
    }

    private Vec3f mix(Vec3f value0, float x, float y, float z) {
        return new Vec3f(Mth.lerp(weight, value0.getX(), x), Mth.lerp(weight, value0.getY(), y), Mth.lerp(weight, value0.getZ(), z));
    }
}
