package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.SpinAction;
import com.comfyghoster.comfyscombat.TideRide;
import com.comfyghoster.comfyscombat.Weapons;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

// El AVANCE de la ola montada (ver TideRide): mientras dura, el jugador va recto hacia donde miraba al soltar, subiendo escalones de un bloque. Un muro la acaba
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
final class TideRideClient {
    // Bloques por tick
    private static final double SPEED = 0.46;
    private static final double GREAT_SPEED = 0.52;
    private static int left;
    private static boolean great;
    private static Vec3 way = Vec3.ZERO;

    private TideRideClient() {
    }

    static boolean isRiding() {
        return left > 0;
    }

    // ¿Suelta la carga en movimiento con el tridente? (andando o corriendo, con los pies en el suelo)
    static boolean wants(LocalPlayer player, boolean running) {
        return Config.TIDE_WAVE.get() && Weapons.isTridentWeapon(player.getMainHandItem()) && !player.isInWater()
                && (running || player.input.getMoveVector().lengthSquared() > 0.01f);
    }

    static SpinAction start(LocalPlayer player, boolean isGreat) {
        great = isGreat;
        left = TideRide.ticks(isGreat);
        double yaw = Math.toRadians(player.getYRot());
        way = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        return isGreat ? SpinAction.TIDE_GREAT_RIDE : SpinAction.TIDE_RIDE;
    }

    // Cada tick, antes de que se mueva el jugador
    static void tick(LocalPlayer player) {
        if (left <= 0) {
            return;
        }
        left--;
        if (!player.isAlive() || player.isPassenger() || player.isInWater() || !Weapons.isTridentWeapon(player.getMainHandItem())) {
            left = 0;
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        double up = motion.y;
        if (player.horizontalCollision && player.onGround()) {
            // Un escalón: la ola lo sube. Más alto que eso es un muro
            if (player.level().noCollision(player, player.getBoundingBox().move(way.x * 0.4, 1.1, way.z * 0.4))) {
                up = 0.42;
            } else {
                left = 0;
                return;
            }
        }
        // (los dos últimos ticks va frenando)
        double speed = (great ? GREAT_SPEED : SPEED) * (left < 2 ? 0.55 : 1.0);
        player.setDeltaMovement(way.x * speed, up, way.z * speed);
        player.resetFallDistance();
        if (left == 0) {
            player.setSprinting(false);
        }
    }

    // Encima de la ola no se anda ni se salta
    @SubscribeEvent
    static void onInput(MovementInputUpdateEvent event) {
        if (left > 0) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        left = 0;
    }
}
