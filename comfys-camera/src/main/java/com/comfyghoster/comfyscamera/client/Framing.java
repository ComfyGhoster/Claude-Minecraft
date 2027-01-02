package com.comfyghoster.comfyscamera.client;

import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

// ENCUADRES SEGÚN LA SITUACIÓN: la cámara al hombro cambia sola (y suave) según lo que hace el jugador:
//  - sobre una VALLA o un muro: algo más alta, más centrada y más lejos, para ver dónde pisas
//  - en una ESCALERA (o enredadera): más centrada, más alta y algo más lejos, para ver hacia arriba
//  - con ÉLITROS: centrada detrás, más lejos y alta, que se inclina con los giros y abre el campo de visión con la velocidad
//  - NADANDO POR LA SUPERFICIE: bastante más alta (tumbado, los ojos quedan a ras de agua), como al tensar el arco: se ve por encima del agua sin tener que
//    mirar abajo, que es lo que sumerge
//  - VOLANDO en creativo deprisa: centrada detrás y algo más lejos (despacio, para construir, se queda en el hombro)
//  - apuntando a un bloque MUY CERCA: se quita casi todo el hombro y se acerca, para que la mira y el bloque coincidan
//  - con un MAPA en la mano mirando abajo: se acerca por encima del hombro, centrada, para leerlo
// Prioridad cuando coinciden varias: apuntar (arco, ballesta, tridente: ShoulderCamera) > mirar abajo > cerca / mapa > movimiento
// Cada situación tiene un "peso" de 0 a 1 que sube y baja poco a poco; el resultado es una mezcla de todas
final class Framing {
    private static float fence;
    private static float ladder;
    private static float elytra;
    private static float flight;
    private static float near;
    private static float map;
    // Por la superficie del agua: nadando tumbado, y flotando
    private static float swim;
    private static float floating;
    // Nadando hacia atrás, también sumergido: viene hacia la cámara, y tumbado se salía de la pantalla
    private static float backstroke;
    // En una cueva (modo adaptativo): la cámara algo más cerca
    private static float cave;
    // Inclinación (grados) y campo de visión extra (multiplicador) con élitros, ya suavizados
    private static float roll;
    private static float fovBoost;
    private static float lastYaw = Float.NaN;

    // Mirando de cerca un bloque, y cuánto hace (segundos) que ya no; lo que se aguanta antes de alejarse
    private static boolean closing;
    private static float farFor;
    private static float CLOSE_HOLD = 0.5f;
    // Pruebas (DevGrassTest): como antes del arreglo
    private static boolean devPlants;

    static void devOld(boolean old) {
        devPlants = old;
        CLOSE_HOLD = old ? 0.0f : 0.5f;
    }

    // El resultado de este fotograma
    static float extraDistance;
    static float distanceScale = 1.0f;
    static float extraHeight;
    static float center;

    private Framing() {
    }

    static float roll() {
        return roll;
    }

    static float fovScale() {
        return 1.0f + fovBoost;
    }

