package com.comfyghoster.comfysscarymonsters.attack;

import java.util.EnumSet;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.mixin.CreeperAccessor;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Tarea de IA: el creeper se abalanza (versión de LungeGoal, el salto de los zombis, para creepers).
// A veces (creeperLungeChance), cuando te ve a 4-9 bloques (el creeper normal enciende la mecha a 3) con el camino despejado,
// ENCIENDE LA MECHA DE LEJOS: se queda un momento sisando y SE LANZA en línea recta hacia donde estabas cuando empezó a sisar
// (no te sigue: moviéndote a tiempo, o esquivando con Comfy's Movements, la explosión te pilla lejos).
// La mecha está calculada para que explote justo al llegar: dura "tiempo de sisear + tiempo de vuelo" (CreeperAccessor cambia
// maxSwell, que vale 30 ticks en el creeper normal). Si te alcanza antes, o se estampa contra una pared, explota en ese instante.
// La explosión es la de siempre (mismo daño y radio): aquí solo se decide CUÁNDO y DÓNDE
public class CreeperLungeGoal extends Goal {
    private enum Phase { WINDUP, FLIGHT }

    // Tiempo sisando antes de lanzarse (0,6 s): es el aviso para apartarse
    private static final int WINDUP_TICKS = 12;
    // Se para a esta distancia de tu cuerpo y explota (el radio de la explosión es 3: te alcanza de lleno)
    private static final double BLAST_DISTANCE = 1.2;
    private static final double MAX_HEIGHT_DIFF = 2.0;
    // Tras comprobar (salga o no la tirada), espera esto antes de volver a probar
    private static final int RETRY_TICKS = 40;

    // Dato guardado en el creeper mientras se abalanza: su mecha normal
    static final String TAG_FUSE = ComfysScaryMonsters.MODID + ":Fuse";

    private final Creeper creeper;
    private Player prey;
    private Phase phase;
    private int ticks;
    private boolean finished;
    private boolean flying;
    private int oldMaxSwell = -1;
    private Vec3 leapDir = Vec3.ZERO;
    // Adonde se lanza: tu posición cuando empezó a sisar (no te sigue)
    private Vec3 lockedTarget = Vec3.ZERO;
    private Vec3 startPos = Vec3.ZERO;
    private double travel;
    private double speed;
    private int flightTicks;
    private long nextAllowed;

    public CreeperLungeGoal(Creeper creeper) {
        this.creeper = creeper;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        if (!Config.CREEPER_LUNGE.get() || !(creeper.getTarget() instanceof Player player) || !player.isAlive()
                || player.isCreative() || player.isSpectator() || GrabManager.isGrabbed(player)) {
            return false;
        }
        long now = creeper.level().getGameTime();
        if (now < nextAllowed || creeper.getSwellDir() > 0 || creeper.isIgnited() || creeper.getPose() == Pose.SWIMMING
                || creeper.isPassenger() || !creeper.onGround() || creeper.isInWater() || !creeper.getSensing().hasLineOfSight(player)) {
            return false;
        }
        double dist = creeper.distanceTo(player);
        if (dist < Config.CREEPER_LUNGE_MIN_DISTANCE.get() || dist > Config.CREEPER_LUNGE_MAX_DISTANCE.get()
                || Math.abs(player.getY() - creeper.getY()) > MAX_HEIGHT_DIFF) {
            return false;
        }
        nextAllowed = now + RETRY_TICKS;
        return clearPath(player) && creeper.getRandom().nextDouble() < Config.CREEPER_LUNGE_CHANCE.get();
    }

