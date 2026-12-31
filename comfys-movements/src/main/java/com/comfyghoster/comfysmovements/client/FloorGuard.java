package com.comfyghoster.comfysmovements.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// QUE EL CUERPO NO ATRAVIESE EL SUELO al deslizarse y al levantarse después. En cada fotograma calcula dónde quedan las piernas, el torso y las manos con
// la pose que hay (la del deslizamiento, el frenado, los fundidos y los muelles de Comfy's Animations juntos) y, si algo queda bajo el suelo,
// sube el cuerpo justo lo que falta. Nunca lo baja. Va por encima de los muelles (4400) y por debajo de la primera persona (5000)
public final class FloorGuard implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "floor_guard");
    private static final int LAYER_PRIORITY = 4450;
    // Al acabar el deslizamiento sigue vigilando mientras se levanta (ticks), y luego se quita poco a poco
    private static final int GET_UP_TICKS = 12;
    private static final float FADE_TICKS = 5.0f;
    // Minecraft dibuja un poco más abajo (2 píxeles) a quien va agachado, y deslizándose cree que lo va
    private static final float CROUCH_DROP = 0.125f;
    // Un píxel del modelo en bloques (el jugador se dibuja al 93,75 %) y la altura del eje sobre el que gira el cuerpo
    private static final float PIXEL = 0.9375f / 16.0f;
    private static final float PIVOT = 0.7f;
    // Lo que sobresale la segunda capa de la skin (píxeles)
    private static final float SKIN = 0.25f;
    // Lo que puede hundirse una mano apoyada (bloques)
    private static final float HAND_SINK = 0.04f;

    private final AbstractClientPlayer player;
    private int sinceSlide = 1000;
    private float weight;
    private float weightO;

    private FloorGuard(AbstractClientPlayer player) {
        this.player = player;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, FloorGuard::new);
    }

    // Cada tick, para todos los jugadores que se ven (lo llama MoveAnimator). No vale el tick() de la capa: Player Animator solo se lo da a las
    // que ya están activas
    static void tickAll() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof FloorGuard guard) {
                guard.update();
            }
        }
    }

    private void update() {
        weightO = weight;
        sinceSlide = MoveAnimator.current(player) == Move.SLIDE ? 0 : Math.min(1000, sinceSlide + 1);
        if (sinceSlide <= GET_UP_TICKS && !player.isPassenger() && !player.isInWater()) {
            weight = 1.0f;
        } else {
            weight = Math.max(0.0f, weight - 1.0f / FADE_TICKS);
        }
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
        // (solo cambia la altura del cuerpo: preguntar aquí por las demás piezas no vuelve a entrar en este cálculo)
        if (type != TransformType.POSITION || !"body".equals(modelName) || !(player instanceof IAnimatedPlayer animated)) {
            return value0;
        }
        float w = Mth.lerp(tickDelta, weightO, weight);
        if (w <= 0.0f) {
            return value0;
        }
        float low = lowest(animated.playerAnimator_getAnimation()) + PIVOT + value0.getY() - (player.isCrouching() ? CROUCH_DROP : 0.0f);
        return low >= 0.0f ? value0 : new Vec3f(value0.getX(), value0.getY() - low * w, value0.getZ());
    }

    // El punto más bajo del cuerpo respecto al eje del cuerpo (bloques)
    private static float lowest(AnimationApplier pose) {
        Vec3f turn = pose.get3DTransform("body", TransformType.ROTATION, Vec3f.ZERO);
        // Del modelo (en píxeles, con la Y hacia abajo y los pies en 24) al mundo, con el giro del cuerpo
        Matrix4f body = new Matrix4f().rotateZ(turn.getZ()).rotateY(turn.getY()).rotateX(turn.getX())
                .translate(0.0f, 1.501f * 0.9375f - PIVOT, 0.0f).scale(-PIXEL, -PIXEL, PIXEL);
        float low = Float.MAX_VALUE;
        // La parte de abajo del torso (la cadera) y la de arriba (los hombros)
        low = Math.min(low, square(body, 12.0f, 4.0f, 2.0f));
        low = Math.min(low, square(body, 0.0f, 4.0f, 2.0f));
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "rightLeg" : "leftLeg";
            Vec3f r = pose.get3DTransform(name, TransformType.ROTATION, Vec3f.ZERO);
            float knee = pose.get3DTransform(name, TransformType.BEND, Vec3f.ZERO).getY();
            Matrix4f thigh = new Matrix4f(body).translate(side * 1.9f, 12.0f, 0.0f).rotateZ(r.getZ()).rotateY(r.getY()).rotateX(r.getX())
                    .translate(0.0f, 6.0f, 0.0f);
            // La rodilla (sin las esquinas: al doblarse, bendy-lib las redondea) y el pie
            low = Math.min(low, thigh.transformPosition(new Vector3f()).y - 2.0f * PIXEL);
            low = Math.min(low, square(thigh.rotateX(knee), 6.0f, 2.0f, 2.0f));
        }
        // Las manos: rozan el suelo a propósito, así que se les deja hundirse un pelo
        for (int side = -1; side <= 1; side += 2) {
            String name = side < 0 ? "rightArm" : "leftArm";
            Vec3f r = pose.get3DTransform(name, TransformType.ROTATION, Vec3f.ZERO);
            float elbow = pose.get3DTransform(name, TransformType.BEND, Vec3f.ZERO).getY();
            Matrix4f arm = new Matrix4f(body).translate(side * 5.0f, 2.0f, 0.0f).rotateZ(r.getZ()).rotateY(r.getY()).rotateX(r.getX())
                    .translate(side, 4.0f, 0.0f).rotateX(elbow);
            low = Math.min(low, square(arm, 6.0f, 1.5f, 2.0f) + HAND_SINK);
        }
        return low;
    }

    // La esquina más baja de un corte de una pieza (a la altura y, con medio ancho x y medio fondo z)
    private static float square(Matrix4f matrix, float y, float x, float z) {
        float low = Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            low = Math.min(low, matrix.transformPosition(new Vector3f((i & 1) == 0 ? x + SKIN : -x - SKIN, y, (i & 2) == 0 ? z + SKIN : -z - SKIN)).y);
        }
        return low;
    }
}
