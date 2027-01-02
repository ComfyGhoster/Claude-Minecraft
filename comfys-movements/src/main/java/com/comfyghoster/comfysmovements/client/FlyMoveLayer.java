package com.comfyghoster.comfysmovements.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

// LAS ANIMACIONES DEL DASH Y DEL ESQUIVE VOLANDO (ver FlyMoves). No son fotogramas clave sino fórmulas, porque el cuerpo ya va tumbado hacia
// donde vuela (FlightPose de Comfy's Animations, la capa de debajo): aquí se GIRA SOBRE esa postura, sea cual sea. Así el tonel da la vuelta
// alrededor del cuerpo, vuele hacia donde vuele
//  - dash: se encoge un instante y sale disparado, con los brazos echados hacia atrás y las piernas estiradas
//  - esquivar quieto: de lado se quiebra por la cintura y recoge una rodilla; hacia atrás se arquea; hacia delante, una voltereta hecho bola
//  - esquivar desplazándose: un tonel con los brazos cruzados en el pecho
public final class FlyMoveLayer implements IAnimation {
    static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "fly_moves");
    // Encima de los demás movimientos (900) y del nado (945 y, en Comfy's Animations, 946): en el agua también se esquiva así, sobre la postura de nadar o flotar
    private static final int LAYER_PRIORITY = 948;
    private static final float FADE_IN = 2.0f;
    private static final float FADE_OUT = 5.0f;

    private static Boolean flightPose;

    private Move move;
    private int age;

    private FlyMoveLayer() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new FlyMoveLayer());
    }

    private static FlyMoveLayer of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof FlyMoveLayer layer ? layer : null;
    }

    // Empieza la animación (el jugador propio y los demás) y, en el dash, las estelas
    static void play(AbstractClientPlayer player, Move move) {
        if (move == Move.FLY_DASH && player.isInWater()) {
            SwimFx.onMove(player, Move.SWIM_DASH);
        } else if (move == Move.FLY_DASH) {
            DashWindFx.start(player, move);
            FlyFx.dash(player);
        }
        FlyMoveLayer layer = of(player);
        if (layer != null && Config.animationEnabled(move)) {
            layer.move = move;
            layer.age = 0;
        }
    }

    static boolean isAnimating(AbstractClientPlayer player) {
        FlyMoveLayer layer = of(player);
        return layer != null && layer.isActive();
    }

    // Lo que dura cada una (ticks)
    static int length(Move move) {
        return switch (move) {
            case FLY_DASH -> 17;
            case FLY_ROLL_LEFT, FLY_ROLL_RIGHT, FLY_DODGE_FORWARD -> 15;
            default -> 13;
        };
    }

    @Override
    public void tick() {
        if (move != null && ++age >= length(move)) {
            move = null;
        }
    }

    @Override
    public boolean isActive() {
        return move != null;
    }

    @Override
    public void setupAnim(float tickDelta) {
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (move == null || type != TransformType.ROTATION && type != TransformType.BEND) {
            return value0;
        }
        float t = age + tickDelta;
        float w = smooth(t / FADE_IN) * smooth((length(move) - t) / FADE_OUT);
        if ("body".equals(modelName)) {
            return type == TransformType.ROTATION ? turned(value0, t, w) : value0;
        }
        boolean right = modelName.startsWith("right");
        float[] pose = switch (modelName) {
            case "rightArm", "leftArm" -> arm(right, t);
            case "rightLeg", "leftLeg" -> leg(right, t);
            default -> null;
        };
        if (pose == null) {
            return value0;
        }
        // (bendy-lib: el doblez va en el segundo número; los codos se doblan con signo negativo y las rodillas con positivo)
        return type == TransformType.BEND ? new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), pose[2]), value0.getZ())
                : new Vec3f(Mth.lerp(w, value0.getX(), pose[0]), Mth.lerp(w, value0.getY(), 0.0f), Mth.lerp(w, value0.getZ(), pose[1]));
    }

    // El giro del cuerpo, sumado al que ya trae de las capas de debajo
    private Vec3f turned(Vec3f value0, float t, float w) {
        float whole = smooth((t - 0.5f) / (length(move) - 3.0f)) * Mth.TWO_PI;
        // (de lado y hacia atrás: se quiebra deprisa y vuelve despacio)
        float swing = smooth(t / 3.5f) * smooth((length(move) - t) / 7.0f);
        Quaternionf own = new Quaternionf();
        switch (move) {
            case FLY_DASH -> own.rotationX(Mth.lerp(opened(t), 0.35f, hasFlightPose() ? -0.1f : -1.0f) * w);
            case FLY_ROLL_LEFT -> own.rotationY(-whole);
            case FLY_ROLL_RIGHT -> own.rotationY(whole);
            case FLY_DODGE_FORWARD -> own.rotationX(-whole);
            case FLY_DODGE_LEFT -> own.rotationZ(-1.0f * swing).rotateY(0.7f * swing);
            case FLY_DODGE_RIGHT -> own.rotationZ(1.0f * swing).rotateY(-0.7f * swing);
            default -> own.rotationX(0.95f * swing);
        }
        // Player Animator gira el cuerpo con Z, Y, X: se compone con cuaterniones y se vuelve a pasar a esos tres ángulos
        Matrix3f m = new Quaternionf().rotationZYX(value0.getZ(), value0.getY(), value0.getX()).mul(own).get(new Matrix3f());
        return new Vec3f((float) Math.atan2(m.m12, m.m22), (float) Math.asin(Mth.clamp(-m.m02, -1.0f, 1.0f)), (float) Math.atan2(m.m01, m.m00));
    }

    // Un brazo: {adelante (negativo) o atrás, hacia fuera (positivo), codo}
    private float[] arm(boolean right, float t) {
        float[] pose = switch (move) {
            case FLY_DASH -> {
                float open = opened(t);
                float shake = Mth.sin(t * 2.7f + (right ? 0.0f : 1.6f)) * 0.04f * open;
                yield new float[] { Mth.lerp(open, -0.9f, 0.85f) + shake, Mth.lerp(open, -0.15f, 0.42f), Mth.lerp(open, 1.7f, 0.3f) };
            }
            case FLY_ROLL_LEFT, FLY_ROLL_RIGHT -> new float[] { right ? -0.85f : -0.7f, -0.4f, 1.65f };
            case FLY_DODGE_FORWARD -> new float[] { -1.0f, 0.1f, 1.35f };
            case FLY_DODGE_BACK -> new float[] { right ? -1.55f : -1.25f, 0.45f, right ? 0.45f : 0.8f };
            // (el brazo del lado hacia el que se aparta, recogido ante el pecho; el otro, abierto para equilibrarse)
            default -> right == (move == Move.FLY_DODGE_RIGHT) ? new float[] { -0.95f, -0.25f, 1.5f } : new float[] { -0.35f, 1.35f, 0.5f };
        };
        pose[1] *= right ? 1.0f : -1.0f;
        pose[2] = -pose[2];
        return pose;
    }

    private float[] leg(boolean right, float t) {
        float[] pose = switch (move) {
            case FLY_DASH -> {
                float open = opened(t);
                yield new float[] { Mth.lerp(open, right ? -1.1f : -0.8f, right ? 0.1f : 0.22f), 0.03f, Mth.lerp(open, 1.5f, right ? 0.12f : 0.5f) };
            }
            case FLY_ROLL_LEFT, FLY_ROLL_RIGHT -> new float[] { right ? 0.05f : 0.15f, -0.03f, right ? 0.2f : 0.5f };
            case FLY_DODGE_FORWARD -> new float[] { -1.55f, 0.06f, 1.5f };
            case FLY_DODGE_BACK -> new float[] { right ? -0.95f : -0.5f, 0.08f, right ? 1.1f : 0.6f };
            default -> right == (move == Move.FLY_DODGE_RIGHT) ? new float[] { -0.95f, 0.1f, 1.45f } : new float[] { 0.1f, 0.3f, 0.3f };
        };
        pose[1] *= right ? 1.0f : -1.0f;
        return pose;
    }

    // El dash: de encogido (0) a estirado (1)
    private static float opened(float t) {
        return smooth((t - 1.5f) / 2.5f);
    }

    // ¿Tumba ya el cuerpo Comfy's Animations? Sin él, el cuerpo va de pie y en el dash lo tumba esta capa
    private static boolean hasFlightPose() {
        if (flightPose == null) {
            flightPose = ModList.get().isLoaded("comfysanimations");
        }
        return flightPose;
    }

    private static float smooth(float x) {
        float c = Mth.clamp(x, 0.0f, 1.0f);
        return c * c * (3.0f - 2.0f * c);
    }
}