    // Lo llama ShoulderCamera.position cada fotograma. "higher" = lo que ya manda por encima (apuntar o mirar abajo, 0 a 1)
    static void update(Entity entity, float pitch, float dt, float higher) {
        boolean living = entity instanceof LivingEntity;
        LivingEntity mob = living ? (LivingEntity) entity : null;
        float k = 1.0f - (float) Math.pow(0.004, dt);
        fence = approach(fence, Config.FENCE_CAMERA.get() && mob != null && onNarrow(entity) ? 1.0f : 0.0f, k);
        ladder = approach(ladder, Config.LADDER_CAMERA.get() && mob != null && mob.onClimbable() && !mob.onGround() ? 1.0f : 0.0f, k);
        elytra = approach(elytra, Config.ELYTRA_CAMERA.get() && mob != null && mob.isFallFlying() ? 1.0f : 0.0f, k * 0.6f);
        // (bloques por tick: volando normal va a ~0,5 y corriendo a ~1)
        float flying = Config.FLIGHT_CAMERA.get() && entity instanceof Player player && player.getAbilities().flying
                ? Mth.clamp(((float) entity.getDeltaMovement().length() - 0.25f) / 0.35f, 0.0f, 1.0f) : 0.0f;
        flight = approach(flight, flying, k * 0.6f);
        near = approach(near, Config.PROXIMITY_CAMERA.get() && closeUp(entity, dt) ? 1.0f : 0.0f, k);
        cave = approach(cave, Config.ADAPTIVE_CAMERA.get() && AdaptiveCamera.inCave ? 1.0f : 0.0f, k * 0.25f);
        map = approach(map, Config.MAP_CAMERA.get() && mob != null && holdsMap(mob) && pitch > 25.0f ? 1.0f : 0.0f, k);

        boolean surface = Config.SWIM_CAMERA.get() && mob != null && mob.isInWater() && !mob.isUnderWater();
        swim = approach(swim, surface && mob.isSwimming() ? 1.0f : 0.0f, k * 0.7f);
        floating = approach(floating, surface && !mob.isSwimming() && !mob.onGround() ? 1.0f : 0.0f, k * 0.7f);

        boolean back = Config.SWIM_CAMERA.get() && entity instanceof net.minecraft.client.player.LocalPlayer me && me.isInWater() && !me.onGround() && !me.isSwimming()
                && !me.getAbilities().flying && me.input.forwardImpulse < -0.1f;
        backstroke = approach(backstroke, back ? 1.0f : 0.0f, k * 0.6f);

        // Por prioridad: lo de arriba aplasta a lo de abajo
        float free = 1.0f - higher;
        float closeUp = Math.max(near, map) * free;
        float movement = free * (1.0f - closeUp);
        float f = fence * movement;
        float l = ladder * movement;
        float e = elytra * movement;
        float c = flight * movement;

        extraDistance = (0.5f * swim + 2.0f * backstroke) * free + 0.6f * f + 0.8f * l + 1.6f * e + 0.9f * c;
        extraHeight = 0.5f * f + 0.4f * l + 0.4f * e + 0.3f * c + 0.1f * map * free + (1.25f * swim + 0.25f * floating + 0.45f * backstroke) * free;
        distanceScale = (1.0f - 0.25f * near * free - 0.45f * map * free) * (1.0f - 0.2f * cave);
        center = Math.max(Math.max(Math.max(0.6f * f, Math.max(0.7f * swim, 0.5f * backstroke) * free), l), Math.max(Math.max(e, c), Math.max(0.75f * near * free, map * free)));

        // Élitros: se inclina con el giro (lo rápido que cambia el rumbo) y abre el campo de visión con la velocidad
        float yaw = entity.getYRot();
        float turn = Float.isNaN(lastYaw) || dt <= 0.0f ? 0.0f : Mth.wrapDegrees(yaw - lastYaw) / dt;
        lastYaw = yaw;
        float wantRoll = Mth.clamp(turn * 0.08f, -18.0f, 18.0f) * e;
        roll += (wantRoll - roll) * (1.0f - (float) Math.pow(0.02, dt));
        float speed = (float) entity.getDeltaMovement().length();
        float wantFov = Mth.clamp((speed - 0.5f) * 0.12f, 0.0f, 0.15f) * e;
        fovBoost += (wantFov - fovBoost) * (1.0f - (float) Math.pow(0.05, dt));
    }

    private static float approach(float now, float target, float k) {
        return now + (target - now) * k;
    }

    // ¿De pie sobre algo estrecho y alto (valla, muro, panel)? La misma idea que el equilibrio de Comfy's Movements
    private static boolean onNarrow(Entity entity) {
        if (!entity.onGround()) {
            return false;
        }
        Level level = entity.level();
        BlockPos pos = BlockPos.containing(entity.getX(), entity.getY() - 0.05, entity.getZ());
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty() || shape.bounds().maxY < 0.9) {
            BlockPos lower = pos.below();
            VoxelShape tall = level.getBlockState(lower).getCollisionShape(level, lower);
            if (tall.isEmpty() || tall.bounds().maxY <= 1.0) {
                return false;
            }
            shape = tall;
        }
        return Math.min(shape.bounds().getXsize(), shape.bounds().getZsize()) <= 0.55;
    }

    // ¿Mira de cerca un bloque? Al acercarse y centrarse, la cámara cambia lo que tiene en la mira: si con eso dejaba de apuntar al bloque, volvía
    // atrás, lo apuntaba otra vez, se acercaba... y TEMBLABA sin parar (sobre todo con la hierba, que es fina y se cuela en la mira). Por eso:
    // las plantas y demás bloques que se atraviesan no cuentan, y una vez cerca hace falta alejarse un poco más y que dure un momento
    private static boolean closeUp(Entity entity, float dt) {
        if (closeBlock(entity, closing ? 2.6 : 2.0)) {
            closing = true;
            farFor = 0.0f;
        } else if (closing && (farFor += dt) > CLOSE_HOLD) {
            closing = false;
        }
        return closing;
    }

    private static boolean closeBlock(Entity entity, double distance) {
        HitResult hit = Minecraft.getInstance().hitResult;
        if (!(hit instanceof BlockHitResult block) || block.getType() != HitResult.Type.BLOCK
                || block.getLocation().distanceToSqr(entity.getEyePosition()) >= distance * distance) {
            return false;
        }
        return devPlants || !entity.level().getBlockState(block.getBlockPos()).getCollisionShape(entity.level(), block.getBlockPos()).isEmpty();
    }

    private static boolean holdsMap(LivingEntity mob) {
        for (ItemStack stack : new ItemStack[] { mob.getMainHandItem(), mob.getOffhandItem() }) {
            if (stack.getItem() instanceof MapItem) {
                return true;
            }
        }
        return false;
    }

    static void reset() {
        backstroke = 0.0f;
        fence = ladder = elytra = flight = near = map = cave = roll = fovBoost = 0.0f;
        closing = false;
        lastYaw = Float.NaN;
        extraDistance = extraHeight = center = 0.0f;
        distanceScale = 1.0f;
    }
}
