package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;

// El ARCO EN EL AIRE (2026-11-20): saltas, tensas el arco y te quedas flotando un momento (medio segundo por salto, airBowHangSeconds); al soltar la flecha, el disparo te empuja hacia atrás (más) y hacia arriba (menos), con una ráfaga
// de viento. Cuanto más tensado, más empujón. Como las flechas salen con la velocidad de quien dispara y estás casi quieto, el tiro
// es preciso. Se hace en tu cliente (el movimiento de tu jugador lo decide tu juego)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class AirBowController {
    // Mientras flota: lo más rápido que cae (bloques por tick) y cuánto frena el impulso hacia los lados (con 0,82 un salto
    // corriendo se quedaba 1,6 bloques más corto que sin el arco)
    private static final double HANG_FALL = -0.02;
    private static final double SIDE_KEEP = 0.95;

    // Ticks que le quedan para flotar en este salto
    private static int hangLeft;
    // Ticks desde que empezó la voltereta del disparo (0 = sin voltereta)
    private static int flipTicks;

    private AirBowController() {
    }

    // ¿Está en el aire de verdad? (no en el agua, ni volando en creativo, ni con élitros, ni subiendo una escalera, ni montado)
    private static boolean airborne(LocalPlayer player) {
        return !player.onGround() && !player.isInWater() && !player.isInLava() && !player.onClimbable() && !player.getAbilities().flying
                && !player.isFallFlying() && !player.isPassenger() && !player.isSleeping();
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.isPaused()) {
            return;
        }
        // La voltereta del disparo: si llega al suelo antes de acabar la vuelta, se suelta (con el muelle del mezclador) para caer de pie
        if (flipTicks > 0) {
            flipTicks++;
            if (player.onGround() && flipTicks > 4 || flipTicks > FistAnimations.AIR_BOW_FLIP_LENGTH) {
                if (flipTicks <= FistAnimations.AIR_BOW_FLIP_LENGTH) {
                    FistAnimator.stop(player);
                }
                flipTicks = 0;
            }
        }
        if (!airborne(player)) {
            // En el suelo (o en el agua, o en una escalera) se recupera el tiempo de flotar
            hangLeft = Mth.floor(Config.AIR_BOW_HANG_SECONDS.get() * 20.0);
            return;
        }
        boolean drawing = player.isUsingItem() && player.getUseItem().getItem() instanceof BowItem;
        if (!drawing || hangLeft <= 0 || !Config.AIR_BOW.get()) {
            return;
        }
        // SUBIENDO no se toca nada: se salta igual de alto y de lejos que sin el arco. Tampoco en un dash, un esquive, la bola o el trasero al suelo de
        // Movements: mandan ellos
        Vec3 motion = player.getDeltaMovement();
        if (motion.y > 0.0 || MovementsCompat.isDashing(player)) {
            return;
        }
        hangLeft--;
        // Flota: desde lo alto del salto casi no cae y va perdiendo el impulso hacia los lados
        player.setDeltaMovement(motion.x * SIDE_KEEP, Math.max(motion.y, HANG_FALL), motion.z * SIDE_KEEP);
        player.resetFallDistance();
    }

    // Al soltar la flecha (también salta en tu cliente): si estabas en el aire, el retroceso
    @SubscribeEvent
    static void onArrowLoose(ArrowLooseEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.getLevel().isClientSide() || event.getEntity() != mc.player || !Config.AIR_BOW.get() || !event.hasAmmo()) {
            return;
        }
        LocalPlayer player = mc.player;
        float power = BowItem.getPowerForTime(event.getCharge());
        if (power < 0.1f || !airborne(player)) {
            return;
        }
        // Hacia atrás de donde mira (en horizontal; si mira justo arriba o abajo, según hacia dónde está girado)
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0e-4) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            flat = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        }
        flat = flat.normalize();
        double strength = 0.4 + 0.6 * power;
        double back = Config.AIR_BOW_RECOIL_BACK.get() * strength;
        double up = Config.AIR_BOW_RECOIL_UP.get() * strength;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x * 0.3 - flat.x * back, Math.max(motion.y, 0.0) + up, motion.z * 0.3 - flat.z * back);
        player.resetFallDistance();
        // Ya no flota más en este salto
        hangLeft = 0;
        // El "impact frame" (negativo con líneas de velocidad y destello), solo en tu pantalla
        BowImpactFrame.trigger(power);
        // El retroceso le da la vuelta: voltereta hacia atrás (también la ven los demás: se avisa al servidor)
        if (Config.AIR_BOW_FLIP.get()) {
            FistAnimator.playAirBowFlip(player);
            flipTicks = 1;
            // (y que la vean los demás jugadores: el servidor se la reenvía)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new com.comfyghoster.comfyscombat.FistPayload(com.comfyghoster.comfyscombat.FistAction.AIR_BOW_FLIP.ordinal(), 0, 0, -1));
        }
        // La ráfaga de viento del disparo
        Vec3 at = player.position().add(0.0, 1.0, 0.0).add(flat.scale(0.6));
        player.level().addParticle(ParticleTypes.SMALL_GUST, at.x, at.y, at.z, 0.0, 0.0, 0.0);
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS,
                0.45f, 1.25f + player.getRandom().nextFloat() * 0.15f, false);
    }
}
