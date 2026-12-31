package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// UNA CAPA DE PLAYER ANIMATOR QUE REPRODUCE UNA ANIMACIÓN "DE CÓDIGO" (una función que dice la postura en cada instante).
// La usan las animaciones de espera (IdleAnimations) y las reacciones (Reactions), cada una con su propia capa y prioridad.
//  - Entrada y salida suaves: el "peso" sube al empezar y baja al acabar (0 = no se nota, 1 = postura completa)
//  - cancel(): corta la animación con un fundido rápido (p. ej. si el jugador se mueve)
public final class PoseLayer implements IAnimation {
    // Una animación: cuánto dura (ticks), cuánto tarda en entrar y salir, y la postura en cada momento
    public interface Anim {
        int duration();

        default int fadeIn() {
            return 8;
        }

        default int fadeOut() {
            return 10;
        }

        // Rellena "pose" para el instante "t" (ticks desde el principio, con decimales). "layer" da datos extra (hacia dónde mirar...)
        void pose(float t, Pose pose, PoseLayer layer);
    }

    final AbstractClientPlayer player;
    private Anim anim;
    // Edad del gesto (ticks) y la que tenía en el tick anterior, para interpolar entre las dos
    private int age;
    private int ageO;
    // Ya acabó: se borra en el siguiente tick, para que el último tramo del fundido se llegue a ver
    private boolean finished;
    private boolean mirrored;
    // Fundido de cancelación (1 = normal; va bajando a 0 si se cancela)
    private float cancelFade = 1.0f;
    private boolean cancelling;
    private float weight;
    private float weightO;
    // La postura calculada para este fotograma y su peso
    private final Pose pose = new Pose();
    private float frameWeight;
    // Giro (radianes, respecto a donde mira el jugador) hacia algo que le llamó la atención (p. ej. la explosión)
    public float lookYaw;

    public PoseLayer(AbstractClientPlayer player) {
        this.player = player;
    }

    public void play(Anim newAnim, boolean mirror) {
        anim = newAnim;
        age = 0;
        ageO = 0;
        finished = false;
        mirrored = mirror;
        cancelling = false;
        cancelFade = 1.0f;
    }

    public void cancel() {
        if (anim != null) {
            cancelling = true;
        }
    }

    public boolean playing() {
        return anim != null && !finished;
    }

    public Anim current() {
        return anim;
    }

    // Lo que avanza el gesto en cada tick del juego. Los gestos se ajustaron a la vista cuando avanzaban DOS veces por tick (el método se
    // llamaba tick(), como uno de Player Animator, y lo llamaban los dos): se conserva ese ritmo. Con 1 durarían el doble
    private static final int STEPS = 2;

    // Avanza un tick del juego (20 veces por segundo). NO llamarlo tick(): Player Animator lo ejecutaría también por su cuenta
    public void advance() {
        weightO = weight;
        ageO = age;
        if (finished) {
            anim = null;
            finished = false;
        }
        for (int i = 0; i < STEPS && anim != null && !finished; i++) {
            step();
        }
        if (anim == null) {
            weight = 0.0f;
        }
    }

    private void step() {
        age++;
        if (cancelling) {
            // Corte rápido pero suave (unos 4 ticks)
            cancelFade -= 0.25f;
        }
        int dur = anim.duration();
        float in = Pose.smooth(age / (float) Math.max(1, anim.fadeIn()));
        float out = Pose.smooth((dur - age) / (float) Math.max(1, anim.fadeOut()));
        weight = Math.max(0.0f, Math.min(in, out) * Math.max(0.0f, cancelFade));
        if (age >= dur || cancelFade <= 0.0f) {
            finished = true;
            weight = 0.0f;
        }
    }

    @Override
    public boolean isActive() {
        return anim != null || weight > 0.0f || weightO > 0.0f;
    }

    // Una vez por fotograma: calcula la postura del instante exacto
    @Override
    public void setupAnim(float tickDelta) {
        frameWeight = Mth.lerp(tickDelta, weightO, weight);
        if (anim == null || frameWeight <= 0.001f) {
            frameWeight = anim == null ? 0.0f : frameWeight;
            return;
        }
        float t = Math.min(Mth.lerp(tickDelta, (float) ageO, (float) age), anim.duration());
        pose.relaxed(t);
        anim.pose(t, pose, this);
        if (mirrored) {
            pose.mirror();
        }
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        float w = frameWeight;
        if (w <= 0.001f || anim == null) {
            return value0;
        }
        switch (modelName) {
            case "head" -> {
                if (type == TransformType.ROTATION) {
                    // Se suma a donde ya mira (no se tuerce del todo el cuello)
                    return new Vec3f(Mth.clamp(value0.getX() + pose.head[0] * w, -1.5f, 1.5f), value0.getY() + pose.head[1] * w,
                            value0.getZ() + pose.head[2] * w);
                }
            }
            case "body" -> {
                if (type == TransformType.ROTATION) {
                    return new Vec3f(value0.getX() + pose.body[0] * w, value0.getY() + pose.body[1] * w, value0.getZ() + pose.body[2] * w);
                }
                if (type == TransformType.POSITION) {
                    return new Vec3f(value0.getX(), value0.getY() + pose.bodyY * w, value0.getZ());
                }
            }
            case "rightArm" -> {
                return limb(type, value0, w, pose.rightArm, -pose.rightElbow);
            }
            case "leftArm" -> {
                return limb(type, value0, w, pose.leftArm, -pose.leftElbow);
            }
            case "rightLeg" -> {
                return limb(type, value0, w, pose.rightLeg, pose.rightKnee);
            }
            case "leftLeg" -> {
                return limb(type, value0, w, pose.leftLeg, pose.leftKnee);
            }
            default -> {
            }
        }
        return value0;
    }

    // Brazos y piernas: mezcla desde la postura normal hasta la de la animación; el doblez va en Vec3f(eje 0, ángulo, 0) como pide bendy-lib
    private static Vec3f limb(TransformType type, Vec3f value0, float w, float[] rot, float bend) {
        if (type == TransformType.ROTATION) {
            return new Vec3f(Mth.lerp(w, value0.getX(), rot[0]), Mth.lerp(w, value0.getY(), rot[1]), Mth.lerp(w, value0.getZ(), rot[2]));
        }
        if (type == TransformType.BEND) {
            return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), bend), 0.0f);
        }
        return value0;
    }
}
