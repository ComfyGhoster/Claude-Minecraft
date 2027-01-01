package com.comfyghoster.comfyscombat.client;

import java.util.function.BooleanSupplier;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// LOS PASOS DE BOXEADOR: al andar en guardia a puño (o golpeando cubierto) los pies no se cruzan; se deslizan en pasos cortos hacia donde se va
// (delante, atrás o de lado): primero uno y luego el otro, con las rodillas vivas y el cuerpo botando un poco. Se SUMAN a la postura, que sigue
// siendo la de boxeo de cintura para arriba. El compás lo lleva la distancia andada, así los pies no patinan
final class BoxerSteps extends AbstractModifier {
    // Bloques por cada ciclo de los dos pies, y lo que va retrasado el segundo pie (radianes)
    private static final float CYCLE = 0.95f;
    private static final float LAG = 2.0f;
    private static final float REACH = (float) Math.toRadians(17);
    private static final float SIDE = (float) Math.toRadians(12);
    private static final float KNEE = (float) Math.toRadians(34);

    private final AbstractClientPlayer player;
    private final BooleanSupplier enabled;
    private final Pace pace = new Pace();
    private float amount;
    private float amountOld;
    private float phase;
    private float phaseOld;
    // Hacia dónde anda respecto al cuerpo (-1 a 1): delante y a la izquierda
    private float ahead;
    private float left;

    BoxerSteps(AbstractClientPlayer player, BooleanSupplier enabled) {
        this.player = player;
        this.enabled = enabled;
    }

    @Override
    public void tick() {
        super.tick();
        amountOld = amount;
        phaseOld = phase;
        double speed = pace.step(player);
        boolean walking = enabled.getAsBoolean() && player.onGround() && speed > 0.012;
        amount += ((walking ? 1.0f : 0.0f) - amount) * 0.4f;
        if (walking) {
            double yaw = Math.toRadians(player.yBodyRot);
            double f = (-Math.sin(yaw) * pace.dx() + Math.cos(yaw) * pace.dz()) / speed;
            double l = (Math.cos(yaw) * pace.dx() + Math.sin(yaw) * pace.dz()) / speed;
            ahead += ((float) f - ahead) * 0.5f;
            left += ((float) l - left) * 0.5f;
            phase += (float) (Math.min(speed, 0.25) * Mth.TWO_PI / CYCLE);
        }
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
        float w = Mth.lerp(tickDelta, amountOld, amount);
        if (w <= 0.01f) {
            return value;
        }
        float t = Mth.lerp(tickDelta, phaseOld, phase);
        switch (modelName) {
            case "leftLeg", "rightLeg" -> {
                // (sale primero el pie del lado hacia el que se va; el izquierdo, que va delante, al avanzar)
                boolean leads = "leftLeg".equals(modelName) == (Math.abs(ahead) > Math.abs(left) ? ahead > 0.0f : left > 0.0f);
                float at = leads ? t : t - LAG;
                float swing = Mth.sin(at);
                float lift = Math.max(0.0f, Mth.cos(at));
                if (type == TransformType.ROTATION) {
                    return value.add(new Vec3f((-REACH * ahead * swing - KNEE * 0.4f * lift) * w, 0.0f, -SIDE * left * swing * w));
                }
                return type == TransformType.BEND ? value.add(new Vec3f(0.0f, KNEE * lift * w, 0.0f)) : value;
            }
            case "body" -> {
                if (type == TransformType.ROTATION) {
                    return value.add(new Vec3f(-0.05f * ahead * w, 0.05f * Mth.sin(t) * w, -0.05f * left * w));
                }
                return type == TransformType.POSITION ? value.add(new Vec3f(0.0f, 0.03f * (Math.abs(Mth.sin(t)) - 0.5f) * w, 0.0f)) : value;
            }
            default -> {
                return value;
            }
        }
    }
}
