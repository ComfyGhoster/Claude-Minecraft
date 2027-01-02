package com.comfyghoster.comfysmovements.client;

import org.joml.Vector3f;

import com.comfyghoster.comfyscore.api.client.WorldWater;
import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

// EL AGUA CONTRA EL CUERPO: cuánto cambia la corriente o una ola los impulsos (dash y esquive), cuánto cuesta nadar ahora mismo (se ve en las brazadas de
// Comfy's Animations) y el bandazo de la cámara cuando arrastra
final class WaterPush {
    // Lo que cambia un impulso por cada bloque por tick de corriente, y sus límites
    private static final double PER_SPEED = 5.0;
    private static final double SLOWEST = 0.5;
    private static final double FASTEST = 1.4;
    // Con esta corriente en contra, nadar cuesta lo máximo
    private static final float HARDEST = 0.05f;

    // El bandazo: hacia dónde lo lleva, respecto a la vista (de lado y de frente), suavizado
    private static float side;
    private static float sideO;
    private static float ahead;
    private static float aheadO;
    // EL VAIVÉN DE NADAR, siempre que se está en el agua: cuánto está dentro (0 a 1), cuánto avanza, hacia qué lado se inclina al girar o ir de lado, y el ritmo
    private static float inside;
    private static float insideO;
    private static float going;
    private static float goingO;
    private static float bank;
    private static float bankO;
    private static float rhythm;
    private static float rhythmO;

    private WaterPush() {
    }

    // Por cuánto se multiplica un impulso en esa dirección: a favor del agua llega más lejos; en contra, se queda corto
    static double factor(LocalPlayer player, Vec3 direction) {
        if (!player.isInWater() || direction.lengthSqr() < 1.0e-6) {
            return 1.0;
        }
        Vector3f water = WorldWater.pushing(player, new Vector3f());
        Vec3 to = direction.normalize();
        double along = water.x * to.x + water.y * to.y + water.z * to.z;
        double factor = Mth.clamp(1.0 + along * PER_SPEED, SLOWEST, FASTEST);
        // (y hacia arriba, la presión)
        return to.y > 0.0 ? factor * Mth.lerp(to.y, 1.0, SwimController.riseLeft(player)) : factor;
    }

    // Cuánto le cuesta nadar (0 = nada, 1 = lo máximo): contra la corriente, o subiendo desde lo hondo
    static float effort(AbstractClientPlayer player) {
        if (!player.isInWater()) {
            return 0.0f;
        }
        Vector3f water = WorldWater.pushing(player, new Vector3f());
        Vec3 moved = new Vec3(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo);
        Vec3 stroke;
        if (player instanceof LocalPlayer local) {
            Vec3 keys = new Vec3(local.input.leftImpulse, 0.0, local.input.forwardImpulse);
            stroke = keys.lengthSqr() < 1.0e-3 ? Vec3.ZERO : keys.normalize().yRot(-player.getYRot() * Mth.DEG_TO_RAD);
        } else {
            // (de los demás solo se ve lo que avanzan: se les quita lo que los lleva el agua)
            Vec3 own = new Vec3(moved.x - water.x, 0.0, moved.z - water.z);
            stroke = own.lengthSqr() < 4.0e-4 ? Vec3.ZERO : own.normalize();
        }
        float against = Mth.clamp((float) -(water.x * stroke.x + water.z * stroke.z) / HARDEST, 0.0f, 1.0f);
        float rising = moved.y > 0.01 && Config.WATER_PRESSURE.get() > 0.0 ? (float) ((1.0 - SwimController.riseLeft(player)) / Config.WATER_PRESSURE.get()) : 0.0f;
        return Math.max(against, rising);
    }

    static void tick(LocalPlayer player) {
        sideO = side;
        aheadO = ahead;
        insideO = inside;
        goingO = going;
        bankO = bank;
        rhythmO = rhythm;
        boolean swims = player.isInWater() && !player.onGround() && !player.isPassenger() && !player.getAbilities().flying && SwimAnimator.isDeepEnough(player);
        float speed = swims ? (float) player.position().subtract(player.xo, player.yo, player.zo).length() : 0.0f;
        // (un teletransporte no cuenta)
        float pace = speed > 1.5f ? 0.0f : Mth.clamp(speed / 0.25f, 0.0f, 1.2f);
        inside += ((swims ? 1.0f : 0.0f) - inside) * 0.15f;
        going += (pace - going) * 0.15f;
        float turn = Mth.clamp(Mth.wrapDegrees(player.getYRot() - player.yRotO), -12.0f, 12.0f) / 12.0f;
        bank += ((swims ? Mth.clamp(turn * 1.2f - player.input.leftImpulse * 0.7f, -1.0f, 1.0f) : 0.0f) - bank) * 0.12f;
        // (despacio aunque se nade deprisa: a cada brazada se sentía como un temblor)
        rhythm += 0.07f + 0.075f * going;
        float toSide = 0.0f;
        float toAhead = 0.0f;
        if (player.isInWater()) {
            Vector3f water = WorldWater.pushing(player, new Vector3f());
            float rough = WorldWater.rough(water);
            if (rough > 0.0f) {
                float yaw = player.getYRot() * Mth.DEG_TO_RAD;
                float length = Math.max(1.0e-4f, water.length());
                toSide = rough * (-water.x * Mth.cos(yaw) - water.z * Mth.sin(yaw)) / length;
                toAhead = rough * (-water.x * Mth.sin(yaw) + water.z * Mth.cos(yaw)) / length;
            }
        }
        side += (toSide - side) * 0.12f;
        ahead += (toAhead - ahead) * 0.12f;
    }

    static void camera(ViewportEvent.ComputeCameraAngles event, double time) {
        float partial = (float) event.getPartialTick();
        float s = Mth.lerp(partial, sideO, side);
        float a = Mth.lerp(partial, aheadO, ahead);
        float k = Config.WATER_CAMERA.get().floatValue();
        float in = Mth.lerp(partial, insideO, inside);
        if (k <= 0.0f || in < 0.005f) {
            return;
        }
        // Flotando, un mecerse lento; avanzando, un balanceo con cada brazada y un cabeceo al impulsarse; girando o de lado, la vista se inclina hacia allí
        float go = Mth.lerp(partial, goingO, going);
        float beat = Mth.lerp(partial, rhythmO, rhythm);
        float roll = (0.7f + 1.1f * go) * Mth.sin(beat) + 3.2f * Mth.lerp(partial, bankO, bank);
        float pitch = (0.45f + 0.45f * go) * Mth.sin(beat * 1.5f + 0.8f);
        float yaw = 0.5f * go * Mth.sin(beat + 1.2f);
        // Y las olas y las corrientes fuertes, un bandazo largo hacia donde llevan, y se mece con ellas (sin sacudidas: eso se leía como un fallo)
        float power = Mth.sqrt(s * s + a * a);
        roll += 9.0f * s + 3.0f * power * (float) Math.sin(time * 0.2);
        pitch += 5.0f * a + 2.0f * power * (float) Math.sin(time * 0.16 + 1.0);
        yaw += 1.4f * power * (float) Math.sin(time * 0.13 + 2.0);
        event.setRoll(event.getRoll() + roll * in * k);
        event.setPitch(event.getPitch() + pitch * in * k);
        event.setYaw(event.getYaw() + yaw * in * k);
    }
}
