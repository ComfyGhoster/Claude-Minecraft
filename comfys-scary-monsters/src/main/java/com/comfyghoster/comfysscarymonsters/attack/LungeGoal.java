package com.comfyghoster.comfysscarymonsters.attack;

import java.util.EnumSet;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;
import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Tarea de IA: abalanzarse. Un zombi a 3-5 bloques de ti (lungeMinDistance y lungeRange), cuando NO lo estás mirando (o acaba de aparecer por una
// esquina) y con el camino despejado, se agacha un instante chillando y SE LANZA en línea recta, muy rápido (sin gravedad
// mientras vuela). NO TE SIGUE: va al punto donde estabas cuando empezó el chillido, así que moviéndote a tiempo se esquiva.
// Solo los zombis GRANDES (los bebé no). Cuantos más zombis hay alrededor, menos probable es que salte (lungeHordeDecay, hasta un
// mínimo lungeHordeChance). Al alcanzarte:
// - si estás esquivando con Comfy's Movements (E) → te atraviesa y pasa de largo (y si es a tiempo, esquive perfecto)
// - si le pones el escudo delante → rebota y se tambalea
// - si te puede agarrar → se te sube encima de la cabeza (GrabManager) hasta que te sueltes
// - si no (otro ya te tiene agarrado, es un bebé...) → solo te golpea
// Si choca contra una pared, se queda aturdido. Bloquea moverse y mirar, así que mientras dura no hace su ataque normal
public class LungeGoal extends Goal {
    private enum Phase { WINDUP, FLIGHT, GRAB, RECOVER }

    // Agacharse antes de lanzarse (0,4 s): el chillido es el aviso para esquivar
    public static final int WINDUP_TICKS = 8;
    // Lo que se pasa de largo del punto al que se lanza antes de caer (no te sigue: va a un sitio fijo)
    private static final int RECOVER_TICKS = 16;
    private static final int STUN_TICKS = 30;
    private static final int WALL_STUN_TICKS = 40;
    private static final double MAX_HEIGHT_DIFF = 3.0;
    // "Acaba de aparecer": te ve ahora pero no te veía hace menos de esto
    private static final int APPEAR_TICKS = 10;
    // Tras comprobar (salga o no la tirada), espera esto antes de volver a probar
    private static final int RETRY_TICKS = 30;
    // Cono de visión del jugador: dentro de ~60° = "lo estás mirando"
    private static final double LOOK_DOT = 0.5;
    // Margen alrededor de tu caja para que el zombi "te alcance"
    private static final double HIT_MARGIN = 0.3;

    private final Mob mob;
    private Player prey;
    private Phase phase;
    private int ticks;
    private int recoverTicks;
    private boolean finished;
    private boolean flying;
    private Vec3 leapDir = Vec3.ZERO;
    // El sitio al que se lanza: donde estabas cuando empezó el chillido. Se fija ahí y no te sigue (si te mueves, falla)
    private Vec3 lockedTarget = Vec3.ZERO;
    private double speed;
    private double startDist;
    private int maxFlightTicks;
    private Vec3 startPos = Vec3.ZERO;
    private Vec3 lastPos = Vec3.ZERO;
    private long nextAllowed;
    private long lastNoSight = -1000L;

    public LungeGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        // Los zombis bebé NO se lanzan: la zambullida es solo de los grandes
        if (!Config.LUNGE_ENABLED.get() || mob.isBaby() || !(mob.getTarget() instanceof Player player) || !player.isAlive()
                || player.isCreative() || player.isSpectator() || player.isPassenger()) {
            return false;
        }
        long now = mob.level().getGameTime();
        if (!mob.getSensing().hasLineOfSight(player)) {
            lastNoSight = now;
            return false;
        }
        if (now < nextAllowed || mob.getPose() == Pose.SWIMMING || mob.isPassenger() || !mob.onGround() || mob.isInWater()) {
            return false;
        }
        double dist = mob.distanceTo(player);
        if (dist < Config.LUNGE_MIN_DISTANCE.get() || dist > Config.LUNGE_MAX_DISTANCE.get()
                || Math.abs(player.getY() - mob.getY()) > MAX_HEIGHT_DIFF || GrabManager.isGrabbed(player)) {
            return false;
        }
        boolean unseen = !isLookedAtBy(player);
        boolean appeared = now - lastNoSight <= APPEAR_TICKS;
        if (!unseen && !appeared) {
            return false;
        }
        nextAllowed = now + RETRY_TICKS;
        if (!clearPath(player)) {
            return false;
        }
        // Con más zombis alrededor salta menos, y cuantos más haya, menos: que te agarre uno con todos los demás encima es una
        // muerte casi segura
        return mob.getRandom().nextDouble() < lungeChance(zombiesAround(player));
    }

    // La probabilidad de lanzarse con "count" zombis cerca (contando a este). Hasta lungeHordeSize-1 zombis (2 por defecto) vale
    // lungeChance. Desde ahí se multiplica por lungeHordeDecay por cada zombi de más, sin bajar de lungeHordeChance:
    // con 3 zombis x0,55, con 4 x0,30, con 5 x0,17... hasta el mínimo
    private static double lungeChance(int count) {
        double base = Config.LUNGE_CHANCE.get();
        int extra = count - (Config.LUNGE_HORDE_SIZE.get() - 1);
        if (extra <= 0) {
            return base;
        }
        double chance = base * Math.pow(Config.LUNGE_HORDE_DECAY.get(), extra);
        return Math.min(base, Math.max(chance, Config.LUNGE_HORDE_CHANCE.get()));
    }

    // Cuántos zombis vivos hay junto a ti (los bebés también cuentan: aunque no se lancen, también se te echan encima)
    private int zombiesAround(Player player) {
        double radius = Config.LUNGE_HORDE_RADIUS.get();
        return mob.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(radius),
                other -> other.isAlive() && Config.isScaryZombie(other.getType()) && other.distanceToSqr(player) <= radius * radius).size();
    }

    // ¿El jugador está mirando hacia el zombi?
    private boolean isLookedAtBy(Player player) {
        Vec3 look = player.getViewVector(1.0F);
        Vec3 toMob = mob.getEyePosition().subtract(player.getEyePosition()).normalize();
        return look.dot(toMob) > LOOK_DOT;
    }

    // ¿Nada sólido entre el zombi y tú (a la altura de las piernas y del pecho)? Si no, se estamparía
    private boolean clearPath(Player player) {
        for (double height : new double[] { 0.5, 1.3 }) {
            Vec3 from = mob.position().add(0.0, height, 0.0);
            Vec3 to = player.position().add(0.0, height, 0.0);
            if (mob.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).getType() != HitResult.Type.MISS) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        // Si la presa muere en mitad del salto, se acaba (salvo que ya esté recuperándose, que termina su pausa)
        return !finished && mob.isAlive() && prey != null && (phase == Phase.RECOVER || prey.isAlive());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        prey = (Player) mob.getTarget();
        // Se fija el punto de destino ahora (un poco por encima de tus pies): da igual a dónde vayas después
        lockedTarget = prey.position().add(0.0, 0.4, 0.0);
        phase = Phase.WINDUP;
        ticks = 0;
        finished = false;
        freeze();
        MobAnimPayload.send(mob, MobAnim.LUNGE, WINDUP_TICKS + 30);
        mob.playSound(ModSounds.ZOMBIE_SCREECH.get(), 2.5F, 0.95F + mob.getRandom().nextFloat() * 0.1F);
    }

    @Override
    public void tick() {
        ticks++;
        switch (phase) {
            case WINDUP -> {
                mob.getLookControl().setLookAt(prey, 30.0F, 30.0F);
                freeze();
                if (ticks >= WINDUP_TICKS) {
                    leap();
                }
            }
            case FLIGHT -> fly();
            case GRAB -> {
                // Mientras te tiene agarrado, va montado en ti. Si te sueltas (o te lo quitan), queda aturdido
                if (!GrabManager.isGrabbing(mob)) {
                    recover(STUN_TICKS, false);
                }
            }
            case RECOVER -> {
                freeze();
                if (--recoverTicks <= 0) {
                    finished = true;
                }
            }
        }
    }

    @Override
    public void stop() {
        endFlight();
        if (GrabManager.isGrabbing(mob)) {
            GrabManager.releaseZombie(mob);
        }
        long now = mob.level().getGameTime();
        nextAllowed = Math.max(nextAllowed, now + Config.LUNGE_COOLDOWN_SECONDS.get() * 20L);
        prey = null;
        finished = false;
    }

    // ---- Vuelo

    private void leap() {
        speed = Config.LUNGE_SPEED.get();
        startPos = mob.position();
        lastPos = startPos;
        startDist = startPos.distanceTo(lockedTarget);
        maxFlightTicks = Mth.ceil((startDist + Config.LUNGE_OVERSHOOT.get()) / speed) + 3;
        aim();
        // Sin gravedad mientras vuela: va recto, como un proyectil
        FlightGravity.off(mob);
        flying = true;
        mob.setDeltaMovement(leapDir.scale(speed));
        mob.hasImpulse = true;
        phase = Phase.FLIGHT;
        ticks = 0;
    }

    // Apunta al punto fijado al empezar (nunca a donde estás ahora)
    private void aim() {
        Vec3 diff = lockedTarget.subtract(mob.position());
        leapDir = diff.lengthSqr() < 1.0E-4 ? Vec3.ZERO : diff.normalize();
    }

    private void fly() {
        Vec3 now = mob.position();
        // ¿Te ha alcanzado entre el tick anterior y este? (a esta velocidad avanza más de un bloque por tick, así que se
        // mira todo el tramo recorrido, no solo dónde está ahora)
        if (reached(lastPos, now)) {
            contact();
            return;
        }
        if (ticks > 1 && mob.horizontalCollision) {
            hitWall();
            return;
        }
        if (ticks > maxFlightTicks || now.distanceTo(startPos) > startDist + Config.LUNGE_OVERSHOOT.get()) {
            // Llegó al punto (y un poco más) sin alcanzarte: cae
            endFlight();
            recover(RECOVER_TICKS, true);
            return;
        }
        // (Sin corregir el rumbo: va recto al punto fijado)
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
        mob.setDeltaMovement(leapDir.scale(speed));
        mob.hasImpulse = true;
        lastPos = now;
    }

    private boolean reached(Vec3 from, Vec3 to) {
        AABB target = prey.getBoundingBox().inflate(HIT_MARGIN);
        Vec3 a = from.add(0.0, mob.getBbHeight() * 0.5, 0.0);
        Vec3 b = to.add(0.0, mob.getBbHeight() * 0.5, 0.0);
        return target.contains(b) || target.clip(a, b).isPresent() || mob.getBoundingBox().intersects(target);
    }

    private void contact() {
        endFlight();
        if (prey instanceof ServerPlayer player && MovementsCompat.tryDodge(player)) {
            // ¡Esquivado! Te atraviesa y sigue volando un poco hasta caer
            mob.setDeltaMovement(leapDir.scale(speed * 0.6).add(0.0, 0.1, 0.0));
            mob.hasImpulse = true;
            recover(RECOVER_TICKS, true);
            return;
        }
        if (Config.SHIELD_BLOCKS_GRAB.get() && prey.isBlocking() && shieldFaces()) {
            // ¡Bloqueado! Rebota y se tambalea
            prey.level().playSound(null, prey.getX(), prey.getY(), prey.getZ(), SoundEvents.SHIELD_BLOCK, prey.getSoundSource(),
                    1.0F, 0.8F + mob.getRandom().nextFloat() * 0.4F);
            mob.setDeltaMovement(-leapDir.x * 0.5, 0.3, -leapDir.z * 0.5);
            mob.hasImpulse = true;
            MobAnimPayload.send(mob, MobAnim.STAGGER, GrabManager.STAGGER_TICKS);
            recover(STUN_TICKS, false);
            return;
        }
        if (prey instanceof ServerPlayer player && !mob.isBaby() && GrabManager.canGrab(player)) {
            mob.setDeltaMovement(Vec3.ZERO);
            GrabManager.start(player, mob);
            phase = Phase.GRAB;
            return;
        }
        mob.setDeltaMovement(leapDir.scale(0.2));
        // (con su zarpazo: sin él, el golpe llegaba sin animación)
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        mob.doHurtTarget(prey);
        recover(RECOVER_TICKS, true);
    }

    // Se estampa contra una pared: rebota un poco y se queda aturdido
    private void hitWall() {
        endFlight();
        mob.setDeltaMovement(-leapDir.x * 0.25, 0.15, -leapDir.z * 0.25);
        mob.hasImpulse = true;
        mob.playSound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.6F, 1.2F);
        MobAnimPayload.send(mob, MobAnim.STAGGER, GrabManager.STAGGER_TICKS);
        recover(WALL_STUN_TICKS, false);
    }

    // Le devuelve la gravedad
    private void endFlight() {
        if (flying) {
            FlightGravity.on(mob);
            flying = false;
        }
    }

    // ¿Tiene el escudo hacia el lado del zombi?
    private boolean shieldFaces() {
        Vec3 look = prey.getViewVector(1.0F);
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
        Vec3 toMob = new Vec3(mob.getX() - prey.getX(), 0.0, mob.getZ() - prey.getZ());
        if (flatLook.lengthSqr() < 1.0E-4 || toMob.lengthSqr() < 1.0E-4) {
            return true;
        }
        return flatLook.normalize().dot(toMob.normalize()) > 0.3;
    }

    private void recover(int duration, boolean endAnimation) {
        phase = Phase.RECOVER;
        recoverTicks = duration;
        if (endAnimation) {
            MobAnimPayload.send(mob, MobAnim.NONE, 0);
        }
    }

    // Quieto en el sitio (parar el camino no basta: el control de movimiento seguiría hacia su último destino)
    private void freeze() {
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
    }
}
