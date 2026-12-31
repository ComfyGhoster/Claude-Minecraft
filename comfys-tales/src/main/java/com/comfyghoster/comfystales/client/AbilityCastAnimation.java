package com.comfyghoster.comfystales.client;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.util.Mth;

// La animación de lanzar una habilidad activa (por ahora, las Raíces del Elfo), con Player Animator y calculada en cada
// fotograma (como los saltitos):
//   0-4 ticks: sube los brazos por encima de la cabeza, echándose un poco atrás (coge impulso)
//   4-7: los baja de golpe hacia el suelo, por delante, agachándose e inclinándose hacia delante
//   7-11: se queda así, con las manos hacia el suelo (las raíces brotan)
//   11-16: vuelve a la postura normal
final class AbilityCastAnimation implements IAnimation {
    private static final int DURATION = 16;
    private static final float ARMS_UP = -2.7f;
    private static final float ARMS_DOWN = -0.55f;
    private static final float CROUCH = 0.85f;

    // Ticks desde que empezó (-1 = nada)
    private int age = -1;
    private int ageBefore = -1;

    // Valores para este fotograma
    private float weight;
    private float armX;
    private float armOpen;
    private float crouch;
    private float pitch;

    void start() {
        age = 0;
        ageBefore = 0;
    }

    void tickState() {
        ageBefore = age;
        if (age >= 0) {
            age++;
            if (age > DURATION) {
                age = -1;
            }
        }
    }

    @Override
    public boolean isActive() {
        return age >= 0 && TalesClientConfig.abilityAnimation();
    }

    @Override
    public void setupAnim(float tickDelta) {
        if (age < 0) {
            weight = 0.0f;
            return;
        }
        float t = ageBefore >= 0 ? Mth.lerp(tickDelta, ageBefore, age) : age;
        if (t < 4.0f) {
            float r = DeerStepMotion.smooth(t / 4.0f);
            armX = ARMS_UP * r;
            armOpen = 0.1f * r;
            crouch = 0.0f;
            pitch = 0.15f * r;
        } else if (t < 7.0f) {
            float s = DeerStepMotion.smooth((t - 4.0f) / 3.0f);
            armX = Mth.lerp(s, ARMS_UP, ARMS_DOWN);
            armOpen = Mth.lerp(s, 0.1f, 0.22f);
            crouch = CROUCH * s;
            pitch = Mth.lerp(s, 0.15f, -0.3f);
        } else {
            armX = ARMS_DOWN;
            armOpen = 0.22f;
            crouch = CROUCH;
            pitch = -0.3f;
        }
        weight = t < 11.0f ? 1.0f : 1.0f - DeerStepMotion.smooth((t - 11.0f) / 5.0f);
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value) {
        if (weight <= 0.0f) {
            return value;
        }
        float x = value.getX();
        float y = value.getY();
        float z = value.getZ();
        float c = crouch * weight;
        boolean position = type == TransformType.POSITION;
        boolean rotation = type == TransformType.ROTATION;
        switch (modelName) {
            case "body" -> {
                // El personaje entero: pitch positivo = hacia atrás; baja un poco al agacharse
                if (position) {
                    return new Vec3f(x, y - DeerStepMotion.CROUCH_DROP * c, z);
                }
                if (rotation) {
                    return new Vec3f(x + pitch * weight, y, z);
                }
            }
            case "torso" -> {
                if (position) {
                    return new Vec3f(x, y + 3.2f * c, z);
                }
                if (rotation) {
                    return new Vec3f(x + 0.5f * c, y, z);
                }
            }
            case "head" -> {
                if (position) {
                    return new Vec3f(x, y + 4.2f * c, z);
                }
                if (rotation) {
                    // Mira al suelo donde golpea
                    return new Vec3f(x + 0.25f * c, y, z);
                }
            }
            case "rightArm", "leftArm" -> {
                float side = modelName.equals("rightArm") ? 1.0f : -1.0f;
                if (position) {
                    return new Vec3f(x, y + 3.2f * c, z);
                }
                if (rotation) {
                    return new Vec3f(Mth.lerp(weight, x, armX), Mth.lerp(weight, y, 0.0f), Mth.lerp(weight, z, side * armOpen));
                }
            }
            case "rightLeg", "leftLeg" -> {
                if (position) {
                    return new Vec3f(x, y + 0.2f * c, z + 4.0f * c);
                }
            }
            default -> {
            }
        }
        return value;
    }
}
