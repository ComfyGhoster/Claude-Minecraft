package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.*;
import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.GuardClient.*;
import static com.comfyghoster.comfyscombat.client.FistInput.*;
import static com.comfyghoster.comfyscombat.client.ImpactPredictor.*;
import static com.comfyghoster.comfyscombat.client.StrikeSteps.*;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import java.util.concurrent.ThreadLocalRandom;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Los golpes en el aire y tras correr (parte de FistController): perseguir al enemigo en el aire, el martillazo, la pisada en
// diagonal, la estocada en picado, la patada voladora, los rebotes y sus mortales, y el tiempo corriendo que preparan los ataques de carrera
final class AirMoves {
    private AirMoves() {
    }

    // Impulso de la patada voladora: hacia delante y hacia arriba (bloques por tick)
    static final double DROPKICK_LEAP_FORWARD = 0.5;
    static final double DROPKICK_LEAP_UP = 0.32;
    // (la pisada en diagonal sale más hacia delante y no tan hacia abajo)
    static final double DIAGONAL_STOMP_FORWARD = 0.95;
    static final double DIAGONAL_STOMP_DOWN = -0.55;
    static final double DIVE_KICK_FORWARD = 0.95;
    // Con la patada voladora apenas se controla la dirección (ya va lanzado)
    static final float DROPKICK_STEER = 0.2f;
    // Persecución en el aire (combos tras lanzar a un enemigo): a quién y hasta cuándo se aguanta arriba y se tira de uno hacia él
    static int chaseTarget = -1;
    static long chaseUntil;
    static final double CHASE_MAX_RANGE = 7.0;

    // Combos en el aire (estilo Dragon Ball): mientras dura un golpe dado en el aire a un enemigo que también está en el aire, el
    // jugador no cae (y su distancia de caída vuelve a cero), así puede encadenar golpes a un enemigo lanzado. Acaba solo al
    // terminar el golpe. Atacando en el aire NO hay desplazamiento (ni hacia el enemigo ni hacia arriba): eso, solo en el suelo
    static void chaseInAir(Minecraft mc, LocalPlayer player) {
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
        if (dy > -0.8) {
            // Aguanta arriba (sin caer), sin moverse hacia ningún lado
            player.setDeltaMovement(motion.x, Math.max(motion.y, -0.02), motion.z);
            player.resetFallDistance();
        }
    }

    // Ticks seguidos corriendo: la patada voladora (a mano), el barrido con dash y la estocada del salto (con espada) solo salen
    // tras correr un rato, el mismo para todos (sprintAttackSeconds). Al dejar de correr vuelve a cero; al llegar al tiempo suena
    // SIEMPRE el mismo aviso (sprintReadySound), así se sabe que ya se pueden usar
    static int sprintTicks;

    static void updateSprintTime(LocalPlayer player) {
        if (!player.isSprinting()) {
            sprintTicks = 0;
            return;
        }
        int needed = Config.toTicks(Config.SPRINT_ATTACK_SECONDS.get());
        if (sprintTicks < needed + 1) {
            sprintTicks++;
            Strike.Kind kind = currentKind(player);
            boolean available = kind == Strike.Kind.SWORD ? Config.DASH_SLASH.get() || Config.JUMP_STAB.get()
                    : kind == Strike.Kind.FIST && Config.DROPKICK.get();
            if (available && sprintTicks == needed) {
                sprintReadySound(player);
            }
        }
    }

