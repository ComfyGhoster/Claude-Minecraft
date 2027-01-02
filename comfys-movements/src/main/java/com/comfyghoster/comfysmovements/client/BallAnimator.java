package com.comfyghoster.comfysmovements.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// LA BOLA QUE GIRA (DODGE_BALL, client/DodgeBall), calculada en cada fotograma y no con fotogramas clave, porque depende de cómo venga:
//  - parte de la pose y del giro que llevara el esquive en ESE momento y sigue dando vueltas hacia el mismo lado, más deprisa cuanto más corre
//  - se encoge enseguida y luego, mientras vuela, se va enroscando cada vez más
//  - al caer acaba la vuelta que llevara a medias, abriéndose, y queda de pie
// Va justo encima de los movimientos (900). Lo ven también los demás jugadores: solo necesita saber que empezó y a qué velocidad se mueve
public final class BallAnimator implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "ball");
    private static final int LAYER_PRIORITY = 905;
    private static final float TURN = Mth.TWO_PI;
    // Radianes por tick: parado y lo que se suma por cada bloque por tick
    private static final float SPIN = 0.62f;
    private static final float SPIN_BY_SPEED = 0.7f;
    private static final float MAX_SPIN = 1.5f;
    // Hecho una bola el centro queda más alto que de pie: en el suelo se baja esto (bloques)
    private static final float GROUND_DROP = 0.3f;
    // Las poses, en grados: {piernas, rodillas, brazos, codos, cabeza}. Encogido, y enroscado del todo
    private static final float[] TUCK = { -105.0f, 120.0f, -95.0f, 60.0f, 30.0f };
    private static final float[] TIGHT = { -128.0f, 148.0f, -78.0f, 105.0f, 58.0f };

    private final AbstractClientPlayer player;
    private boolean rolling;
    // Hacia dónde gira: -1 de cabeza hacia delante, 1 hacia atrás
    private float sign = -1.0f;
    // El giro del cuerpo con el que venía el esquive (se lee al dibujar el primer fotograma)
    private boolean known;
    private float startPitch;
    private float startYaw;
    private float angle;
    private float angleO;
    // Lo encogido que está (0 a 1), y lo enroscado (0 a 1)
    private float curl;
    private float curlO;
    private float tight;
    private float tightO;
    // Al acabar: los ticks que tarda en completar la vuelta y cuántos lleva (0 = no está acabando)
    private int endTicks;
    private int endAge;
    private float endFrom;
    private float endTo;
    private float endCurl;

    private BallAnimator(AbstractClientPlayer player) {
        this.player = player;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, BallAnimator::new);
    }

    private static BallAnimator of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof BallAnimator ball ? ball : null;
    }

    // from = el esquive que se convierte en bola (MoveAnimator)
    static void start(AbstractClientPlayer player, Move from) {
        BallAnimator ball = of(player);
        if (ball == null) {
            return;
        }
        ball.rolling = true;
        ball.sign = from == Move.DODGE_BACK || from == Move.BACKSTEP ? 1.0f : -1.0f;
        ball.known = false;
        ball.angle = ball.angleO = 0.0f;
        ball.curl = ball.curlO = 0.0f;
        ball.tight = ball.tightO = 0.0f;
        ball.endTicks = 0;
    }

    // Un golpe la corta: acaba la vuelta en un suspiro y deja ver el golpe
    static void cut(AbstractClientPlayer player) {
        if (MoveAnimator.current(player) == Move.DODGE_BALL) {
            MoveAnimator.stop(player);
        }
        BallAnimator ball = of(player);
        if (ball != null && ball.rolling && ball.endTicks == 0) {
            ball.finish(true);
        }
    }

    static boolean isRolling(AbstractClientPlayer player) {
        BallAnimator ball = of(player);
        return ball != null && ball.isActive();
    }

    // Cada tick (lo llama MoveAnimator: Player Animator solo avisa a las capas que ya están activas)
    static void tickAll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            BallAnimator ball = of(player);
            if (ball != null && ball.isActive()) {
                ball.update();
            }
        }
    }

    private void update() {
        angleO = angle;
        curlO = curl;
        tightO = tight;
        if (endTicks > 0) {
            if (++endAge > endTicks) {
                rolling = false;
                endTicks = 0;
                curl = curlO = 0.0f;
                return;
            }
            float p = endAge / (float) endTicks;
            angle = Mth.lerp(1.0f - (1.0f - p) * (1.0f - p), endFrom, endTo);
            // (sigue hecho una bola hasta la mitad: abrirse de lado en el suelo lo metería dentro)
            curl = endCurl * (1.0f - Mth.clamp((p - 0.35f) / 0.65f, 0.0f, 1.0f));
            tight *= 0.7f;
            return;
        }
        // (los demás jugadores: si se les ve dar un golpe, es que la han cortado)
        if (CombatLayers.striking(player)) {
            cut(player);
            return;
        }
        Move move = MoveAnimator.current(player);
        if (move != Move.DODGE_BALL) {
            finish(move != null && !move.isLanding());
            return;
        }
        float speed = (float) Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
        angle += sign * Math.min(MAX_SPIN, SPIN + SPIN_BY_SPEED * speed);
        curl += (1.0f - curl) * 0.5f;
        tight = Math.min(1.0f, tight + 0.09f);
    }

    // Completa la vuelta: hasta quedar derecho, siempre hacia el mismo lado. hurry = otro movimiento ya ha tomado el relevo
    private void finish(boolean hurry) {
        float total = startPitch + angle;
        float upright = sign < 0.0f ? Mth.floor(total / TURN) * TURN : Mth.ceil(total / TURN) * TURN;
        endFrom = angle;
        endTo = upright - startPitch;
        endTicks = hurry ? 2 : Mth.clamp(Math.round(Math.abs(endTo - endFrom) / 0.9f), 4, 8);
        endAge = 0;
        endCurl = curl;
    }

    @Override
    public boolean isActive() {
        return rolling;
    }

    @Override
    public void setupAnim(float tickDelta) {
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (!rolling) {
            return value0;
        }
        float w = Mth.lerp(tickDelta, curlO, curl);
        float t = Mth.lerp(tickDelta, tightO, tight);
        boolean rotation = type == TransformType.ROTATION;
        switch (modelName) {
            case "body" -> {
                if (rotation) {
                    if (!known) {
                        known = true;
                        startPitch = value0.getX();
                        startYaw = value0.getY();
                    }
                    float leave = endTicks > 0 ? Mth.clamp((endAge - 1 + tickDelta) / endTicks, 0.0f, 1.0f) : 0.0f;
                    // (siempre dentro de una vuelta: los muelles de Comfy's Animations se saltan el paso de 360 a 0)
                    float pitch = (startPitch + Mth.lerp(tickDelta, angleO, angle)) % TURN;
                    return new Vec3f(pitch, Mth.lerp(leave, startYaw, 0.0f), Mth.lerp(leave, 0.0f, value0.getZ()));
                }
                if (type == TransformType.POSITION) {
                    float drop = player.onGround() ? GROUND_DROP : 0.0f;
                    return new Vec3f(value0.getX() * (1.0f - w), Mth.lerp(w, value0.getY(), -drop), value0.getZ() * (1.0f - w));
                }
            }
            case "torso" -> {
                if (rotation || type == TransformType.BEND) {
                    return new Vec3f(value0.getX(), value0.getY() * (1.0f - w), value0.getZ() * (1.0f - w));
                }
            }
            case "head" -> {
                if (rotation) {
                    return new Vec3f(Mth.lerp(w, value0.getX(), pose(4, t)), value0.getY() * (1.0f - w), value0.getZ() * (1.0f - w));
                }
            }
            case "rightArm", "leftArm" -> {
                float side = modelName.equals("rightArm") ? -1.0f : 1.0f;
                if (rotation) {
                    // (un poco hacia dentro: abrazan las piernas)
                    return new Vec3f(Mth.lerp(w, value0.getX(), pose(2, t)), Mth.lerp(w, value0.getY(), side * 0.18f), Mth.lerp(w, value0.getZ(), side * 0.12f));
                }
                if (type == TransformType.BEND) {
                    return new Vec3f(value0.getX() * (1.0f - w), Mth.lerp(w, value0.getY(), -pose(3, t)), value0.getZ());
                }
            }
            case "rightLeg", "leftLeg" -> {
                if (rotation) {
                    return new Vec3f(Mth.lerp(w, value0.getX(), pose(0, t)), value0.getY() * (1.0f - w), value0.getZ() * (1.0f - w));
                }
                if (type == TransformType.BEND) {
                    return new Vec3f(value0.getX() * (1.0f - w), Mth.lerp(w, value0.getY(), pose(1, t)), value0.getZ());
                }
            }
            default -> {
            }
        }
        return value0;
    }

    private static float pose(int part, float tight) {
        return Mth.lerp(tight, TUCK[part], TIGHT[part]) * Mth.DEG_TO_RAD;
    }
}
