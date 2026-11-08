package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.FistTargets;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.ModEffects;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El combate a mano en tu ordenador (con la mano principal vacía):
// - clic izquierdo sin apuntar a un bloque (apuntando a un bloque se sigue picando a mano): golpe. El primero elige un
//   combo al azar (nunca el mismo dos veces seguidas); cada clic siguiente, dentro de la ventana de tiempo, lanza el
//   siguiente golpe del combo. Un clic que llega antes de que se pueda encadenar se guarda y sale en cuanto se puede
// - clic derecho mantenido en el suelo: guardia de boxeo, al instante (corta el combo si se estaba golpeando). No si se
//   apunta a algo con lo que se interactúa (puertas, cofres, aldeanos...) ni si las manos llevan algo que se usa con clic
//   derecho (escudo, comida, perlas...); con un monstruo delante, cubrirse va primero. En el aire, junto a una pared, el
//   clic derecho sigue siendo agarrarse de Comfy's Movements
// - vale con la mano vacía y con cualquier objeto que no sea un arma (Fists): no hace falta un hueco libre en la barra
// - esquivar (Comfy's Movements) o coger un arma corta el combo
// El servidor comprueba los tiempos y decide los golpes (ServerFists)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class FistController {
    // Ticks manteniendo el clic derecho antes de levantar la guardia (1 = en cuanto se pulsa)
    private static final int GUARD_DELAY_TICKS = 1;
    // Ticks en el aire que aguanta la guardia (un saltito no la baja)
    private static final int GUARD_AIR_TICKS = 5;
    // Velocidad al andar mientras se golpea (la patada casi te para) y pasito adelante con cada golpe
    private static final float STRIKE_WALK_SPEED = 0.5f;
    private static final float KICK_WALK_SPEED = 0.15f;
    private static final double LUNGE = 0.12;
    // Con un enemigo fijado, lo máximo que gira el personaje hacia él en cada tick mientras golpea
    private static final float MAX_TURN_PER_TICK = 20.0f;
    // Tras pulsar esquivar o dash: ticks que la guardia no vuelve sí o sí, y como mucho mientras dure la animación de
    // Comfy's Movements
    private static final int EVADE_MIN_TICKS = 3;
    private static final int EVADE_MAX_TICKS = 30;

    // Impulso de la patada voladora: hacia delante y hacia arriba (bloques por tick)
    private static final double DROPKICK_LEAP_FORWARD = 0.5;
    private static final double DROPKICK_LEAP_UP = 0.32;
    // Con la patada voladora apenas se controla la dirección (ya va lanzado)
    private static final float DROPKICK_STEER = 0.2f;

    // SPECIAL = martillazo o patada voladora (golpes sueltos, fuera de los combos)
    private enum State { IDLE, STRIKING, GUARDING, SPECIAL }

    private static State state = State.IDLE;
    private static long ticks;
    private static int combo;
    private static int step;
    private static long stepStartedAt;
    private static boolean queued;
    private static int lastCombo = -1;
    private static long recoveryUntil;
    private static int useHeldTicks;
    private static boolean guardAllowed;
    private static int airTicks;
    private static LocalPlayer lastPlayer;
    // ¿Se soltó el clic izquierdo desde el último golpe? Y si hemos desactivado los ataques de Better Combat
    private static boolean attackReleased = true;
    private static boolean betterCombatDisabled;
    // Cuándo se pulsó esquivar o dash por última vez y si aún manda su animación
    private static long evadedAt = Long.MIN_VALUE / 2;
    private static boolean evading;
    // Martillazo o patada voladora en curso, desde cuándo, y si queda martillazo en este salto
    private static Strike special = Strike.AIR_SMASH;
    private static long specialStartedAt;
    private static boolean airSmashReady = true;
    // Persecución en el aire (combos tras lanzar a un enemigo): a quién y hasta cuándo se aguanta arriba y se tira de uno hacia él
    private static int chaseTarget = -1;
    private static long chaseUntil;
    private static final double CHASE_MAX_RANGE = 7.0;
    private static final double CHASE_MAX_RISE = 0.32;
    private static final double CHASE_MAX_PULL = 0.12;
    private static final double CHASE_CLOSE_ENOUGH = 1.4;
    // Tipos de objeto que hacen algo propio con el clic derecho (ver hasRightClickUse)
    private static final Map<Class<?>, Boolean> USE_OVERRIDES = new HashMap<>();

    private FistController() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lastPlayer = null;
            state = State.IDLE;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        FistAnimator.tick();
        StanceAnimator.tick();
        // Al reaparecer el jugador es otro objeto: se empieza de cero
        if (player != lastPlayer) {
            lastPlayer = player;
            state = State.IDLE;
            lastCombo = -1;
            // La marca de Better Combat iba en el jugador anterior: se vuelve a poner en este
            betterCombatDisabled = false;
        }

        // Al soltar el clic izquierdo, el siguiente clic vuelve a poder golpear (mantenerlo solo cuenta el primer golpe)
        if (!mc.options.keyAttack.isDown()) {
            attackReleased = true;
        }
        updateBetterCombat(player);
        updateSprintTime(player);

        boolean useDown = mc.options.keyUse.isDown() && mc.screen == null;
        if (!useDown) {
            useHeldTicks = 0;
        } else {
            // Si se puede cubrir se decide al pulsar, según a qué se apunte en ese momento
            if (useHeldTicks == 0) {
                guardAllowed = aimAllowsGuard(mc, player);
            }
            useHeldTicks++;
        }
        airTicks = player.onGround() ? 0 : airTicks + 1;
        // fighting = puede dar golpes con lo que lleva (puños o espada); fists = además es a puñetazos (guardia, martillazo...)
        boolean fighting = canFight(player);
        boolean fists = fighting && currentKind(player) == Strike.Kind.FIST;
        // Esquivar o dash (Comfy's Movements): mandan sobre los golpes y la guardia hasta que termine su animación
        if (MovementsCompat.isEvadePressed()) {
            evadedAt = ticks;
        }
        long sinceEvade = ticks - evadedAt;
        evading = sinceEvade < EVADE_MIN_TICKS || (sinceEvade < EVADE_MAX_TICKS && MovementsCompat.isAnimating(player));
        // Al tocar el suelo vuelve a haber martillazo
        if (player.onGround()) {
            airSmashReady = true;
        }
        chaseInAir(mc, player);

        switch (state) {
            case SPECIAL -> {
                if (!fists || evading) {
                    cancel(player, evading);
                    break;
                }
                if (ticks - specialStartedAt >= special.length) {
                    state = State.IDLE;
                    if (special == Strike.DROPKICK) {
                        recoveryUntil = ticks + Strike.RECOVERY_TICKS;
                    }
                }
            }
            case STRIKING -> {
                // Cambiar de lo que se lleva (puños <-> espada) a mitad de combo lo corta
                if (!fighting || evading || Strike.kindOf(combo) != currentKind(player)) {
                    cancel(player, evading);
                    break;
                }
                // El clic derecho corta el combo en el acto y levanta la guardia
                if (wantsGuard(player, fists, useDown)) {
                    startGuard(player);
                    break;
                }
                Strike strike = Strike.of(combo, step);
                long elapsed = ticks - stepStartedAt;
                if (elapsed < strike.length) {
                    player.setSprinting(false);
                    if (strike == Strike.BACKFLIP_KICK) {
                        // (La voltereta no gira la cámara hacia el enemigo; el impulso hacia delante, sí va hacia él)
                        if (elapsed == BACKFLIP_FORWARD_TICK) {
                            backflipLunge(player);
                        }
                    } else {
                        turnToLocked(player);
                    }
                }
                boolean last = Strike.isLast(combo, step);
                if (queued && !last && elapsed >= strike.chainTick()) {
                    startStep(player, combo, step + 1);
                } else if (last && elapsed >= strike.length) {
                    state = State.IDLE;
                    recoveryUntil = ticks + Strike.RECOVERY_TICKS;
                } else if (!last && elapsed >= strike.length + Config.toTicks(Config.COMBO_WINDOW_SECONDS.get())) {
                    state = State.IDLE;
                }
            }
            case GUARDING -> {
                if (evading) {
                    // Sin fundido: el esquive o el dash se ven enteros desde el primer tick
                    cancel(player, true);
                    break;
                }
                player.setSprinting(false);
                if (!useDown || !fists || airTicks > GUARD_AIR_TICKS) {
                    stopGuard(player);
                }
            }
            case IDLE -> {
                if (wantsGuard(player, fists, useDown)) {
                    startGuard(player);
                }
            }
        }
    }

    // Combos en el aire (estilo Dragon Ball): mientras dura un golpe dado en el aire a un enemigo que también está en el aire, el
    // jugador no cae (y su distancia de caída vuelve a cero) y sube hacia él si está más arriba, y se acerca si está lejos. Así se
    // puede seguir a un enemigo lanzado y encadenar golpes. Acaba solo al terminar el golpe
    private static void chaseInAir(Minecraft mc, LocalPlayer player) {
        if (ticks >= chaseUntil || chaseTarget < 0) {
            return;
        }
        if (player.onGround() || player.isInWater() || player.onClimbable() || player.getAbilities().flying || evading
                || !(mc.level.getEntity(chaseTarget) instanceof LivingEntity target) || !target.isAlive()) {
            chaseUntil = 0;
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        double dy = target.getBoundingBox().getCenter().y - player.getBoundingBox().getCenter().y;
        double vy = motion.y;
        if (dy > -0.8) {
            // Aguanta arriba; si el enemigo está más alto, sube hacia él
            vy = Math.max(vy, -0.02);
            if (dy > 0.6) {
                vy = Math.max(vy, Math.min(CHASE_MAX_RISE, dy * 0.3));
            }
            player.resetFallDistance();
        }
        double dx = target.getX() - player.getX();
        double dz = target.getZ() - player.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        double pushX = 0.0;
        double pushZ = 0.0;
        if (flat > CHASE_CLOSE_ENOUGH) {
            double pull = Math.min(CHASE_MAX_PULL, (flat - CHASE_CLOSE_ENOUGH) * 0.1);
            pushX = dx / flat * pull;
            pushZ = dz / flat * pull;
        }
        player.setDeltaMovement(motion.x + pushX, vy, motion.z + pushZ);
    }

    // Peleando a puñetazos, los golpes son de este mod: Better Combat no ataca (si algún paquete de datos le da ataques a la
    // mano vacía, al mantener el clic golpearía sin animación). Picar bloques sigue igual. Al coger un arma se le devuelve
    // el control
    private static void updateBetterCombat(LocalPlayer player) {
        boolean disable = currentKind(player) != null;
        if (disable != betterCombatDisabled) {
            betterCombatDisabled = disable;
            BetterCombatCompat.setAttacksDisabled(player, disable);
        }
    }

    private static boolean wantsGuard(LocalPlayer player, boolean fists, boolean useDown) {
        return fists && useDown && guardAllowed && useHeldTicks >= GUARD_DELAY_TICKS && player.onGround() && !evading;
    }

    // Ticks seguidos corriendo: la patada voladora solo sale tras correr un rato (config dropkickSprintSeconds). Al dejar de
    // correr vuelve a cero; al llegar al tiempo suena un "ding" suave como aviso de que ya está lista
    private static int sprintTicks;

    private static void updateSprintTime(LocalPlayer player) {
        if (!player.isSprinting()) {
            sprintTicks = 0;
            return;
        }
        int needed = Config.toTicks(Config.DROPKICK_SPRINT_SECONDS.get());
        if (sprintTicks < needed + 1) {
            sprintTicks++;
            if (sprintTicks == needed && Config.DROPKICK.get()) {
                player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.8f);
            }
        }
    }

    private static boolean dropkickReady() {
        return sprintTicks >= Config.toTicks(Config.DROPKICK_SPRINT_SECONDS.get());
    }

    // Un clic de ataque con las manos
    private static void onClick(LocalPlayer player) {
        // Esquivando o en pleno dash no se golpea (taparía su animación)
        if (evading || state == State.GUARDING) {
            return;
        }
        boolean sword = currentKind(player) == Strike.Kind.SWORD;
        // En el aire con los puños: martillazo SOLO si se cae desde suficiente altura (y es lo único que hace rebotar). Si no, el
        // golpe es el normal: el combo de puñetazos o, con el estilo ágil, la patada giratoria de frente. Así se puede seguir
        // encadenando golpes sin rebotar (con espada, el combo sale igual en el aire)
        if (!player.onGround() && !sword) {
            // En el agua, trepando, volando o agarrado a una pared (Comfy's Movements) no se golpea
            if (player.isInWater() || player.onClimbable() || player.getAbilities().flying || MovementsCompat.isBusyInAir()) {
                return;
            }
            if (player.fallDistance >= Config.AIR_SMASH_MIN_FALL.get() && tryAirSmash(player)) {
                return;
            }
        }
        // Corriendo el tiempo suficiente: patada voladora (si no, el clic es un golpe normal del combo). Solo desde el suelo
        if (!sword && state == State.IDLE && player.onGround() && player.isSprinting() && Config.DROPKICK.get() && dropkickReady() && ticks >= recoveryUntil) {
            sprintTicks = 0;
            startSpecial(player, Strike.DROPKICK);
            return;
        }
        switch (state) {
            case IDLE -> {
                if (ticks >= recoveryUntil) {
                    // Estilo ágil en el aire (sin la altura del martillazo): la patada giratoria de frente, que se puede repetir
                    boolean airKick = !player.onGround() && currentKind(player) == Strike.Kind.FIST
                            && Styles.local() == Strike.Style.AGILE;
                    startStep(player, airKick ? Strike.AIR_COMBO : pickCombo(currentKind(player)), 0);
                }
            }
            case SPECIAL -> {
            }
            case STRIKING -> {
                if (Strike.isLast(combo, step)) {
                    return;
                }
                if (ticks - stepStartedAt >= Strike.of(combo, step).chainTick()) {
                    startStep(player, combo, step + 1);
                } else {
                    queued = true;
                }
            }
            case GUARDING -> {
            }
        }
    }

    // Martillazo: uno por salto, que se recupera al tocar el suelo o al acertar (así se encadenan rebotando). Vale tras
    // saltar de una pared, pero no mientras se está en ella (Comfy's Movements), en el agua o en escaleras de mano
    // true si lo lanzó (si no, el clic sigue como golpe normal)
    private static boolean tryAirSmash(LocalPlayer player) {
        if (!Config.AIR_SMASH.get() || !airSmashReady || player.isInWater() || player.onClimbable() || player.getAbilities().flying
                || MovementsCompat.isBusyInAir()) {
            return false;
        }
        if (state == State.SPECIAL && ticks - specialStartedAt < special.chainTick()) {
            return false;
        }
        airSmashReady = false;
        // Con el estilo ágil, el mismo golpe pero con las dos piernas
        startSpecial(player, Styles.local() == Strike.Style.AGILE ? Strike.AIR_STOMP : Strike.AIR_SMASH);
        return true;
    }

    // Martillazo o patada voladora. La patada además lanza al jugador hacia delante, como un salto
    private static void startSpecial(LocalPlayer player, Strike strike) {
        state = State.SPECIAL;
        special = strike;
        specialStartedAt = ticks;
        queued = false;
        FistAnimator.playStrike(player, strike);
        send(strike == Strike.DROPKICK ? FistAction.DROPKICK : FistAction.AIR_SMASH, 0, 0);
        if (strike == Strike.DROPKICK) {
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            if (flat.lengthSqr() > 1.0E-4) {
                flat = flat.normalize().scale(DROPKICK_LEAP_FORWARD);
                player.setDeltaMovement(flat.x, DROPKICK_LEAP_UP, flat.z);
            }
        }
    }

    // El servidor dice que el martillazo o la patada voladora acertó: rebote, y vuelve a haber martillazo
    static void onBounce(float x, float y, float z) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        player.setDeltaMovement(x, y, z);
        player.resetFallDistance();
        airSmashReady = true;
    }

    // Un combo al azar de los de lo que se lleva en la mano, distinto del anterior
    private static int pickCombo(Strike.Kind kind) {
        // A mano, los combos de tu estilo de combate (el que te dice Comfy's Tales según la raza); con espada, los de espada
        int[] combos = Strike.combosOf(kind, Styles.local());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int lastIndex = -1;
        for (int i = 0; i < combos.length; i++) {
            if (combos[i] == lastCombo) {
                lastIndex = i;
            }
        }
        if (lastIndex < 0 || combos.length < 2) {
            return combos[random.nextInt(combos.length)];
        }
        int pick = random.nextInt(combos.length - 1);
        return combos[pick >= lastIndex ? pick + 1 : pick];
    }

    // Con qué combos pelea ahora (puños, espada) o null si no pelea con ninguno
    private static Strike.Kind currentKind(LocalPlayer player) {
        return Fists.kindOf(player.getMainHandItem());
    }

    // Lo pregunta el giro de espada cuando se mantiene el botón: si hay un golpe a medias, se deja acabar su animación y se
    // corta el combo, para empezar a cargar. true si ya se puede cargar
    static boolean readyForCharge() {
        if (state == State.STRIKING && ticks - stepStartedAt >= Strike.of(combo, step).length) {
            state = State.IDLE;
            queued = false;
        }
        return state == State.IDLE;
    }

    private static void startStep(LocalPlayer player, int newCombo, int newStep) {
        Strike strike = Strike.of(newCombo, newStep);
        state = State.STRIKING;
        combo = newCombo;
        step = newStep;
        stepStartedAt = ticks;
        queued = false;
        if (newStep == 0) {
            lastCombo = newCombo;
        }
        FistAnimator.playStrike(player, strike, newCombo, newStep);
        if (strike == Strike.BACKFLIP_KICK) {
            backflipHop(player);
        }
        // A quién va el golpe: el enemigo fijado o, si no hay, el mejor que tenga delante (el servidor lo comprueba)
        LivingEntity aim = strikeTarget(player);
        send(FistAction.STRIKE, newCombo, newStep, aim == null ? -1 : aim.getId());
        // Golpeando en el aire a alguien que también está en el aire: se le persigue mientras dura el golpe (chaseInAir)
        if (Config.JUGGLE_CHASE.get() && !player.onGround() && aim != null && !aim.onGround()
                && player.distanceTo(aim) <= CHASE_MAX_RANGE) {
            chaseTarget = aim.getId();
            chaseUntil = ticks + strike.length;
        }
        // Un pasito con cada golpe (la patada no: se lanza desde donde está), hacia el enemigo si lo hay y no está ya pegado
        if (player.onGround() && strike.power != Strike.Power.KICK) {
            Vec3 direction = player.getLookAngle();
            if (aim != null) {
                Vec3 toAim = new Vec3(aim.getX() - player.getX(), 0.0, aim.getZ() - player.getZ());
                if (toAim.lengthSqr() > 1.5 * 1.5) {
                    direction = toAim;
                }
            }
            Vec3 flat = new Vec3(direction.x, 0.0, direction.z);
            if (flat.lengthSqr() > 1.0E-4) {
                player.setDeltaMovement(player.getDeltaMovement().add(flat.normalize().scale(LUNGE)));
            }
        }
    }

    // Impulsos de la patada de voltereta: salta hacia atrás y arriba al empezar y, ya al caer, se lanza hacia delante con el barrido
    private static final double BACKFLIP_UP = 0.42;
    private static final double BACKFLIP_BACK = 0.2;
    private static final int BACKFLIP_FORWARD_TICK = 11;
    private static final double BACKFLIP_FORWARD = 0.3;

    private static void backflipHop(LocalPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() > 1.0E-4 && player.onGround()) {
            Vec3 back = flat.normalize().scale(-BACKFLIP_BACK);
            player.setDeltaMovement(back.x, BACKFLIP_UP, back.z);
        }
    }

    private static void backflipLunge(LocalPlayer player) {
        LivingEntity locked = LockOn.target();
        Vec3 direction = player.getLookAngle();
        if (locked != null) {
            direction = new Vec3(locked.getX() - player.getX(), 0.0, locked.getZ() - player.getZ());
        }
        Vec3 flat = new Vec3(direction.x, 0.0, direction.z);
        if (flat.lengthSqr() > 1.0E-4) {
            Vec3 forward = flat.normalize().scale(BACKFLIP_FORWARD);
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(forward.x, motion.y, forward.z);
        }
    }

    // El enemigo fijado o, si no hay ninguno, el mejor que haya delante (monstruos y jugadores primero)
    private static LivingEntity strikeTarget(LocalPlayer player) {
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
    private static void turnToLocked(LocalPlayer player) {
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

    // Corta el combo o la guardia (esquivar, coger un arma...): la animación se va (de golpe si se esquiva) y los demás
    // dejan de verla
    private static void cancel(LocalPlayer player, boolean instantly) {
        state = State.IDLE;
        queued = false;
        if (instantly) {
            FistAnimator.stopNow(player);
        } else {
            FistAnimator.stop(player);
        }
        send(FistAction.GUARD_STOP, 0, 0);
    }

    private static void startGuard(LocalPlayer player) {
        state = State.GUARDING;
        queued = false;
        FistAnimator.playGuard(player);
        send(FistAction.GUARD_START, 0, 0);
    }

    private static void stopGuard(LocalPlayer player) {
        state = State.IDLE;
        FistAnimator.stop(player);
        send(FistAction.GUARD_STOP, 0, 0);
    }

    private static boolean canFight(LocalPlayer player) {
        return currentKind(player) != null && player.isAlive() && !player.isSpectator()
                && !player.isPassenger() && !player.isFallFlying() && !player.isSwimming() && !player.isSleeping()
                && !player.isUsingItem() && !player.hasEffect(ModEffects.STUNNED) && !MovementsCompat.isStunned();
    }

    // ¿El clic izquierdo es un golpe? El golpe sale del cuerpo, no de la mira:
    // - al aire o a un ser vivo: sí
    // - a barcas, cuadros...: no (se rompen como siempre)
    // - a un bloque: solo si delante del cuerpo y al alcance hay un monstruo o un jugador, o algún otro ser vivo más cerca
    //   que el bloque (si no, se está picando)
    private static boolean isPunch(Minecraft mc, LocalPlayer player) {
        HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        if (hit.getType() == HitResult.Type.ENTITY) {
            return ((EntityHitResult) hit).getEntity() instanceof LivingEntity;
        }
        double blockDistance = hit.getLocation().distanceTo(player.getEyePosition());
        for (LivingEntity target : findInFront(player)) {
            if (target instanceof Enemy || target instanceof Player
                    || target.getBoundingBox().distanceToSqr(player.getEyePosition()) <= blockDistance * blockDistance) {
                return true;
            }
        }
        return false;
    }

    // ¿Puede cubrirse con el clic derecho, o ese clic es para otra cosa?
    static boolean aimAllowsGuard(Minecraft mc, LocalPlayer player) {
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offhand = player.getOffhandItem();
        // Comida, pociones, perlas, arcos, escudos, armaduras...: el clic derecho es para usarlos
        if (hasRightClickUse(mainHand) || hasRightClickUse(offhand)) {
            return false;
        }
        HitResult hit = mc.hitResult;
        boolean aimingAtBlock = hit != null && hit.getType() == HitResult.Type.BLOCK;
        // En plena pelea (un monstruo o un jugador delante), cubrirse va primero. Salvo con un bloque en la mano apuntando a
        // otro bloque: se pone (para escapar subiendo, tapar un hueco...)
        boolean placingBlock = aimingAtBlock && (mainHand.getItem() instanceof BlockItem || offhand.getItem() instanceof BlockItem);
        if (!placingBlock && enemyInFront(player)) {
            return true;
        }
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        if (hit.getType() == HitResult.Type.ENTITY) {
            // A monstruos y jugadores sí; a aldeanos, animales, caballos... el clic derecho es para ellos
            Entity entity = ((EntityHitResult) hit).getEntity();
            return entity instanceof Enemy || entity instanceof Player;
        }
        // Apuntando a un bloque con algo en las manos, eso se colocaría o se usaría sobre el bloque
        if (!mainHand.isEmpty() || !offhand.isEmpty() || mc.level == null) {
            return false;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        return !state.hasBlockEntity() && state.getMenuProvider(mc.level, pos) == null && !isInteractive(state.getBlock());
    }

    // Los que hay delante al alcance de lo que se lleva (los puños y la espada no llegan igual de lejos)
    private static java.util.List<LivingEntity> findInFront(LocalPlayer player) {
        if (currentKind(player) == Strike.Kind.SWORD) {
            return FistTargets.find(player, 75.0, Config.SWORD_REACH.get(), 0.0, true);
        }
        return FistTargets.find(player, true);
    }

    private static boolean enemyInFront(LocalPlayer player) {
        for (LivingEntity target : FistTargets.find(player, true)) {
            if (target instanceof Enemy || target instanceof Player) {
                return true;
            }
        }
        return false;
    }

    // ¿Este objeto hace algo con el clic derecho al aire? Lo que se come, bebe o tensa (tiene animación de uso) y lo que
    // cambia lo que hace Minecraft al usar un objeto (perlas, bolas de nieve, cubos, armaduras...). Se mira una vez por tipo
    private static boolean hasRightClickUse(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.getUseAnimation() != UseAnim.NONE) {
            return true;
        }
        return USE_OVERRIDES.computeIfAbsent(stack.getItem().getClass(), type -> {
            try {
                return type.getMethod("use", Level.class, Player.class, InteractionHand.class).getDeclaringClass() != Item.class;
            } catch (NoSuchMethodException e) {
                return false;
            }
        });
    }

    // Bloques de Minecraft que hacen algo con el clic derecho sin tener inventario
    private static boolean isInteractive(Block block) {
        return block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                || block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof BedBlock
                || block instanceof RepeaterBlock || block instanceof NoteBlock || block instanceof CakeBlock
                || block instanceof RespawnAnchorBlock || block instanceof ComposterBlock || block instanceof FlowerPotBlock
                || block instanceof RedStoneWireBlock || block instanceof CaveVines || block instanceof SweetBerryBushBlock;
    }

    private static void send(FistAction action, int sentCombo, int sentStep) {
        send(action, sentCombo, sentStep, -1);
    }

    private static void send(FistAction action, int sentCombo, int sentStep, int target) {
        PacketDistributor.sendToServer(new FistPayload(action.ordinal(), sentCombo, sentStep, target));
    }

    // El clic izquierdo con las manos vacías golpea con el combo en vez del puñetazo normal; con la guardia levantada, ni
    // se golpea ni se usa nada con el clic derecho
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        if (state == State.GUARDING && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        if (event.isAttack() && canFight(player) && isPunch(mc, player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            // Solo el primer golpe de cada pulsación: si llega otro "ataque" sin haber soltado el clic, se descarta
            if (attackReleased) {
                attackReleased = false;
                onClick(player);
            }
        }
    }

    // Golpeando se anda más despacio (la patada casi te para); con la guardia, más despacio aún y sin correr
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        float speed = 1.0f;
        if (state == State.GUARDING) {
            speed = Config.GUARD_WALK_SPEED.get().floatValue();
        } else if (state == State.STRIKING) {
            Strike strike = Strike.of(combo, step);
            if (ticks - stepStartedAt < strike.length) {
                speed = strike.power == Strike.Power.KICK ? KICK_WALK_SPEED : STRIKE_WALK_SPEED;
            }
        } else if (state == State.SPECIAL && special == Strike.DROPKICK && ticks - specialStartedAt < special.length) {
            speed = DROPKICK_STEER;
        }
        if (speed < 1.0f) {
            event.getInput().forwardImpulse *= speed;
            event.getInput().leftImpulse *= speed;
        }
    }

    // ¿Está golpeando o cubriéndose? (para quien lo necesite preguntar)
    public static boolean isBusy() {
        return state != State.IDLE;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        state = State.IDLE;
        lastCombo = -1;
        useHeldTicks = 0;
        attackReleased = true;
        betterCombatDisabled = false;
        airSmashReady = true;
    }
}
