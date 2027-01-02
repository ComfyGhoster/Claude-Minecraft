package com.comfyghoster.comfyscombat.client;

import java.util.function.BooleanSupplier;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// ATACAR VOLANDO (vuelo de creativo) y EN EL AGUA (nadando o flotando): el cuerpo lo lleva la postura del vuelo o la del nado (FlightPose y TurtleSwim de
// Comfy's Animations: tumbado, flotando...) y el
// ataque se pone ENCIMA, en vez de ponerlo de pie:
// - las piernas y la altura del cuerpo son las del vuelo, y el torso le suma parte de su giro
// - los brazos siguen golpeando hacia delante aunque el cuerpo vaya tumbado (se les devuelve la inclinación)
// - en las patadas y los giros ("wholeBody") el cuerpo se levanta hasta la mitad y las piernas son las del golpe
// Va pegado por fuera a la animación y por dentro del fundido de salida, así al acabar vuelve al vuelo sin saltos
final class FlyingBody extends AbstractModifier {
    private static final float TWIST = 0.5f;
    private static final float WHOLE_KEEP = 0.45f;

    private final AbstractClientPlayer player;
    private final BooleanSupplier wholeBody;
    private float amount;
    private float amountOld;
    // La inclinación de lo que hay debajo (la postura del vuelo) y la del golpe, para los brazos
    private float belowPitch;

    FlyingBody(AbstractClientPlayer player, BooleanSupplier wholeBody) {
        this.player = player;
        this.wholeBody = wholeBody;
    }

    @Override
    public void tick() {
        super.tick();
        amountOld = amount;
        amount = Mth.clamp(amount + (player.getAbilities().flying || WaterCombat.afloat(player) ? 0.34f : -0.34f), 0.0f, 1.0f);
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
        float w = Mth.lerp(Mth.clamp(tickDelta, 0.0f, 1.0f), amountOld, amount);
        boolean rotation = type == TransformType.ROTATION;
        if (rotation && "body".equals(modelName)) {
            // (nadando rápido, quien lo tumba es Minecraft, no la postura)
            belowPitch = value0.getX() - 1.5f * player.getSwimAmount(Mth.clamp(tickDelta, 0.0f, 1.0f));
        }
        if (w <= 0.0f) {
            return value;
        }
        boolean whole = wholeBody.getAsBoolean();
        switch (modelName) {
            case "body" -> {
                if (rotation) {
                    float keep = whole ? WHOLE_KEEP : 1.0f;
                    float own = whole ? 1.0f : TWIST;
                    return mix(w, value, new Vec3f(value0.getX() * keep + value.getX() * own, value0.getY() + value.getY() * (whole ? 1.0f : own),
                            value0.getZ() * keep + value.getZ() * own));
                }
                return type == TransformType.POSITION ? mix(w, value, value0) : value;
            }
            case "rightLeg", "leftLeg", "head", "torso" -> {
                return whole && !"head".equals(modelName) ? value : mix(w, value, value0);
            }
            case "rightArm", "leftArm" -> {
                if (!rotation) {
                    return value;
                }
                float tilt = belowPitch * (whole ? WHOLE_KEEP : 1.0f);
                // (sin pasar de estirados por encima de la cabeza)
                float pitch = Math.max(Math.min(value.getX(), -3.3f), value.getX() + tilt * w * forward(value.getX()));
                return new Vec3f(pitch, value.getY(), value.getZ());
            }
            default -> {
                return value;
            }
        }
    }

    // Solo se corrige el brazo que va hacia delante: el que cuelga o se abre se queda con el cuerpo
    private static float forward(float pitch) {
        return Mth.clamp(-pitch / 1.0f, 0.0f, 1.0f);
    }

    private static Vec3f mix(float w, Vec3f from, Vec3f to) {
        return new Vec3f(Mth.lerp(w, from.getX(), to.getX()), Mth.lerp(w, from.getY(), to.getY()), Mth.lerp(w, from.getZ(), to.getZ()));
    }
}
