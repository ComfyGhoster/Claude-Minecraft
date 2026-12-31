package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.*;
import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.AirMoves.*;
import static com.comfyghoster.comfyscombat.client.GuardClient.*;
import static com.comfyghoster.comfyscombat.client.FistInput.*;
import static com.comfyghoster.comfyscombat.client.ImpactPredictor.*;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// Los pasos de cada golpe (parte de FistController): el paso hacia delante (o hacia el enemigo fijado), la estocada al correr y
// girar hacia el objetivo fijado
final class StrikeSteps {
    private StrikeSteps() {
    }

    // El paso de los golpes que avanzan (Footwork): nunca más cerca de este hueco entre tu cuerpo y el del enemigo (bloques)
    static final double STEP_MIN_GAP = 0.6;
    // Con un enemigo fijado, lo máximo que gira el personaje hacia él en cada tick mientras golpea
    static final float MAX_TURN_PER_TICK = 20.0f;
    // La patada en picado tras el doble salto: velocidad hacia delante y hacia abajo (bloques por tick)
    // La estocada al correr: velocidad inicial del empujón (bloques por tick) y lo que se frena cada tick
    static final double RUN_LUNGE_SPEED = 0.24;
    static final double RUN_LUNGE_DECAY = 0.9;
    static double runLungeSpeed;
    static Vec3 runLungeDir = Vec3.ZERO;
    // El paso del golpe que llevas (Footwork): hacia dónde, cuánto, en qué tick del golpe llega el pie y en cuántos ticks
    static double stepDirX;
    static double stepDirZ;
    static double stepDistance;
    static int stepImpact;
    static int stepTicks;

    // El paso del golpe (los que avanzan, ver Footwork): hacia el enemigo apuntado (o hacia donde miras) y nunca hasta meterse
    // dentro de él. Solo desde el suelo
    static void planStep(LocalPlayer player, Strike strike, LivingEntity aim) {
        stepDistance = 0.0;
        // (el barrido con dash avanza lo suyo: es un dash, no un paso)
        // (la estocada al correr no da paso: su empuje es el de runLunge)
        double distance = runLungeSpeed > 0.0 ? 0.0 : strike == Strike.DASH_SLASH ? Config.DASH_SLASH_DISTANCE.get()
                : Footwork.advanceOf(strike) * Config.STRIKE_STEP.get();
        if (distance <= 0.0 || !player.onGround()) {
            return;
        }
        Vec3 look = player.getLookAngle();
        Vec3 direction = new Vec3(look.x, 0.0, look.z);
        if (aim != null) {
            Vec3 toAim = new Vec3(aim.getX() - player.getX(), 0.0, aim.getZ() - player.getZ());
            double gap = toAim.length() - aim.getBbWidth() / 2.0 - player.getBbWidth() / 2.0;
            distance = Math.min(distance, Math.max(0.0, gap - STEP_MIN_GAP));
            if (toAim.lengthSqr() > 1.0E-4) {
                direction = toAim;
            }
        }
        if (distance < 0.05 || direction.lengthSqr() < 1.0E-4) {
            return;
        }
        direction = direction.normalize();
        stepDirX = direction.x;
        stepDirZ = direction.z;
        stepDistance = distance;
        stepImpact = strike.impactTick(0);
        stepTicks = Footwork.stepTicks(strike);
    }

    // El empujón de la estocada al correr: un desplazamiento mínimo que se va frenando poco a poco hasta que acaba el golpe
    static void runLunge(LocalPlayer player, Strike strike, long elapsed) {
        if (runLungeSpeed <= 0.0) {
            return;
        }
        boolean runStrike = (combo == Combo.SWORD_RUN.id && strike == Strike.LUNGE_STAB)
                || (combo == Combo.SWORD_RUN_CUT.id && strike == Strike.RUNNING_CUT);
        if (!runStrike || elapsed >= strike.length || player.horizontalCollision
                || !player.onGround()) {
            runLungeSpeed = 0.0;
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(runLungeDir.x * runLungeSpeed, motion.y, runLungeDir.z * runLungeSpeed);
        runLungeSpeed *= RUN_LUNGE_DECAY;
    }

    // Cada tick del golpe: en los últimos ticks antes del impacto, el personaje avanza (más al principio y menos al final) y,
    // en el impacto, se planta en seco. La velocidad que se pone aquí mueve al personaje en el tick siguiente
    static void stepForward(LocalPlayer player, long elapsed) {
        if (stepDistance <= 0.0) {
            return;
        }
        long k = elapsed - (stepImpact - stepTicks);
        Vec3 motion = player.getDeltaMovement();
        if (k < 0) {
            return;
        }
        if (k >= stepTicks || !player.onGround()) {
            // El pie se planta: se acaba el impulso del paso
            player.setDeltaMovement(motion.x * 0.2, motion.y, motion.z * 0.2);
            stepDistance = 0.0;
            return;
        }
        // Reparto del paso entre sus ticks: n, n-1, ..., 1 partes
        double weight = (stepTicks - k) / (stepTicks * (stepTicks + 1) / 2.0);
        double distance = stepDistance * weight;
        player.setDeltaMovement(stepDirX * distance, motion.y, stepDirZ * distance);
    }

    // El enemigo fijado o, si no hay ninguno, el mejor que haya delante (monstruos y jugadores primero)
    static LivingEntity strikeTarget(LocalPlayer player) {
        LivingEntity locked = LockOn.target();
        if (locked != null) {
            return locked;
        }
        java.util.List<LivingEntity> found = findInFront(player);
        for (LivingEntity candidate : found) {
            if (candidate instanceof Enemy || candidate instanceof Player) {
                return candidate;
            }
        }
        return found.isEmpty() ? null : found.get(0);
    }

    // Con un enemigo fijado, mientras dura el golpe el personaje se va girando hacia él (a lo sumo unos grados por tick), para
    // que el golpe llegue aunque no estuvieras mirándole del todo
    static void turnToLocked(LocalPlayer player) {
        LivingEntity locked = LockOn.target();
        if (locked == null || !Config.LOCK_TURN.get()) {
            return;
        }
        double dx = locked.getX() - player.getX();
        double dz = locked.getZ() - player.getZ();
        if (dx * dx + dz * dz < 0.25) {
            return;
        }
        float wanted = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        float diff = Mth.wrapDegrees(wanted - player.getYRot());
        if (Math.abs(diff) < 2.0f) {
            return;
        }
        player.setYRot(player.getYRot() + Mth.clamp(diff, -MAX_TURN_PER_TICK, MAX_TURN_PER_TICK));
        player.setYHeadRot(player.getYRot());
    }
}
