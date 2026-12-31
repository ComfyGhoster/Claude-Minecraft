package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// QUE LOS PIES NO SE HUNDAN EN EL SUELO al andar, al correr y agachado en sigilo. En cada fotograma mira dónde queda cada pie con la pose que hay y,
// si está bajo el suelo, dobla esa pierna justo lo que falta. El cuerpo no se mueve, y un pie que ya está por encima del suelo no se toca.
// Va por encima de los muelles (4400) y por debajo del FloorGuard de Movements (4450, el deslizamiento) y de la primera persona (5000)
public final class FeetGuard implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "feet_guard");
    private static final int LAYER_PRIORITY = 4440;
    private static final float FADE = 0.25f;
    // Minecraft dibuja un poco más abajo (2 píxeles) a quien va agachado
    private static final float CROUCH_DROP = 0.125f;
    // Un píxel del modelo en bloques (el jugador se dibuja al 93,75 %) y la altura del eje sobre el que gira el cuerpo
    private static final float PIXEL = 0.9375f / 16.0f;
    private static final float PIVOT = 0.7f;
    // Lo que puede hundirse la punta del pie sin que se note (bloques), y lo más que se dobla de más una rodilla (radianes)
    private static final float SINK = 0.01f;
    private static final float MAX_BEND = 1.4f;

    // Para las pruebas: apagarla y comparar
    static boolean devOff;

    private final AbstractClientPlayer player;
    private float weight;
    private float weightO;
    // La inclinación y la altura del cuerpo en este fotograma (Player Animator las pide antes que las piernas)
    private Vec3f bodyTurn = Vec3f.ZERO;
    private float bodyY;
    // Por pierna (0 derecha, 1 izquierda): dónde cuelga de la cadera, y lo que se le suma al muslo y a la rodilla
    private final Vec3f[] hip = { new Vec3f(-1.9f, 12.0f, 0.0f), new Vec3f(1.9f, 12.0f, 0.0f) };
    private final float[] thighAdd = new float[2];
    private final float[] kneeAdd = new float[2];
    // Quieto, el doblez llega poco a poco: justo cuando el pie deja de rozar el suelo la cuenta pasa de golpe de 20 grados a 0, y la rodilla saltaba
    private static final float STILL_SECONDS = 0.07f;
    private final float[] eased = new float[2];
    private final long[] easedAt = new long[2];
    // Mientras se pregunta por la rodilla de la pose, esta capa no contesta (si no, se llamaría a sí misma)
    private boolean asking;

    private FeetGuard(AbstractClientPlayer player) {
        this.player = player;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, FeetGuard::new);
    }

    // Cada tick (BodyTicker), después de los pasos y del sigilo
    static void tickAll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof FeetGuard guard) {
                guard.update();
            }
        }
    }

    private void update() {
        weightO = weight;
        // (los movimientos de Movements, como deslizarse o esquivar, colocan sus propias piernas)
        boolean on = (StepAnimator.isAnimating(player) || StealthCrouch.amount(player) > 0.0f) && !player.isPassenger() && !player.isSwimming()
                && !player.isVisuallyCrawling() && !MovementsBridge.isAnimating(player);
        weight = Mth.clamp(weight + (on ? FADE : -FADE), 0.0f, 1.0f);
    }

    @Override
    public boolean isActive() {
        return weight > 0.0f || weightO > 0.0f;
    }

    @Override
    public void setupAnim(float tickDelta) {
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        if (asking || devOff) {
            return value0;
        }
        if ("body".equals(modelName)) {
            if (type == TransformType.ROTATION) {
                bodyTurn = value0;
            } else if (type == TransformType.POSITION) {
                bodyY = value0.getY();
            }
            return value0;
        }
        int leg = "rightLeg".equals(modelName) ? 0 : "leftLeg".equals(modelName) ? 1 : -1;
        if (leg < 0) {
            return value0;
        }
        switch (type) {
            case POSITION -> {
                // (otras capas preguntan por la pose con ceros: eso no es la cadera)
                if (value0.getY() > 6.0f) {
                    hip[leg] = value0;
                }
                return value0;
            }
            case ROTATION -> {
                solve(modelName, leg, tickDelta, value0);
                return thighAdd[leg] == 0.0f ? value0 : new Vec3f(value0.getX() + thighAdd[leg], value0.getY(), value0.getZ());
            }
            case BEND -> {
                return kneeAdd[leg] == 0.0f ? value0 : new Vec3f(value0.getX(), value0.getY() + kneeAdd[leg], value0.getZ());
            }
            default -> {
                return value0;
            }
        }
    }

    private void solve(String name, int leg, float delta, Vec3f turn) {
        thighAdd[leg] = 0.0f;
        kneeAdd[leg] = 0.0f;
        float w = Mth.lerp(delta, weightO, weight);
        if (w <= 0.0f || !(player instanceof IAnimatedPlayer animated)) {
            return;
        }
        float knee;
        asking = true;
        try {
            knee = animated.playerAnimator_getAnimation().get3DTransform(name, TransformType.BEND, Vec3f.ZERO).getY();
        } finally {
            asking = false;
        }
        // Del modelo (en píxeles, con la Y hacia abajo y los pies en 24) al mundo, con el giro del cuerpo; y de ahí a la cadera
        Matrix4f hipMatrix = new Matrix4f().rotateZ(bodyTurn.getZ()).rotateY(bodyTurn.getY()).rotateX(bodyTurn.getX())
                .translate(0.0f, 1.501f * 0.9375f - PIVOT, 0.0f).scale(-PIXEL, -PIXEL, PIXEL)
                .translate(hip[leg].getX(), hip[leg].getY(), hip[leg].getZ()).rotateZ(turn.getZ()).rotateY(turn.getY());
        float base = PIVOT + bodyY - (player.isCrouching() ? CROUCH_DROP : 0.0f) + SINK - StepAnimator.floorOf(player, leg == 0);
        // Cuánto de lo que se dobla la rodilla lo pone el muslo hacia delante (el resto, la espinilla hacia atrás). Andando, a medias: el pie sube
        // recto. Agachado quieto, la pierna de delante sube la rodilla y la de atrás tumba la espinilla
        float crouch = StealthCrouch.stillness(player);
        float share = Mth.lerp(crouch, 0.5f, leg == 0 ? 1.0f : 0.0f);
        float low = 0.0f;
        float high = foot(hipMatrix, turn.getX(), knee) + base >= 0.0f ? 0.0f : MAX_BEND;
        // Se busca lo justo partiendo en dos
        for (int i = 0; i < 9 && high > 0.0f; i++) {
            float mid = (low + high) * 0.5f;
            if (foot(hipMatrix, turn.getX() - mid * share, knee + mid) + base < 0.0f) {
                low = mid;
            } else {
                high = mid;
            }
        }
        high = ease(leg, high);
        thighAdd[leg] = -high * share * w;
        kneeAdd[leg] = high * w;
    }

    private float ease(int leg, float wanted) {
        long now = System.nanoTime();
        float dt = (now - easedAt[leg]) / 1.0e9f;
        easedAt[leg] = now;
        boolean still = player.walkAnimation.speed() < 0.05f && player.onGround();
        // (andando, o si hace rato que no se le dibujaba: exacto, como siempre)
        eased[leg] = !still || dt > 0.25f ? wanted : Mth.lerp(1.0f - (float) Math.exp(-dt / STILL_SECONDS), eased[leg], wanted);
        return eased[leg];
    }

    // La esquina más baja del pie (bloques, respecto al eje del cuerpo)
    private static float foot(Matrix4f hip, float thigh, float knee) {
        Matrix4f shin = new Matrix4f(hip).rotateX(thigh).translate(0.0f, 6.0f, 0.0f).rotateX(knee);
        float low = Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            low = Math.min(low, shin.transformPosition(new Vector3f((i & 1) == 0 ? 2.0f : -2.0f, 6.0f, (i & 2) == 0 ? 2.0f : -2.0f)).y);
        }
        return low;
    }
}