    // ¿Nada sólido entre el creeper y tú (a la altura de las piernas y del pecho)? Si no, se estamparía
    private boolean clearPath(Player player) {
        for (double height : new double[] { 0.4, 1.0 }) {
            Vec3 from = creeper.position().add(0.0, height, 0.0);
            Vec3 to = player.position().add(0.0, height, 0.0);
            if (creeper.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, creeper)).getType() != HitResult.Type.MISS) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        // Una vez lanzado sigue aunque tú mueras; sisando, si desapareces, se arrepiente (stop() apaga la mecha)
        return !finished && creeper.isAlive() && prey != null && (phase == Phase.FLIGHT || prey.isAlive());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        prey = (Player) creeper.getTarget();
        lockedTarget = prey.position().add(0.0, 0.5, 0.0);
        startPos = creeper.position();
        speed = Config.CREEPER_LUNGE_SPEED.get();
        // Recorre hasta quedar a BLAST_DISTANCE del punto fijado
        Vec3 from = startPos.add(0.0, 0.5, 0.0);
        travel = Math.max(0.0, from.distanceTo(lockedTarget) - BLAST_DISTANCE);
        flightTicks = Math.max(1, Mth.ceil(travel / speed));
        Vec3 diff = lockedTarget.subtract(from);
        leapDir = diff.lengthSqr() < 1.0E-4 ? Vec3.ZERO : diff.normalize();
        // La mecha: sisear + volar + 2 ticks de margen. Explota justo al llegar (o antes, si choca: ver tick)
        CreeperAccessor access = (CreeperAccessor) creeper;
        oldMaxSwell = access.comfysscarymonsters$getMaxSwell();
        // (Minecraft guarda la mecha: si el mundo se cierra en pleno salto, al volver se recupera la de antes, ver CreeperEvents)
        creeper.getPersistentData().putInt(TAG_FUSE, oldMaxSwell);
        access.comfysscarymonsters$setMaxSwell(WINDUP_TICKS + flightTicks + 2);
        phase = Phase.WINDUP;
        ticks = 0;
        finished = false;
        freeze();
        creeper.setSwellDir(1);
    }

    @Override
    public void tick() {
        ticks++;
        // La mecha sigue encendida todo el rato (el SwellGoal normal no puede apagarla: este goal tiene prioridad)
        creeper.setSwellDir(1);
        if (phase == Phase.WINDUP) {
            creeper.getLookControl().setLookAt(prey, 30.0F, 30.0F);
            freeze();
            if (ticks >= WINDUP_TICKS) {
                // Sin gravedad mientras vuela: va recto, como un proyectil
                FlightGravity.off(creeper);
                flying = true;
                phase = Phase.FLIGHT;
                ticks = 0;
                startPos = creeper.position();
                creeper.setDeltaMovement(leapDir.scale(speed));
                creeper.hasImpulse = true;
            }
            return;
        }
        // Vuelo: ¿ha llegado, te ha tocado, se ha estampado o se le acaba el tiempo? Entonces explota
        AABB body = prey.getBoundingBox().inflate(0.3);
        if (creeper.position().distanceTo(startPos) >= travel || creeper.getBoundingBox().intersects(body)
                || (ticks > 1 && creeper.horizontalCollision) || ticks > flightTicks + 2) {
            explode();
            return;
        }
        creeper.getMoveControl().setWantedPosition(creeper.getX(), creeper.getY(), creeper.getZ(), 0.0);
        creeper.setDeltaMovement(leapDir.scale(speed));
        creeper.hasImpulse = true;
    }

    // Explota ahora mismo (la explosión es la normal del creeper, con su radio y daño)
    private void explode() {
        finished = true;
        endFlight();
        ((CreeperAccessor) creeper).comfysscarymonsters$explodeNow();
    }

    @Override
    public void stop() {
        endFlight();
        if (creeper.isAlive() && oldMaxSwell > 0) {
            // No ha explotado (te perdió antes de lanzarse...): apaga la mecha y recupera la normal
            ((CreeperAccessor) creeper).comfysscarymonsters$setMaxSwell(oldMaxSwell);
            creeper.setSwellDir(-1);
        }
        creeper.getPersistentData().remove(TAG_FUSE);
        oldMaxSwell = -1;
        prey = null;
        finished = false;
        nextAllowed = Math.max(nextAllowed, creeper.level().getGameTime() + RETRY_TICKS);
    }

    // Le devuelve la gravedad
    private void endFlight() {
        if (flying) {
            FlightGravity.on(creeper);
            flying = false;
        }
    }

    // Quieto en el sitio (parar el camino no basta: el control de movimiento seguiría hacia su último destino)
    private void freeze() {
        creeper.getNavigation().stop();
        creeper.getMoveControl().setWantedPosition(creeper.getX(), creeper.getY(), creeper.getZ(), 0.0);
    }

    // ¿El creeper está ahora mismo en pleno vuelo? (lo usa CreeperRunGoal para la postura)
    public boolean isFlying() {
        return flying;
    }
}