    // El aviso de "ya puedes usar los ataques de carrera": un "ding" doble, suave y agudo (lo oye solo el jugador)
    static void sprintReadySound(LocalPlayer player) {
        player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 0.55f, 1.6f);
        player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 0.35f, 2.0f);
    }

    static boolean sprintAttackReady() {
        return sprintTicks >= Config.toTicks(Config.SPRINT_ATTACK_SECONDS.get());
    }

    static boolean dropkickReady() {
        return sprintAttackReady();
    }
    static final int[] WIND_WHITE = { 235, 240, 250 };

    // Corta lo que estuviera haciendo (el combo)
    static void dropCombo() {
        state = State.IDLE;
        queued = false;
        queuedCombo = -1;
        stepDistance = 0.0;
    }

    // La estocada en picado: corta lo que estuviera haciendo (el combo) y se lanza hacia abajo
    static void startPlunge(LocalPlayer player) {
        // Con el pie es la patada martillo (si acierta, rebota y queda la patada en diagonal); con espada, un solo golpe por salto
        boolean sword = currentKind(player) == Strike.Kind.SWORD;
        airLocked = true;
        airFinal = sword;
        plungeChain = !sword;
        state = State.IDLE;
        queued = false;
        queuedCombo = -1;
        stepDistance = 0.0;
        PlungeController.start(player);
        StrikeVoice.play();
    }

    // Martillazo: uno por salto, que se recupera al tocar el suelo o al acertar (así se encadenan rebotando). Vale tras
    // saltar de una pared, pero no mientras se está en ella (Comfy's Movements), en el agua o en escaleras de mano
    // true si lo lanzó (si no, el clic sigue como golpe normal)
    static boolean tryAirSmash(LocalPlayer player) {
        if (!Config.AIR_SMASH.get() || !airSmashReady || player.isInWater() || player.onClimbable() || player.getAbilities().flying
                || MovementsCompat.isBusyInAir()) {
            return false;
        }
        if (state == State.SPECIAL && ticks - specialStartedAt < special.chainTick()) {
            return false;
        }
        airSmashReady = false;
        // (hasta saber si acierta no se puede golpear, pero aún no parpadea: si rebota, queda la patada en diagonal)
        airLocked = true;
        airFinal = false;
        // Con el estilo ágil, el mismo golpe pero con las dos piernas
        startSpecial(player, Styles.local() == Strike.Style.AGILE ? Strike.AIR_STOMP : Strike.AIR_SMASH);
        if (state == State.SPECIAL && special.power == Strike.Power.AIR_SMASH) {
            // (si acierta, el rebote será el mortal hacia atrás)
            hammerUntil = ticks + HAMMER_BOUNCE_WINDOW;
        }
        return true;
    }

    // La pisada en diagonal (patada en picado, variante 1): se lanza hacia abajo y hacia delante; si acierta, rebota con un mortal hacia atrás
    static void startDiagonalStomp(LocalPlayer player) {
        airSmashReady = false;
        // El último remate del salto: tras su mortal, a parpadear hasta el suelo
        airLocked = true;
        airFinal = true;
        hammerFollowUp = false;
        diagonalStomp = true;
        startSpecial(player, Strike.DIVE_KICK);
        diagonalStomp = false;
        diagonalUntil = ticks + DIAGONAL_BOUNCE_WINDOW;
    }

    // Martillazo o patada voladora. La patada además lanza al jugador hacia delante, como un salto
    static void startSpecial(LocalPlayer player, Strike strike) {
        state = State.SPECIAL;
        special = strike;
        specialStartedAt = ticks;
        specialImpactDone = false;
        queued = false;
        if (!FistAnimator.playStrike(player, strike, strike == Strike.DIVE_KICK && diagonalStomp ? Strike.DIAGONAL_STOMP_VARIANT : -1, 0)) {
            state = State.IDLE;
            return;
        }
        StrikeVoice.play();
        send(switch (strike) {
            case DROPKICK -> FistAction.DROPKICK;
            case SLIDE_KICK -> FistAction.SLIDE_KICK;
            case DIVE_KICK -> FistAction.DIVE_KICK;
            default -> FistAction.AIR_SMASH;
        }, strike == Strike.DIVE_KICK && diagonalStomp ? Strike.DIAGONAL_STOMP_VARIANT : 0, 0);
        if (strike == Strike.SLIDE_KICK || strike == Strike.DIVE_KICK) {
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            Vec3 motion = player.getDeltaMovement();
            if (flat.lengthSqr() > 1.0E-4) {
                flat = flat.normalize();
                if (strike == Strike.SLIDE_KICK) {
                    // Se lanza algo más por el suelo, sumado a la velocidad del deslizamiento
                    player.setDeltaMovement(motion.x + flat.x * 0.3, motion.y, motion.z + flat.z * 0.3);
                } else {
                    player.resetFallDistance();
                    if (diagonalStomp) {
                        // La pisada en diagonal: hacia abajo y hacia donde mira en horizontal
                        player.setDeltaMovement(flat.x * DIAGONAL_STOMP_FORWARD, DIAGONAL_STOMP_DOWN, flat.z * DIAGONAL_STOMP_FORWARD);
                    } else {
                        // Sale disparado hacia donde apunta (hacia arriba)
                        player.setDeltaMovement(look.normalize().scale(DIVE_KICK_FORWARD));
                    }
                }
            }
        }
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
        // El rebote del mazazo en picado: solo el mortal (no cuenta para la cadena de martillazos)
        if (MaceDive.takeBounce()) {
            bounceFlip(player, x, y, z);
            return;
        }
        // ¿Ha rebotado el martillazo? Entonces, tras su mortal, queda UN remate más: la patada en diagonal hacia abajo (un clic en el aire,
        // ver onClick). Tras la patada voladora vuelve a haber martillazo; tras el último remate, nada
        boolean hammerBounce = airLocked && !airFinal && (ticks <= hammerUntil || plungeChain);
        if (hammerBounce) {
            plungeChain = false;
            airLocked = false;
            hammerFollowUp = true;
            followUpUntil = Long.MAX_VALUE / 2;
        } else if (!airLocked) {
            airSmashReady = true;
        }
        // Tras la pisada en diagonal y los martillazos (a mano, de piernas, con el pie o con la espada) el rebote es un mortal hacia atrás
        boolean flip = ticks <= diagonalUntil || ticks <= hammerUntil;
        // (y tras la estocada en picado, con espada o con el pie: también el mortal)
        if (!flip && PlungeController.onBounce(player)) {
            flip = true;
        }
        if (flip) {
            diagonalUntil = Long.MIN_VALUE / 2;
            hammerUntil = Long.MIN_VALUE / 2;
            bounceFlip(player, x, y, z);
            return;
        }
        // Tras el rebote de la patada de voltereta de un combo: unos instantes para rematar con la pisada en diagonal
        if (ticks - backflipFinisherAt <= 40) {
            backflipFinisherAt = Long.MIN_VALUE / 2;
            followUpUntil = ticks + FOLLOW_UP_WINDOW;
        }
    }

    // El mortal hacia atrás del rebote: se quita la pose del golpe y Comfy's Movements pone la animación, el giro de cámara y el
    // bloqueo (sin andar, saltar, dash ni esquive). Hasta que acabe la pirueta tampoco se ataca
    static void bounceFlip(LocalPlayer player, float x, float y, float z) {
        FistAnimator.stop(player);
        state = State.IDLE;
        queued = false;
        queuedCombo = -1;
        recoveryUntil = 0;
        bounceFlipUntil = ticks + MovementsCompat.startBounceFlip(Math.hypot(x, z), y);
    }

    // ¿En plena pirueta del rebote? (no se puede atacar)
    static boolean isBounceFlipping() {
        return ticks < bounceFlipUntil;
    }

    // Impulsos de la patada de voltereta: salta hacia atrás y arriba al empezar y, ya al caer, se lanza hacia delante con el barrido
    static final double BACKFLIP_UP = 0.42;
    static final double BACKFLIP_BACK = 0.2;
    static final int BACKFLIP_FORWARD_TICK = 11;
    static final double BACKFLIP_FORWARD = 0.3;

    // La patada de voltereta hacia delante: el mismo mortal pero saltando hacia delante (hacia el enemigo fijado, si lo hay) y con una nube de
    // estelas de viento blancas
    static void forwardFlipHop(LocalPlayer player) {
        LivingEntity locked = LockOn.target();
        Vec3 look = player.getLookAngle();
        Vec3 flat = locked != null ? new Vec3(locked.getX() - player.getX(), 0.0, locked.getZ() - player.getZ()) : new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() > 1.0E-4) {
            Vec3 forward = flat.normalize().scale(0.62);
            player.setDeltaMovement(forward.x, 0.5, forward.z);
        }
        windBurst(player, 30);
    }

    // Estelas de viento blancas alrededor del cuerpo
    static void windBurst(LocalPlayer player, int count) {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            SwingTrails.chargeWisp(player, WIND_WHITE, 0.9f, 0.5 + random.nextDouble() * 0.9, 0.1 + random.nextDouble() * 1.7, i % 2 == 0);
        }
    }

    static void backflipHop(LocalPlayer player) {
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() > 1.0E-4 && player.onGround()) {
            Vec3 back = flat.normalize().scale(-BACKFLIP_BACK);
            player.setDeltaMovement(back.x, BACKFLIP_UP, back.z);
        }
    }

    static void backflipLunge(LocalPlayer player) {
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
}
