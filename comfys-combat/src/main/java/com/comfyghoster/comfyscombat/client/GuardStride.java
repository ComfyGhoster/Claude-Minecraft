package com.comfyghoster.comfyscombat.client;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// ANDAR CUBRIÉNDOSE (guardia de puños, de espada y del escudo) O CON EL MAZO ALZADO (MaceThrowClient), igual que la ballesta (CrossbowStance): QUIETO, la pose entera de la
// guardia (piernas en postura de pelea, torso girado); ANDANDO, solo quedan los BRAZOS en guardia: el torso y las piernas se sueltan hacia
// lo que hay debajo (los pasos procedurales de Comfy's Movements, rectos y vivos, o el andar de Minecraft). Antes se sumaban pasos a la
// postura de pelea y se veía rígido.
// El paso de una a otra es un fundido suave, con margen de velocidad (empieza a "andar" a 0,02 bloques por tick y deja de hacerlo por
// debajo de 0,008, así no parpadea). Va pegado a la animación de la guardia (se aplica a lo que ella devuelve)
final class GuardStride extends AbstractModifier {
    // Cuánto de ese giro se devuelve a los brazos (1 = todo)
    private static final float ARM_FOLLOW = 1.0f;
    private final float armFollow;
    private final AbstractClientPlayer player;
    private final BooleanSupplier enabled;
    // Qué parte del giro del torso se queda en la animación aunque ande (0 = se suelta entero): el latigazo al lanzar el mazo lo necesita
    private final DoubleSupplier bodyKept;
    // Cuánto anda (0 quieto, 1 andando), con su valor del tick anterior
    private float amount;
    private float amountOld;
    private boolean walking;
    private final Pace pace = new Pace();

    GuardStride(AbstractClientPlayer player, BooleanSupplier enabled) {
        this(player, enabled, () -> 0.0);
    }

    GuardStride(AbstractClientPlayer player, BooleanSupplier enabled, DoubleSupplier bodyKept) {
        this(player, enabled, bodyKept, ARM_FOLLOW);
    }

    // (armFollow = -1: los brazos siguen apuntando exactamente adonde apuntaban con el torso girado. Para el tridente, que va tumbado: con 1 se cruzaba)
    GuardStride(AbstractClientPlayer player, BooleanSupplier enabled, DoubleSupplier bodyKept, float armFollow) {
        this.armFollow = armFollow;
        this.player = player;
        this.enabled = enabled;
        this.bodyKept = bodyKept;
    }

    @Override
    public void tick() {
        super.tick();
        amountOld = amount;
        double speed = pace.step(player);
        if (player.onGround()) {
            walking = speed > (walking ? 0.008 : 0.02);
        }
        float target = enabled.getAsBoolean() && walking ? 1.0f : 0.0f;
        // (unos 5 ticks para entrar o salir)
        amount += (target - amount) * 0.35f;
        if (Math.abs(target - amount) < 0.01f) {
            amount = target;
        }
    }

    // Cuánto está andando ahora mismo (0 quieto, 1 andando), suavizado entre ticks
    float walking(float tickDelta) {
        return Mth.lerp(tickDelta, amountOld, amount);
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
        float w = walking(tickDelta);
        if (w <= 0.001f) {
            return value;
        }
        // El torso y las piernas: de la pose de la guardia hacia lo de debajo (los pasos). Los brazos y la cabeza no se tocan
        boolean legsOrBody = "body".equals(modelName) || "torso".equals(modelName) || "rightLeg".equals(modelName)
                || "leftLeg".equals(modelName);
        if (!legsOrBody) {
            // Los brazos van montados en el torso: la guardia lo lleva girado y, al soltarlo, los brazos se irían de lado. Se les suma el
            // giro que el torso pierde, para que sigan apuntando adonde apuntaban en la guardia
            if (type == TransformType.ROTATION && ("rightArm".equals(modelName) || "leftArm".equals(modelName))) {
                float bodyYaw = super.get3DTransform("body", TransformType.ROTATION, tickDelta, Vec3f.ZERO).getY();
                return new Vec3f(value.getX(), value.getY() + armFollow * w * (1.0f - (float) bodyKept.getAsDouble()) * bodyYaw, value.getZ());
            }
            return value;
        }
        if ("body".equals(modelName) && type == TransformType.ROTATION) {
            w *= 1.0f - (float) bodyKept.getAsDouble();
        }
        return new Vec3f(Mth.lerp(w, value.getX(), value0.getX()), Mth.lerp(w, value.getY(), value0.getY()),
                Mth.lerp(w, value.getZ(), value0.getZ()));
    }
}
