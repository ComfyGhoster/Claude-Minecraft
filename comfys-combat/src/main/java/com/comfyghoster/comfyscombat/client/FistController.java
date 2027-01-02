package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.AirMoves.*;
import static com.comfyghoster.comfyscombat.client.GuardClient.*;
import static com.comfyghoster.comfyscombat.client.FistInput.*;
import static com.comfyghoster.comfyscombat.client.ImpactPredictor.*;
import static com.comfyghoster.comfyscombat.client.StrikeSteps.*;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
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
// Aquí está el estado del combate (qué combo y golpe va, guardia, especiales...) y lo que pasa cada tick. Las demás partes:
// - FistInput: teclas y ratón (qué hace cada clic, los clics con escudo, el movimiento al golpear)
// - ComboPicker: qué combo o golpe suelto sale (sorteo, gestos de la cámara, combos cubierto)
// - AirMoves: golpes en el aire y tras correr, rebotes y mortales
// - GuardClient: la guardia, el boxeo cubierto y el contraataque
// - StrikeSteps: los pasos de cada golpe y girar hacia el objetivo fijado
// - ImpactPredictor: adelantar el impacto en tu pantalla
// Todas usan el mismo estado (por eso se importan entre sí con import static): para añadir un movimiento nuevo, su lógica va en la
// parte que le toca y, si necesita recordar algo entre ticks, el campo va aquí
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class FistController {
    // Ticks manteniendo el clic derecho antes de levantar la guardia (1 = en cuanto se pulsa)
    static final int GUARD_DELAY_TICKS = 1;
    // Velocidad al andar mientras se golpea (la patada casi te para)
    static final float STRIKE_WALK_SPEED = 0.5f;
    static final float KICK_WALK_SPEED = 0.15f;
    // Tras pulsar esquivar o dash: ticks que la guardia no vuelve sí o sí, y como mucho mientras dure la animación de
    // Comfy's Movements
    static final int EVADE_MIN_TICKS = 3;
    static final int EVADE_MAX_TICKS = 30;
    static boolean diagonalStomp;
    // Una patada hacia atrás (salto + atrás + ataque) por salto
    static boolean backKickUsed;
    // Boxeo: un combo a puño que se da cubierto (clic derecho mantenido)
    static boolean boxing;
    // Un golpe del combo no dio a nadie: el combo se corta ahí (el siguiente clic empieza otro)
    static boolean comboBroken;
    static boolean stepConnected;
    // Tras la patada de voltereta suelta (salto + atrás + ataque) no se puede atacar hasta este tick: no encadena nada
    static long backKickLockUntil = Long.MIN_VALUE / 2;
    // Cuándo empezó la última patada de voltereta de un combo, y hasta cuándo se puede rematar con la pisada en diagonal (tras su rebote)
    static long backflipFinisherAt = Long.MIN_VALUE / 2;
    static long followUpUntil = Long.MIN_VALUE / 2;
    static final int FOLLOW_UP_WINDOW = 30;
    // Hasta qué tick vale un rebote como el de la pisada en diagonal (acaba en mortal hacia atrás, como Sonic)
    static long diagonalUntil = Long.MIN_VALUE / 2;
    static final int DIAGONAL_BOUNCE_WINDOW = 40;
    // Lo mismo para el martillazo (a mano o, con el estilo ágil, de piernas): su rebote también es el mortal hacia atrás
    static long hammerUntil = Long.MIN_VALUE / 2;
    static final int HAMMER_BOUNCE_WINDOW = 20;
    // La pirueta de esos rebotes: hasta este tick no se ataca, ni se cubre, ni se carga el giro (y Comfy's Movements no deja andar,
    // saltar, hacer dash ni esquivar)
    static long bounceFlipUntil = Long.MIN_VALUE / 2;

    // SPECIAL = martillazo o patada voladora (golpes sueltos, fuera de los combos)
    enum State { IDLE, STRIKING, GUARDING, SPECIAL }

    static State state = State.IDLE;
    static long ticks;
    static int combo;
    static int step;
    static long stepStartedAt;
    static boolean queued;
    // Si lo que hay en cola es un golpe suelto (mirando arriba/abajo, o el tajo en el aire): su combo. -1 = el siguiente del combo
    static int queuedCombo = -1;
    static int lastCombo = -1;
    static long recoveryUntil;
    static int useHeldTicks;
    static boolean guardAllowed;
    static int airTicks;
    static LocalPlayer lastPlayer;
    // ¿Se soltó el clic izquierdo desde el último golpe? Y si hemos desactivado los ataques de Better Combat
    static boolean attackReleased = true;
    // Cuándo se pulsó esquivar o dash por última vez y si aún manda su animación
    static long evadedAt = Long.MIN_VALUE / 2;
    static boolean evading;
    // Martillazo o patada voladora en curso, desde cuándo, y si queda martillazo en este salto
    static Strike special = Strike.AIR_SMASH;
    static long specialStartedAt;
    static boolean airSmashReady = true;
    // La cadena de remates en el aire, al estilo Sonic: la patada martillo; si acierta, rebote con mortal hacia atrás y entonces UN clic más
    // hace la patada trompo en diagonal, que rebota con otro mortal; después, nada más hasta tocar el suelo. Con espada, la estocada en
    // picado es un solo golpe por salto. Antes se podían encadenar martillazos rebotando sin fin
    // - airLocked: ahora no se puede golpear (mientras dura el martillazo y tras el último remate)
    // - airFinal: ya no queda ningún remate en este salto: el personaje parpadea (AirLockBlink)
    // - hammerFollowUp: el martillazo acertó: el siguiente clic en el aire es la patada en diagonal
    static boolean airLocked;
    static boolean airFinal;
    static boolean hammerFollowUp;
    // La patada martillo con el pie (estocada en picado a mano) va cayendo: su rebote, si acierta, abre la patada en diagonal
    static boolean plungeChain;
    // Pausa de impacto adelantada: el siguiente impacto del golpe que llevas (cuál de ellos), a quién se apuntó, si el del
    // martillazo o la patada voladora ya llegó, y cuándo y a quién acertó por última vez en tu pantalla
    static int nextImpact;
    static int strikeAim = -1;
    static boolean specialImpactDone;

    // EN EL AIRE, un clic hecho en pleno golpe que se queda guardado: en cuanto ese golpe deja encadenar, sale el siguiente
    static boolean airAgain;
    // (solo pruebas: el ritmo de antes en el aire)
    public static boolean devSlowAir;

    private FistController() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lastPlayer = null;
            reset();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        FistAnimator.tick();
        CrossbowStance.tick();
        SwordStance.tick();
        // Al reaparecer el jugador es otro objeto: se empieza de cero
        if (player != lastPlayer) {
            lastPlayer = player;
            // (la marca de Better Combat iba en el jugador anterior: se vuelve a poner en este)
            reset();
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
            } else if (FistInput.aimingTooClose(player)) {
                // Apuntando con el tridente y se le echa encima un enemigo: baja el arma (sin lanzarla) y se cubre
                mc.gameMode.releaseUsingItem(player);
                guardAllowed = true;
            }
            useHeldTicks++;
        }
        airTicks = player.onGround() ? 0 : airTicks + 1;
        trackCamera(player);
        // fighting = puede dar golpes con lo que lleva (puños o espada); fists = además es a puñetazos (guardia, martillazo...)
        boolean fighting = canFight(player);
        boolean fists = fighting && currentKind(player) == Strike.Kind.FIST;
        // Esquivar o dash (Comfy's Movements): mandan sobre los golpes y la guardia hasta que termine su animación
        if (MovementsCompat.isEvadePressed()) {
            evadedAt = ticks;
        }
        long sinceEvade = ticks - evadedAt;
        evading = MovementsCompat.isBodySlamming(player) || sinceEvade < EVADE_MIN_TICKS || (sinceEvade < EVADE_MAX_TICKS && MovementsCompat.isEvading(player));
        // La patada de voltereta hacia delante: viento blanco mientras dura, y al tocar el suelo (o si pasa mucho) se puede volver a atacar
        if (flipLock) {
            if (ticks - flipStartedAt < 40 && !(player.onGround() && ticks - flipStartedAt > 6) && !player.isInWater()) {
                windBurst(player, 3);
            } else {
                flipLock = false;
                backKickLockUntil = ticks;
            }
        }
        // Al tocar el suelo vuelve a haber martillazo (y se puede volver a golpear tras los remates en el aire)
        if (player.onGround()) {
            backKickUsed = false;
            airSmashReady = true;
            airLocked = false;
            airFinal = false;
            plungeChain = false;
            if (hammerFollowUp) {
                hammerFollowUp = false;
                followUpUntil = Long.MIN_VALUE / 2;
            }
        } else if (airLocked && !airFinal && !plungeChain && ticks > hammerUntil) {
            // El martillazo no acertó (pasó el momento del rebote sin rebotar): no hay patada en diagonal; nada más hasta el suelo
            airFinal = true;
            }
        chaseInAir(mc, player);
        AirComboClient.tick(player);
        // El boxeo solo existe mientras se golpea. Si el combo se cortó por otro lado, no puede quedarse puesto: anularía todos los clics
        if (state != State.STRIKING) {
            boxing = false;
        }

        switch (state) {
            case SPECIAL -> {
                // (la barrida y la patada en picado valen también con espada en la mano)
                boolean legMove = special == Strike.SLIDE_KICK || special == Strike.DIVE_KICK;
                if ((!fists && !(legMove && fighting)) || evading) {
                    cancel(player, evading);
                    break;
                }
                if (!specialImpactDone && ticks - specialStartedAt >= special.impact) {
                    specialImpactDone = true;
                    predictImpact(player, special, 0, -1);
                }
                if (ticks - specialStartedAt >= special.length) {
                    state = State.IDLE;
                    if (special == Strike.DROPKICK || special == Strike.SLIDE_KICK || special == Strike.DIVE_KICK) {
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
                // Boxeo: soltar el clic derecho corta el combo y baja la guardia
                if (boxing && !useDown) {
                    cancel(player, false);
                    break;
                }
                // El clic derecho corta el combo en el acto y levanta la guardia (menos en el boxeo: ahí se golpea cubierto)
                if (!boxing && wantsGuard(player, fighting, useDown)) {
                    startGuard(player);
                    break;
                }
                Strike strike = Strike.of(combo, step);
                long elapsed = ticks - stepStartedAt;
                // Llega el impacto en tu pantalla: si le da a alguien, la pausa de impacto empieza YA (sin esperar al servidor)
                if (nextImpact < strike.impactCount() && elapsed >= strike.impactTick(nextImpact)) {
                    if (predictImpact(player, strike, nextImpact, strikeAim)) {
                        stepConnected = true;
                    }
                    nextImpact++;
                    // Si el golpe entero no dio a nadie, el combo no sigue
                    if (nextImpact >= strike.impactCount() && !stepConnected && Config.COMBO_BREAK_ON_MISS.get()) {
                        comboBroken = true;
                        queued = false;
                    }
                }
                stepForward(player, elapsed);
                runLunge(player, strike, elapsed);
                if (elapsed < strike.length) {
                    player.setSprinting(false);
                    if (strike == Strike.BACKFLIP_KICK) {
                        // (La voltereta no gira la cámara hacia el enemigo; el impulso hacia delante, sí va hacia él)
                        if (elapsed == BACKFLIP_FORWARD_TICK && combo != Combo.FORWARD_FLIP.id) {
                            backflipLunge(player);
                        }
                    } else {
                        turnToLocked(player);
                    }
                }
                if (airAgain) {
                    if (player.onGround() || !flowInAir(player)) {
                        airAgain = false;
                    } else if (elapsed >= chainOf(strike)) {
                        airAgain = false;
                        state = State.IDLE;
                        recoveryUntil = 0;
                        onClick(player);
                        break;
                    }
                }
                boolean last = Strike.isLast(combo, step);
                if (combo == Combo.BACK_KICK.id || combo == Combo.FORWARD_FLIP.id) {
                    queued = false;
                    queuedCombo = -1;
                }
                if (queued && !last && elapsed >= chainOf(strike)) {
                    // El siguiente golpe del combo o, si se pidió mirando arriba/abajo, el golpe suelto de esa dirección
                    if (queuedCombo >= 0) {
                        startStep(player, queuedCombo, 0);
                    } else {
                        advance(player);
                    }
                } else if (last && elapsed >= lengthOf(strike)) {
                    state = State.IDLE;
                    recoveryUntil = ticks + Strike.RECOVERY_TICKS;
                    if (boxing) {
                        finishBoxing(player, useDown);
                    }
                } else if (!last && elapsed >= lengthOf(strike) + (comboBroken ? 0 : Config.toTicks(Config.COMBO_WINDOW_SECONDS.get()))) {
                    state = State.IDLE;
                    if (boxing) {
                        finishBoxing(player, useDown);
                    }
                }
            }
            case GUARDING -> {
                if (evading) {
                    // Sin fundido: el esquive o el dash se ven enteros desde el primer tick
                    cancel(player, true);
                    break;
                }
                player.setSprinting(false);
                // (también en el aire: saltando se puede seguir cubierto)
                if (!useDown || !fighting) {
                    stopGuard(player);
                }
            }
            case IDLE -> {
                if (wantsGuard(player, fighting, useDown)) {
                    startGuard(player);
                }
            }
        }
    }

    // El golpe siguiente del combo. Si es el ÚLTIMO, el remate lo elige la mirada de ESTE momento (así da tiempo a girar la cámara tras el clic)
    static void advance(LocalPlayer player) {
        int finisher = AirComboClient.finisher(player, combo, step + 1);
        if (finisher >= 0) {
            startStep(player, finisher, 0);
        } else {
            startStep(player, combo, step + 1);
        }
    }

    // PEGAR EN EL AIRE CON FLUIDEZ. Casi todos los golpes del aire son sueltos (combos de uno), y para el combo del suelo eso era "el final": había
    // que esperar a que acabara entero y 4 ticks más, y los clics de mientras se perdían. En el aire, en cambio, tras cualquier golpe (también si
    // falla) se encadena otro en cuanto ha impactado. Los remates que gastan el salto (piruetas, picados, el final del combo aéreo) no
    private static boolean flowInAir(LocalPlayer player) {
        Combo current = Combo.byId(combo);
        return !devSlowAir && state == State.STRIKING && !player.onGround() && !player.isInWater() && !player.onClimbable() && !boxing
                && (comboBroken || Strike.isLast(combo, step)) && combo != Combo.BACK_KICK.id && combo != Combo.FORWARD_FLIP.id
                && combo != Combo.SKY_SWEEP.id && (current == null || !current.isSkyfight() && !current.isSpike())
                && !Strike.isBackflipFinisher(combo);
    }

    // Un clic de ataque con las manos
    static void onClick(LocalPlayer player) {
        if (flowInAir(player)) {
            if (ticks - stepStartedAt < chainOf(Strike.of(combo, step))) {
                airAgain = true;
                return;
            }
            state = State.IDLE;
            recoveryUntil = 0;
        } else if (!devSlowAir && state == State.IDLE && !player.onGround()) {
            // (ni la pausa tras un combo del suelo: saltando se sigue pegando)
            recoveryUntil = Math.min(recoveryUntil, ticks);
        }
        boolean sword = currentKind(player) == Strike.Kind.SWORD;
        // Tras la patada de voltereta suelta (salto + atrás + ataque) no sigue ningún golpe: solo hace la voltereta
        if (ticks < backKickLockUntil) {
            return;
        }
        // La patada de voltereta hacia delante: hasta caer al suelo no se puede atacar
        if (flipLock) {
            return;
        }
        // Dando un combo de boxeo cubierto, los clics siguen ese combo
        if (boxing) {
            boxingClick(player);
            return;
        }
        // Peleando en el aire (o saltando a por el que se acaba de lanzar)
        if (AirComboClient.wants(player)) {
            AirComboClient.click(player);
            return;
        }
        // Mirar abajo, subir la cámara de golpe y atacar (a mano): patada de voltereta hacia delante, con estelas de viento blancas
        if (!sword && state == State.IDLE && ticks >= recoveryUntil && !player.isInWater() && !player.onClimbable() && !player.getAbilities().flying
                && !MovementsCompat.isBusyInAir() && flipGesture(player)) {
            lowPitchAt = Long.MIN_VALUE / 2;
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            startSingle(player, Combo.FORWARD_FLIP.id);
            return;
        }
        // Deslizándose (Comfy's Movements): a mano, la barrida de patada, con estelas. Corta el deslizamiento pero conserva la velocidad.
        // Con un ARMA en la mano (espada, hacha...) NO hay barrida de pierna: solo el tajo, el primer golpe de su combo (el barrido del dash
        // no: adelanta la pierna en una zancada y parecía otra patada). Con más clics sigue el combo
        if (state != State.GUARDING && player.onGround() && MovementsCompat.isSliding()) {
            MovementsCompat.endSlide();
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            if (sword) {
                // (sin correr: si no, el clic sería la estocada de correr en vez del tajo)
                player.setSprinting(false);
                if (state == State.IDLE) {
                    // (con el tridente, su propio ataque: lo clava en el suelo y patea de frente)
                    startStep(player, com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem()) ? Combo.TIDE_SLIDING.id : pickCombo(currentKind(player)), 0);
                }
            } else {
                startSpecial(player, Strike.SLIDE_KICK);
            }
            return;
        }
        // Tras el doble salto MIRANDO HACIA ARRIBA: sale disparado hacia arriba como un trompo con las dos piernas pegadas (hacia abajo no
        // hay patada: así se puede hacer la estocada en picado)
        if (state != State.GUARDING && !player.onGround() && !player.isInWater() && !player.onClimbable() && !player.getAbilities().flying
                && !MovementsCompat.isBusyInAir() && player.getXRot() <= -upDegrees() && MovementsCompat.takeDoubleJump()) {
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            startSpecial(player, Strike.DIVE_KICK);
            return;
        }
        // Tras el rebote de la patada de voltereta de un combo: un clic en el aire remata con la pisada en diagonal (acaba en otro mortal)
        if (!sword && ticks <= followUpUntil && state != State.GUARDING && !player.onGround() && !player.isInWater() && !player.onClimbable()
                && !player.getAbilities().flying && !MovementsCompat.isBusyInAir() && Config.AIR_SMASH.get()) {
            followUpUntil = Long.MIN_VALUE / 2;
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            airSmashReady = false;
            startDiagonalStomp(player);
            return;
        }
        // Salto + atrás + ataque (a mano): patada hacia atrás con mortal (la animación de la patada de voltereta). Una por salto. Va antes que
        // la pisada en diagonal: si se mantiene atrás, manda esta
        if (!sword && state == State.IDLE && !backKickUsed && ticks >= recoveryUntil && !player.onGround() && !player.isInWater()
                && !player.onClimbable() && !player.getAbilities().flying && !MovementsCompat.isBusyInAir()
                && player.input.forwardImpulse < -0.1f) {
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            backKickUsed = true;
            startSingle(player, Combo.BACK_KICK.id);
            return;
        }
        // Tras el doble salto (a mano) la pisada rápida en diagonal, que se lanza hacia abajo y hacia donde miras, en vez de la patada normal
        // del salto. Es un movimiento APARTE: no quita ni el trompo hacia arriba (que ya salió arriba si mirabas hacia arriba) ni el martillazo
        // (si ya se cayó lo bastante para él, sale el martillazo de siempre y el doble salto no se gasta). Uno por doble salto
        if (!sword && state != State.GUARDING && !player.onGround() && !player.isInWater() && !player.onClimbable()
                && !player.getAbilities().flying && !MovementsCompat.isBusyInAir() && Config.AIR_SMASH.get()
                && player.fallDistance < Config.AIR_SMASH_MIN_FALL.get() && !aimingElsewhere(player) && MovementsCompat.takeDoubleJump()) {
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            startDiagonalStomp(player);
            return;
        }
        // Con espada, tras un dash en el aire (Comfy's Movements): el barrido horizontal del dash, aunque el dash siga en marcha
        // (su impulso ya lo pone el dash). Uno por dash
        if (sword && state != State.GUARDING && !player.onGround() && Config.DASH_SLASH.get() && MovementsCompat.takeAirDash()) {
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
            startSingle(player, Combo.SWORD_DASH.id);
            return;
        }
        // Esquivando o en pleno dash no se golpea (taparía su animación)
        // (en el AIRE sí: el clic corta el dash o el esquive y sale el golpe, conservando el impulso; si no, había que esperar a que acabara su
        // animación y, como los saltos también cuentan, eso podía ser el salto entero)
        if (evading && !devSlowAir && !player.onGround() && state != State.GUARDING && ticks - evadedAt >= EVADE_MIN_TICKS
                && !MovementsCompat.isBodySlamming(player)) {
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
        }
        if (evading || state == State.GUARDING) {
            return;
        }
        // Nadando: los combos del agua (sus propias animaciones, sin tumbar ni enderezar el cuerpo)
        if (WaterCombat.fighting(player)) {
            waterClick(player, sword);
            return;
        }
        // Con espada o hacha en el aire mirando bastante ARRIBA: el barrido al cielo (uno por salto; el reverso de la estocada en picado).
        // Va antes que los golpes según la cámara: al subir la mirada de golpe para apuntar arriba saldría el tajo en diagonal
        if (sword && AirRisingController.wants(player)) {
            startSingle(player, Combo.SKY_SWEEP.id);
            return;
        }
        // MANDA LA MIRADA: en el suelo, mirando arriba o abajo, sale el combo de esa dirección, sin que haga falta un enemigo derribado. Va
        // antes que el gesto de la cámara y que los golpes de correr
        int direction = lookDirection(player);
        if (state == State.IDLE && ticks >= recoveryUntil && direction != 0 && player.onGround()) {
            startStep(player, lookCombo(player, direction), 0);
            return;
        }
        // REMATE AL SUELO (con los ataques según la mirada apagados): en el suelo, mirando bastante ABAJO (groundComboDegrees) con un enemigo DERRIBADO o tirado delante: el combo de
        // remates de lo que se lleva en la mano (golpes del arma mezclados con patadas y pisotones). Sin nadie tirado delante, mirar abajo
        // sigue dando el golpe hacia abajo de siempre (y picar bloques sigue picando: esto solo llega si el clic es un ataque)
        if (state == State.IDLE && ticks >= recoveryUntil && player.onGround() && Config.GROUND_COMBOS.get()
                && player.getXRot() >= Config.GROUND_COMBO_DEGREES.get() && groundTarget(player) != null) {
            startStep(player, Combo.ground(currentKind(player), Styles.local()).id, 0);
            return;
        }
        // Moviendo rápido la cámara al atacar: el primer golpe sigue esa dirección (el 100 % de las veces)
        // (en el aire con las manos también: así tras el doble salto se puede dirigir el golpe, y la pisada en diagonal queda para mirar al frente)
        boolean airFree = !player.onGround() && !player.isInWater() && !player.onClimbable() && !player.getAbilities().flying
                && !MovementsCompat.isBusyInAir();
        if (state == State.IDLE && ticks >= recoveryUntil && (player.onGround() || sword || airFree)) {
            int flick = flickCombo(player, sword);
            if (flick >= 0) {
                startSingle(player, flick);
                return;
            }
        }
        // Con espada en el aire (sin el combo): mirando arriba, el tajo al cielo; si no, el tajo en diagonal. (Mirando bastante
        // abajo es la estocada en picado, que ya salió en onInteraction; y tras correr y saltar, la estocada del salto)
        if (sword && !player.onGround() && !player.isInWater() && !player.onClimbable() && !player.getAbilities().flying) {
            if (direction > 0) {
                startSingle(player, Combo.SWORD_UP.id);
                return;
            }
            // (el primero del salto es el tajo en diagonal; los siguientes, un combo de verdad: así no se repite siempre el mismo)
            if (Config.AIR_SLASH.get() && (devSlowAir || lastCombo != Combo.SWORD_AIR.id || ticks - stepStartedAt > 20)) {
                startSingle(player, Combo.SWORD_AIR.id);
                return;
            }
        }
        // En el aire con los puños: martillazo SOLO si se cae desde suficiente altura (y es lo único que hace rebotar). Si no, el
        // golpe es el normal: el combo de puñetazos o, con el estilo ágil, la patada giratoria de frente. Así se puede seguir
        // encadenando golpes sin rebotar (con espada, el combo sale igual en el aire)
        if (!player.onGround() && !sword) {
            // En el agua, trepando o agarrado a una pared (Comfy's Movements) no se golpea
            if (player.isInWater() || player.onClimbable() || MovementsCompat.isBusyInAir()) {
                return;
            }
            if (!player.getAbilities().flying && player.fallDistance >= Config.AIR_SMASH_MIN_FALL.get() && tryAirSmash(player)) {
                return;
            }
        }
        // Con espada, corriendo (sin tener que correr un rato): siempre una estocada directa al frente con un empuje mínimo que se va
        // frenando mientras termina el golpe, con el aro de las estocadas (no la estela de los tajos). Solo desde el suelo (saltando
        // tras correr, lo que sale es la estocada del salto: JumpStabController)
        if (sword && state == State.IDLE && player.onGround() && player.isSprinting() && ticks >= recoveryUntil) {
            sprintTicks = 0;
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            if (flat.lengthSqr() > 1.0E-4) {
                runLungeDir = flat.normalize();
                runLungeSpeed = RUN_LUNGE_SPEED;
            }
            // (con escudo en la otra mano: la carga con el escudo por delante, que arrolla y empuja mucho)
            if (Config.SHIELD_COMBOS.get() && hasShield(player)) {
                runLungeSpeed = RUN_LUNGE_SPEED * 1.4;
                startSingle(player, Combo.SHIELD_RUSH.id);
                return;
            }
            // (con los dos estilos de espada: el tajo al pasar; si no, la estocada de siempre)
            startSingle(player, SwordStyle.on(player) ? Combo.SWORD_RUN_CUT.id : Combo.SWORD_RUN.id);
            return;
        }
        // Corriendo el tiempo suficiente: patada voladora (si no, el clic es un golpe normal del combo). Solo desde el suelo
        if (!sword && state == State.IDLE && player.onGround() && player.isSprinting() && Config.DROPKICK.get() && dropkickReady() && ticks >= recoveryUntil) {
            sprintTicks = 0;
            startSpecial(player, Strike.DROPKICK);
            return;
        }
        // Mirando bastante hacia arriba o hacia abajo (en el suelo): el golpe de esa dirección en vez del siguiente del combo
        // A punto de rematar un combo: el remate es el de la mirada (no empieza otro combo)
        if (state == State.STRIKING && !comboBroken && AirComboClient.finisher(player, combo, step + 1) >= 0) {
            if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                advance(player);
            } else {
                queued = true;
                queuedCombo = -1;
            }
            return;
        }
        // En mitad de un combo de mirar arriba o abajo: si se sigue mirando ahí, los clics siguen ese combo; si la mirada cambia, el golpe
        // siguiente ya es el de la dirección nueva
        int going = state == State.STRIKING && Combo.byId(combo) != null ? Combo.byId(combo).look() : 0;
        if (going != 0 && player.onGround()) {
            if (direction == -going || direction == 0 && !stillLooking(player, going)) {
                startSingle(player, direction != 0 ? lookCombo(player, direction) : pickCombo(currentKind(player)));
                return;
            }
        } else if (going == 0 && direction != 0 && (player.onGround() || (!sword && !player.isInWater()))) {
            startSingle(player, lookCombo(player, direction));
            return;
        }
        switch (state) {
            case IDLE -> {
                if (ticks >= recoveryUntil) {
                    // Estilo ágil en el aire (sin la altura del martillazo): la patada giratoria de frente, que se puede repetir
                    boolean airKick = !player.onGround() && currentKind(player) == Strike.Kind.FIST
                            && Styles.local() == Strike.Style.AGILE;
                    startStep(player, airKick ? Combo.AGILE_AIR_KICK.id : pickCombo(currentKind(player)), 0);
                }
            }
            case SPECIAL -> {
            }
            case STRIKING -> {
                if (comboBroken || Strike.isLast(combo, step)) {
                    return;
                }
                if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                    advance(player);
                } else {
                    queued = true;
                    queuedCombo = -1;
                }
            }
            case GUARDING -> {
            }
        }
    }

    // El enemigo derribado o tirado que hay delante, al alcance de un remate al suelo (null = ninguno). Delante = no más de 60° a cada
    // lado de hacia donde se mira
    static LivingEntity groundTarget(LocalPlayer player) {
        double reach = (currentKind(player) == Strike.Kind.SWORD ? Config.SWORD_REACH.get() : Config.FIST_REACH.get()) + 1.0;
        Vec3 look = player.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        if (flat.lengthSqr() < 1.0E-4) {
            // (mirando justo abajo: vale lo que tenga a los pies, hacia donde mira el cuerpo)
            double yaw = Math.toRadians(player.getYRot());
            flat = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        }
        flat = flat.normalize();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity entity : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach, 1.5, reach),
                e -> e != player && e.isAlive() && com.comfyghoster.comfyscombat.Knockdown.isDown(e))) {
            Vec3 to = entity.position().subtract(player.position());
            Vec3 toFlat = new Vec3(to.x, 0.0, to.z);
            double dist = toFlat.length();
            if (dist > reach || Math.abs(to.y) > 1.5) {
                continue;
            }
            if (dist > 0.6 && toFlat.normalize().dot(flat) < 0.5) {
                continue;
            }
            if (dist < bestDist) {
                bestDist = dist;
                best = entity;
            }
        }
        return best;
    }

    // Atacando nadando: el combo del agua que toca (a mano, ágil o con espada). El primer golpe tras un dash nadando se "arma" para enganchar
    // al enemigo que alcance (el servidor lo decide). Seguido, encadena los golpes del combo como en la superficie
    static void waterClick(LocalPlayer player, boolean sword) {
        int id = sword ? Combo.WATER_SWORD.id : Styles.local() == Strike.Style.AGILE ? Combo.WATER_AGILE.id : Combo.WATER_FIST.id;
        switch (state) {
            case IDLE -> {
                if (ticks >= recoveryUntil) {
                    if (Config.WATER_LATCH.get() && !WaterLatch.active() && MovementsCompat.takeSwimDash()) {
                        send(FistAction.LATCH_ARM, 0, 0);
                    }
                    startStep(player, id, 0);
                }
            }
            case STRIKING -> {
                if (comboBroken || Strike.isLast(combo, step)) {
                    return;
                }
                if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                    startStep(player, combo, step + 1);
                } else {
                    queued = true;
                    queuedCombo = -1;
                }
            }
            default -> {
            }
        }
    }

    // Un golpe suelto (según hacia dónde se mira, o el tajo en el aire): sale ya si se puede encadenar, o en cuanto se pueda
    // (queda en cola). Tras el último golpe de un combo, o tras otro golpe suelto, hay que esperar la pausa, como siempre
    static void startSingle(LocalPlayer player, int single) {
        switch (state) {
            case IDLE -> {
                if (ticks >= recoveryUntil) {
                    startStep(player, single, 0);
                }
            }
            case STRIKING -> {
                if (comboBroken || Strike.isLast(combo, step)) {
                    return;
                }
                if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                    startStep(player, single, 0);
                } else {
                    queued = true;
                    queuedCombo = single;
                }
            }
            default -> {
            }
        }
    }

    // Lo pregunta el giro de espada cuando se mantiene el botón: si hay un golpe a medias, se deja acabar su animación y se
    // corta el combo, para empezar a cargar. true si ya se puede cargar
    static boolean readyForCharge() {
        if (state == State.STRIKING && ticks - stepStartedAt >= lengthOf(Strike.of(combo, step))) {
            state = State.IDLE;
            queued = false;
        }
        return state == State.IDLE && ticks >= bounceFlipUntil;
    }

    static void startStep(LocalPlayer player, int newCombo, int newStep) {
        // Con el hacha, los gestos de espada (mirar arriba o abajo, en el aire, tras correr, cubierto...) dan los golpes del hacha
        if (newStep == 0 && com.comfyghoster.comfyscombat.Swords.isAxe(player.getMainHandItem()) && currentKind(player) == Strike.Kind.SWORD) {
            newCombo = Strike.forAxe(newCombo);
        }
        // Con pico, pala, azada o el escudo en la mano: los gestos de espada dan su golpe suelto; lo demás (los combos de espada), uno de los
        // suyos del sorteo
        com.comfyghoster.comfyscombat.Weapons.Weapon held = com.comfyghoster.comfyscombat.Weapons.of(player.getMainHandItem());
        if (newStep == 0 && held != null && (held.isTool() || held == com.comfyghoster.comfyscombat.Weapons.Weapon.SHIELD
                || held == com.comfyghoster.comfyscombat.Weapons.Weapon.MACE || held == com.comfyghoster.comfyscombat.Weapons.Weapon.TRIDENT
                || held == com.comfyghoster.comfyscombat.Weapons.Weapon.BOOK)
                && currentKind(player) == Strike.Kind.SWORD) {
            Combo asked = Combo.byId(newCombo);
            Combo own = asked == null ? null : asked.forWeapon(held);
            if (own == null || (own == Combo.SHIELD_SMASH && player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem()))) {
                own = toolCombo(player, held);
            }
            newCombo = own.id;
        }
        Strike strike = Strike.of(newCombo, newStep);
        stepConnected = false;
        comboBroken = false;
        if (newCombo == Combo.BACK_KICK.id || newCombo == Combo.FORWARD_FLIP.id) {
            // La voltereta suelta no enlaza nada: bloqueo de ataque hasta que acabe (más unos ticks), sin cola ni ventana de remate
            backKickLockUntil = ticks + strike.length + 8;
            followUpUntil = Long.MIN_VALUE / 2;
            backflipFinisherAt = Long.MIN_VALUE / 2;
        }
        if (newCombo == Combo.FORWARD_FLIP.id) {
            // Hacia delante: sin atacar hasta tocar el suelo
            flipLock = true;
            flipStartedAt = ticks;
        }
        state = State.STRIKING;
        combo = newCombo;
        step = newStep;
        stepStartedAt = ticks;
        // (lo anima Punchy Moves: el siguiente golpe espera a que su animación haya hecho el golpe)
        punchyPaced = PunchyCompat.modeFor(player, strike, newCombo) == PunchyCompat.Mode.PUNCHY;
        queued = false;
        queuedCombo = -1;
        if (newStep == 0) {
            lastCombo = newCombo;
        }
        // A quién va el golpe: el enemigo fijado o, si no hay, el mejor que tenga delante (el servidor lo comprueba). Se decide
        // ANTES de animarlo: los golpes rectos apuntan a él (el brazo y la estela van a su pecho)
        LivingEntity aim = strikeTarget(player);
        // Enganchado: todos los golpes van al enemigo que se tiene agarrado
        if (WaterLatch.target() != null) {
            aim = WaterLatch.target();
        }
        if (aim == null) {
            aim = AirComboClient.chase(player, newCombo, newStep);
        }
        strikeAim = aim == null ? -1 : aim.getId();
        nextImpact = 0;
        // Animación, estela y voz van JUNTAS: si el golpe no se puede ver, no se da
        if (!FistAnimator.playStrike(player, strike, newCombo, newStep)) {
            state = State.IDLE;
            return;
        }
        StrikeVoice.play();
        if (strike == Strike.BACKFLIP_KICK && Strike.isBackflipFinisher(newCombo)) {
            backflipFinisherAt = ticks;
        }
        if (newCombo == Combo.FORWARD_FLIP.id) {
            forwardFlipHop(player);
        } else if (strike == Strike.BACKFLIP_KICK) {
            backflipHop(player);
        }
        send(FistAction.STRIKE, newCombo, newStep, strikeAim);
        // El barrido al cielo: gastado hasta el suelo y el saltito hacia arriba
        if (newCombo == Combo.SKY_SWEEP.id) {
            AirRisingController.onStart(player);
        }
        // Golpeando en el aire a alguien que también está en el aire: se le persigue mientras dura el golpe (chaseInAir)
        if (Config.JUGGLE_CHASE.get() && !player.onGround() && aim != null && !aim.onGround()
                && player.distanceTo(aim) <= CHASE_MAX_RANGE) {
            chaseTarget = aim.getId();
            chaseUntil = ticks + strike.length;
        }
        planStep(player, strike, aim);
        AirComboClient.onStrike(player, newCombo, newStep, strike, aim);
    }

    // Corta el combo o la guardia (esquivar, coger un arma...): la animación se va (de golpe si se esquiva) y los demás
    // dejan de verla
    static void cancel(LocalPlayer player, boolean instantly) {
        boxing = false;
        state = State.IDLE;
        queued = false;
        stepDistance = 0.0;
        if (instantly) {
            FistAnimator.stopNow(player);
        } else {
            FistAnimator.stop(player);
        }
        send(FistAction.GUARD_STOP, 0, 0);
    }

    // El golpe en curso lo anima Punchy Moves (PunchyCompat): no encadena el siguiente hasta que su animación ha hecho el golpe
    static boolean punchyPaced;

    // Desde qué tick de este golpe se puede lanzar el siguiente, y cuándo acaba (con Punchy, no antes de su ritmo)
    static int chainOf(Strike strike) {
        LocalPlayer self = Minecraft.getInstance().player;
        int chain = self != null && !self.onGround() && !devSlowAir ? strike.airChainTick() : strike.chainTick();
        return punchyPaced ? Math.max(chain, PunchyCompat.paceTicks(strike)) : chain;
    }

    static int lengthOf(Strike strike) {
        return punchyPaced ? Math.max(strike.length, PunchyCompat.paceTicks(strike)) : strike.length;
    }

    static void send(FistAction action, int sentCombo, int sentStep) {
        send(action, sentCombo, sentStep, -1);
    }

    static void send(FistAction action, int sentCombo, int sentStep, int target) {
        PacketDistributor.sendToServer(new FistPayload(action.ordinal(), sentCombo, sentStep, target));
    }

    // Solo para la herramienta de pruebas (DevAnimShot): lanzar un golpe de un combo como si se hubiera hecho clic
    static void devStrike(LocalPlayer player, int devCombo, int devStep) {
        recoveryUntil = 0;
        startStep(player, devCombo, devStep);
    }

    // ¿Está golpeando o cubriéndose? (para quien lo necesite preguntar)
    public static boolean isBusy() {
        return state != State.IDLE || PlungeController.isActive() || MaceDive.isBusy();
    }

    // Tu jugador es otro (reapareció o cambió de dimensión): si había un golpe, la guardia o un picado a medias, se le dice al servidor que
    // se acabó (lo llama ClientReset antes de poner a cero los picados)
    static void onNewPlayer() {
        if (isBusy() || JumpStabController.isActive()) {
            send(FistAction.GUARD_STOP, 0, 0);
        }
        reset();
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        state = State.IDLE;
        boxing = false;
        queued = false;
        queuedCombo = -1;
        airAgain = false;
        comboBroken = false;
        evading = false;
        punchyPaced = false;
        flipLock = false;
        strikeAim = -1;
        stepDistance = 0.0;
        runLungeSpeed = 0.0;
        chaseTarget = -1;
        chaseUntil = 0;
        backKickLockUntil = Long.MIN_VALUE / 2;
        bounceFlipUntil = Long.MIN_VALUE / 2;
        followUpUntil = Long.MIN_VALUE / 2;
        hammerUntil = Long.MIN_VALUE / 2;
        diagonalUntil = Long.MIN_VALUE / 2;
        AirComboClient.reset();
        lastCombo = -1;
        useHeldTicks = 0;
        attackReleased = true;
        betterCombatDisabled = false;
        airSmashReady = true;
        airLocked = false;
        airFinal = false;
        hammerFollowUp = false;
        plungeChain = false;
    }

    // ¿No puede golpear ahora (durante el martillazo, o tras el último remate del salto)?
    public static boolean isAirLocked(LocalPlayer player) {
        return airLocked && player != null && !player.onGround();
    }

    // ¿Ya no le queda ningún remate hasta tocar el suelo? Entonces el personaje parpadea (AirLockBlink)
    public static boolean isAirBlinking(LocalPlayer player) {
        return airLocked && airFinal && player != null && !player.onGround();
    }
}
