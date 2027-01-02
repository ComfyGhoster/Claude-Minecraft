package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.ServerStrikes.*;
import static com.comfyghoster.comfyscombat.ServerGuard.*;
import static com.comfyghoster.comfyscombat.Juggle.*;
import static com.comfyghoster.comfyscombat.ServerWaterLatch.*;
import static com.comfyghoster.comfyscombat.AirBounce.*;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;



// El combate a mano en el servidor, que es quien decide los golpes:
// - cada golpe que avisa el cliente se comprueba (que siga el orden del combo y no llegue antes de tiempo) y se programa
//   para el tick del impacto de su animación; entonces golpea, aturde, empuja y, la patada, lanza por los aires
// - la guardia de boxeo quita parte del daño de lo que llega por delante; levantada justo a tiempo, lo bloquea entero y
//   aturde al atacante (bloqueo perfecto)
// - los aturdidos no se mueven y sus golpes no hacen daño
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerFists {
    // Margen (ticks) que se perdona en los tiempos: los mensajes no siempre llegan con el mismo retraso
    static final int SLACK_TICKS = 3;

    // Golpe esperando a su tick de impacto
    // "index" = cuál de los impactos del golpe es (la ráfaga de esgrima tiene seis)
    // "target" = la id del objetivo que señaló el cliente (-1 si ninguno)
    private record Pending(ServerPlayer player, Strike strike, int combo, int step, int dueTick, int index, int target) {
    }

    // (lo que se recuerda de cada jugador está en FightState)
    // Lo mínimo entre dos estocadas de salto
    static final int JUMP_STAB_MIN_GAP_TICKS = 8;
    // Invulnerable durante la estocada del salto: en el aire, como mucho este rato (por si no llega el aviso de que tocó el suelo); tras
    // clavarla, lo que dura la animación (tumbado y levantándose) y un margen
    static final int JUMP_STAB_AIR_SHIELD_TICKS = 40;
    static final int JUMP_STAB_LAND_SHIELD_SLACK = 4;
    // Lo que se perdona en la espera entre estocadas (retrasos de la red y pausas de impacto)
    private static final int JUMP_STAB_GAP_SLACK = 10;
    // Lo más que puede durar una estocada en el aire (el cliente la da por perdida a los 100)
    private static final int JUMP_STAB_MAX_AIR_TICKS = 120;
    // Hasta dónde se avisa a otro jugador de que le viene un golpe (bloques)
    private static final double CUE_RANGE = 16.0;

    static final List<Pending> PENDING = new ArrayList<>();

    private ServerFists() {
    }

    // ¿Puede usar el combate a mano? (activado y con la mano vacía o algo que no es un arma)
    public static boolean canUse(Player player) {
        return Fists.fightsWith(player.getMainHandItem()) && player.isAlive() && !player.isSpectator() && !Downed.isDowned(player);
    }

    // Sin daño de caída hasta volver a tocar el suelo (lo usa la patada giratoria lanzada hacia arriba)
    static void markSafeLanding(ServerPlayer player) {
        player.resetFallDistance();
        FightState.of(player).safeLanding = player.server.getTickCount();
    }

    // ¿Puede dar golpes de este tipo con lo que lleva en la mano? (puños: canUse; espada: lleva una espada)
    static boolean canUse(Player player, Strike.Kind kind) {
        if (!player.isAlive() || player.isSpectator() || Downed.isDowned(player)) {
            return false;
        }
        return Fists.kindOf(player.getMainHandItem()) == kind;
    }

    // Lo mínimo entre dos estocadas de salto: el rato tumbado y la espera de la config (lo mismo que cuenta el cliente), con margen
    private static int jumpStabGap() {
        return Math.max(JUMP_STAB_MIN_GAP_TICKS, Config.toTicks(Config.JUMP_STAB_RECOVERY_SECONDS.get())
                + Config.toTicks(Config.JUMP_STAB_COOLDOWN_SECONDS.get()) - JUMP_STAB_GAP_SLACK);
    }

    // Los ataques que no se pueden empezar estando derribado (Tumble); el cliente tampoco los deja
    private static boolean startsAttack(FistAction action) {
        return switch (action) {
            case STRIKE, JUMP_STAB_START, PLUNGE_START, AIR_SMASH, DROPKICK, SLIDE_KICK, DIVE_KICK -> true;
            default -> false;
        };
    }

    public static void handle(ServerPlayer player, FistAction action, int combo, int step, int target) {
        int now = player.server.getTickCount();
        if (startsAttack(action) && Tumble.isTumbling(player)) {
            return;
        }
        switch (action) {
            case STRIKE -> {
                Strike strike = Strike.of(combo, step);
                // (las patadas y pisotones de los remates al suelo valen con cualquier cosa en la mano, como la barrida)
                if (strike == null || !(strike.isGroundKick() ? canPlunge(player) : canUse(player, strike.kind))
                        || player.hasEffect(ModEffects.STUNNED) || !inTime(player, combo, step, now)) {
                    return;
                }
                // Los remates al suelo, si están activados
                if (Combo.byId(combo) != null && Combo.byId(combo).isGround() && !Config.GROUND_COMBOS.get()) {
                    return;
                }
                // Con hacha, solo sus combos (y la carga con escudo, que no usa la hoja); con espada, ninguno de hacha
                // (el barrido al cielo en el aire vale con las dos)
                // (y lo mismo con el pico, la pala, la azada y el escudo en la mano: cada uno, solo los suyos)
                if (strike.kind == Strike.Kind.SWORD && (Combo.byId(combo) == null
                        || !Combo.byId(combo).allowedWith(Weapons.of(player.getMainHandItem())))) {
                    return;
                }
                // La puerta: no con el escudo en espera (ya se rompió hace poco y se está recuperando)
                if (Strike.SHIELD_DOOR == strike && player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())) {
                    return;
                }
                // El barrido al cielo: solo en el aire mirando arriba, y uno por salto (AirRising lo comprueba)
                if (combo == Combo.SKY_SWEEP.id && !AirRising.accept(player, now)) {
                    return;
                }
                // A mano, solo valen los combos del estilo que lleva el jugador (el cliente elige, el servidor comprueba)
                if (strike.kind == Strike.Kind.FIST && !Strike.isUniversal(combo) && Strike.styleOf(combo) != Styles.of(player)) {
                    return;
                }
                // Los de la guardia con espada y los de escudo: si están activados, y los de escudo solo con un escudo en la otra mano que no
                // esté en espera
                if (Strike.isSwordGuard(combo) && !Config.SWORD_GUARD_COMBOS.get()) {
                    return;
                }
                if (Strike.needsShield(combo) && (!Config.SHIELD_COMBOS.get() || !hasShield(player)
                        || player.getCooldowns().isOnCooldown(player.getOffhandItem().getItem()))) {
                    return;
                }
                FightState.of(player).lastStrike = new FightState.LastStrike(combo, step, now);
                // (los combos de boxeo y los de la guardia con espada o escudo se dan cubierto: la guardia sigue. Con los dos estilos de
                // espada, la esgrima también se da desde la guardia: si se empieza cubierto, la guardia sigue)
                boolean fencingFromGuard = Config.SWORD_STANCE_STYLE.get() && isGuarding(player) && Combo.byId(combo) != null
                        && Combo.byId(combo).isFencing();
                if (!Strike.keepsGuard(combo) && !fencingFromGuard) {
                    stopGuard(player);
                }
                if (strike == Strike.DASH_SLASH) {
                    FightState.of(player).heavyMoveUntil = now + strike.length + 4;
                }
                for (int i = 0; i < strike.impactCount(); i++) {
                    PENDING.add(new Pending(player, strike, combo, step, now + strike.impactTick(i), i, target));
                }
                // Contra otro jugador: el destello del parry en tu arma, en su pantalla (Parry.cue)
                if (target >= 0 && player.serverLevel().getEntity(target) instanceof ServerPlayer victim
                        && player.distanceToSqr(victim) <= CUE_RANGE * CUE_RANGE) {
                    Parry.cue(player, victim, strike.impactTick(0));
                }
                broadcast(player, FistAction.STRIKE, combo, step, target);
            }
            case GUARD_START -> {
                Integer lock = FightState.of(player).guardLockUntil;
                // (la guardia vale a puñetazos y con espada)
                if (!canPlunge(player) || (lock != null && now < lock)) {
                    return;
                }
                // (levantar la guardia no gasta cargas de parry, y con 0 cargas también se levanta: sirve para el parry; ParryCharges)
                // Cubrirse corta el combo: el golpe que iba en camino ya no llega
                PENDING.removeIf(pending -> pending.player() == player);
                Integer previous = FightState.of(player).lastGuardStart;
                FightState.of(player).guard = new FightState.Guard(now, previous == null ? Integer.MIN_VALUE / 2 : previous);
                FightState.of(player).lastGuardStart = now;
                broadcast(player, FistAction.GUARD_START, 0, 0);
            }
            case GUARD_STOP -> {
                stopGuard(player);
                MaceBounce.cancel(player);
                broadcast(player, FistAction.GUARD_STOP, 0, 0);
            }
            case JUMP_STAB_START -> {
                // Pose de lanzar la espada hacia delante en el salto: solo se avisa a los demás para que la vean
                if (Config.JUMP_STAB.get() && canUse(player, Strike.Kind.SWORD) && !player.hasEffect(ModEffects.STUNNED)) {
                    stopGuard(player);
                    // La invulnerabilidad, solo en el aire y pasada la espera desde la última (si no, repitiendo el mensaje sería eterna)
                    FightState fight = FightState.of(player);
                    // (una anterior que no llegó a clavarse, cancelada al caer al agua por ejemplo, caduca sola)
                    if (!player.onGround() && (fight.jumpStabStart == null || now - fight.jumpStabStart > JUMP_STAB_AIR_SHIELD_TICKS * 2)
                            && (fight.lastJumpStab == null || now - fight.lastJumpStab >= jumpStabGap())) {
                        fight.jumpStabShieldUntil = now + JUMP_STAB_AIR_SHIELD_TICKS;
                    }
                    fight.jumpStabStart = now;
                    broadcast(player, action, 0, 0);
                    // El grito del gran giro al lanzar la espada (Comfy's Voice, si está)
                    VoiceCompat.spinAttack(player, true);
                }
            }
            case JUMP_STAB_LAND -> {
                // La estocada al caer: se programa para el tick del impacto, igual que los demás golpes
                Integer last = FightState.of(player).lastJumpStab;
                Integer started = FightState.of(player).jumpStabStart;
                FightState.of(player).jumpStabStart = null;
                // (solo si la empezó antes, y no más seguidas de lo que deja la espera)
                if (!Config.JUMP_STAB.get() || !canUse(player, Strike.Kind.SWORD) || player.hasEffect(ModEffects.STUNNED)
                        || started == null || now - started > JUMP_STAB_MAX_AIR_TICKS
                        || (last != null && now - last < jumpStabGap())) {
                    return;
                }
                FightState.of(player).lastJumpStab = now;
                FightState.of(player).jumpStabShieldUntil = now + Strike.JUMP_STAB.length + JUMP_STAB_LAND_SHIELD_SLACK;
                FightState.of(player).lastStrike = null;
                stopGuard(player);
                PENDING.add(new Pending(player, Strike.JUMP_STAB, -1, -1, now + Strike.JUMP_STAB.impact, 0, -1));
                broadcast(player, action, 0, 0);
            }
            case MACE_DIVE, MACE_DIVE_SWING -> {
                // (para que los demás vean la pose; el golpe lo deciden MACE_DIVE_HIT y MACE_DIVE_LAND)
                if (action == FistAction.MACE_DIVE ? MaceBounce.start(player) : MaceBounce.canDive(player)) {
                    stopGuard(player);
                    broadcast(player, action, 0, 0);
                }
            }
            case MACE_DIVE_TURN -> {
                if (MaceBounce.turn(player)) {
                    broadcast(player, action, 0, 0);
                }
            }
            case MACE_DIVE_HIT -> MaceBounce.hit(player);
            case MACE_DIVE_LAND -> {
                if (MaceBounce.land(player)) {
                    broadcast(player, action, 0, 0);
                }
            }
            case PLUNGE_START -> {
                // Empieza a caer clavando la espada: sin daño de caída por la zambullida, y los demás ven la pose
                // (solo desde el aire, como en el cliente)
                Integer last = FightState.of(player).lastPlunge;
                if (!Config.PLUNGE.get() || player.onGround() || !canPlunge(player) || player.hasEffect(ModEffects.STUNNED)
                        || (last != null && now - last < PLUNGE_MIN_GAP_TICKS) || (FightState.of(player).airFinisher != null)) {
                    return;
                }
                // Con el pie (a mano) es la patada martillo: abre la cadena (si acierta, queda la patada en diagonal). Con espada, un solo golpe
                FightState.of(player).airFinisher = Fists.kindOf(player.getMainHandItem()) == Strike.Kind.SWORD ? AIR_DONE : HAMMER_USED;
                FightState.of(player).lastPlunge = now;
                FightState.of(player).plungeStart = now;
                FightState.of(player).heavyMoveUntil = now + PLUNGE_MAX_TICKS;
                FightState.of(player).lastStrike = null;
                stopGuard(player);
                FightState.of(player).safeLanding = now;
                broadcast(player, action, 0, 0);
            }
            case PLUNGE_LAND -> {
                // Llegó abajo (al suelo o a lo que tenía debajo): el golpe
                Integer started = FightState.of(player).plungeStart;
                FightState.of(player).plungeStart = null;
                // (al clavarla aún queda un instante agachado)
                FightState.of(player).heavyMoveUntil = now + 10;
                if (started == null || now - started > PLUNGE_MAX_TICKS || !canPlunge(player)
                        || player.hasEffect(ModEffects.STUNNED)) {
                    return;
                }
                // Si acertó, rebota: los demás le ven otra vez subido a la espada (la pose de caer); si no, clavándola en el suelo
                boolean hit = plunge(player);
                broadcast(player, hit ? FistAction.PLUNGE_START : action, 0, 0);
            }
            case AIR_SMASH, DROPKICK, SLIDE_KICK, DIVE_KICK -> {
                Strike strike = switch (action) {
                    case AIR_SMASH -> Strike.AIR_SMASH;
                    case DROPKICK -> Strike.DROPKICK;
                    case SLIDE_KICK -> Strike.SLIDE_KICK;
                    default -> Strike.DIVE_KICK;
                };
                // (la barrida y la patada en picado valen también con espada en la mano; el martillazo y la voladora, solo a mano)
                boolean legMove = strike == Strike.SLIDE_KICK || strike == Strike.DIVE_KICK;
                boolean enabled = switch (action) {
                    case AIR_SMASH -> Config.AIR_SMASH.get();
                    case DROPKICK -> Config.DROPKICK.get();
                    default -> true;
                };
                if (!(legMove ? canPlunge(player) : canUse(player)) || player.hasEffect(ModEffects.STUNNED) || !enabled) {
                    return;
                }
                // La cadena de remates en el aire (ver AIR_FINISHER): un martillazo por salto, y la pisada en diagonal (Strike.DIAGONAL_STOMP_VARIANT) solo como
                // remate de un martillazo que acertó (o suelta, si aún no se usó ninguno). El trompo hacia arriba tras el doble salto (también
                // DIVE_KICK) no cuenta: después se puede rematar
                boolean hammer = strike == Strike.AIR_SMASH;
                boolean diagonal = strike == Strike.DIVE_KICK && combo == Strike.DIAGONAL_STOMP_VARIANT;
                Integer stage = FightState.of(player).airFinisher;
                if (!player.onGround() && stage != null && (hammer || (diagonal && stage != HAMMER_BOUNCED_STAGE))) {
                    return;
                }
                Integer last = FightState.of(player).lastSpecial;
                if (last != null && now - last < strike.chainTick() - SLACK_TICKS) {
                    return;
                }
                FightState.of(player).lastSpecial = now;
                if (!player.onGround() && (hammer || diagonal)) {
                    FightState.of(player).airFinisher = hammer ? HAMMER_USED : AIR_DONE;
                }
                // Estos golpes dejan abierto a quien los hace: recibe menos daño mientras dura el golpe
                if (legMove || strike == Strike.DROPKICK) {
                    FightState.of(player).heavyMoveUntil = now + strike.length + 4;
                }
                if (strike == Strike.DIVE_KICK) {
                    if (combo == Strike.DIAGONAL_STOMP_VARIANT) {
                        FightState.of(player).diagonalStomp = now;
                    } else {
                        FightState.of(player).diagonalStomp = null;
                    }
                    // Cae en picado: sin daño de caída hasta volver a tocar el suelo
                    player.resetFallDistance();
                    FightState.of(player).safeLanding = now;
                }
                // Corta el combo que llevara (el siguiente clic en el suelo empieza uno nuevo)
                FightState.of(player).lastStrike = null;
                stopGuard(player);
                PENDING.add(new Pending(player, strike, -1, -1, now + strike.impact, 0, -1));
                // (En el combo va el estilo, para que los demás vean el martillazo o el golpe con las dos piernas)
                broadcast(player, action, action == FistAction.DIVE_KICK ? (combo == Strike.DIAGONAL_STOMP_VARIANT ? Strike.DIAGONAL_STOMP_VARIANT : 0) : Styles.of(player).ordinal(), 0);
            }
            case LATCH_ARM -> {
                if (Config.WATER_LATCH.get() && player.isAlive() && player.isInWater() && !player.isSpectator()) {
                    FightState.of(player).latchArmed = now;
                }
            }
            case LATCH_RELEASE -> releaseLatch(player);
            case AIR_BOW_FLIP -> {
                // Solo un aviso para los demás (el retroceso lo mueve el cliente): que vean la voltereta, sin una ráfaga de avisos
                Integer last = FightState.of(player).lastAirBowFlip;
                if (player.isSpectator() || (last != null && now - last < 8)) {
                    return;
                }
                FightState.of(player).lastAirBowFlip = now;
                broadcast(player, action, 0, 0);
            }
            case BLOCK_PLACE -> {
                Integer last = FightState.of(player).lastBlockPlace;
                if (player.isSpectator() || (last != null && now - last < BLOCK_PLACE_MIN_GAP_TICKS)) {
                    return;
                }
                FightState.of(player).lastBlockPlace = now;
                broadcast(player, action, combo == 1 ? 1 : 0, 0);
            }
            case BLOCK_STRIKE -> {
                // Un golpe a mano a un bloque (picando): el gruñido de Comfy's Voice (ella misma lo espacia) y los demás lo ven.
                // Como mucho uno cada pocos ticks (los golpes más rápidos duran 6)
                Integer last = FightState.of(player).lastBlockStrike;
                if (player.isSpectator() || (last != null && now - last < BLOCK_STRIKE_MIN_GAP_TICKS)) {
                    return;
                }
                FightState.of(player).lastBlockStrike = now;
                VoiceCompat.blockStrike(player);
                broadcast(player, action, combo, 0);
            }
        }
    }

    // (colocar bloques: Minecraft deja poner uno cada 4 ticks manteniendo pulsado; clicando se puede ir algo más rápido)
    private static final int BLOCK_PLACE_MIN_GAP_TICKS = 2;

    // Lo mínimo entre dos golpes a un bloque (ticks)
    static final int BLOCK_STRIKE_MIN_GAP_TICKS = 4;

    // ¿Llega este golpe a su tiempo? El primero de un combo, cuando el anterior ya pudo encadenar (o pasó la pausa tras un
    // final); los siguientes, en orden y dentro de la ventana para seguir el combo
    static final int PUNCHY_PACE_ALLOWANCE = 17;

    static boolean inTime(ServerPlayer player, int combo, int step, int now) {
        FightState.LastStrike last = FightState.of(player).lastStrike;
        if (last == null) {
            return step == 0;
        }
        Strike previous = Strike.of(last.combo(), last.step());
        if (previous == null) {
            return step == 0;
        }
        int gap = now - last.tick();
        if (step == 0) {
            // (en el aire no hay pausa tras un final: ver FistController.flowInAir)
            int needed = !player.onGround() ? previous.airChainTick()
                    : Strike.isLast(last.combo(), last.step()) ? previous.length + Strike.RECOVERY_TICKS : previous.chainTick();
            return gap >= needed - SLACK_TICKS;
        }
        int window = Config.toTicks(Config.COMBO_WINDOW_SECONDS.get());
        // (con Punchy Moves animando los golpes, el cliente espera a su animación antes de encadenar: hasta 17 ticks por golpe)
        return last.combo() == combo && last.step() == step - 1
                && gap >= (player.onGround() ? previous.chainTick() : previous.airChainTick()) - SLACK_TICKS
                && gap <= Math.max(previous.length, PUNCHY_PACE_ALLOWANCE) + window + SLACK_TICKS * 2;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        int now = event.getServer().getTickCount();
        // Se copian los que tocan antes de golpear (golpear podría, en teoría, añadir otros a la lista)
        List<Pending> due = new ArrayList<>();
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext();) {
            Pending pending = it.next();
            if (now >= pending.dueTick()) {
                it.remove();
                due.add(pending);
            }
        }
        for (Pending pending : due) {
            ServerPlayer player = pending.player();
            // Si entretanto cogió algo en la mano, murió o le aturdieron, el golpe no llega
            // (las patadas de pierna, la barrida deslizándose y la patada en picado, valen con espada o a mano: son patadas, con su daño de
            // patada. Antes se comprobaba lo que se llevaba en la mano y, con lo "otro", el golpe se perdía sin hacer daño)
            boolean legMove = pending.strike() == Strike.SLIDE_KICK || pending.strike() == Strike.DIVE_KICK || pending.strike().isGroundKick();
            boolean allowed = legMove ? canPlunge(player) : canUse(player, pending.strike().kind);
            if (!player.isRemoved() && allowed && !player.hasEffect(ModEffects.STUNNED)) {
                AirCombo.combo = pending.combo();
                AirCombo.step = pending.step();
                if (!legMove && pending.strike().kind == Strike.Kind.SWORD) {
                    swordStrike(player, pending.strike(), pending.index(), pending.target());
                } else {
                    strike(player, pending.strike(), pending.target(), pending.index(), pending.combo());
                }
                AirCombo.combo = -1;
            }
        }
    }

    // La pausa de impacto también para los tiempos del que golpea: lo que le queda del golpe (otros impactos de la ráfaga o del
    // tajo en cruz) y el momento en que puede encadenar el siguiente llegan "ticks" más tarde, igual que en su pantalla
    static void delay(ServerPlayer player, int ticks) {
        if (ticks <= 0) {
            return;
        }
        for (java.util.ListIterator<Pending> it = PENDING.listIterator(); it.hasNext();) {
            Pending p = it.next();
            if (p.player() == player) {
                it.set(new Pending(p.player(), p.strike(), p.combo(), p.step(), p.dueTick() + ticks, p.index(), p.target()));
            }
        }
        FightState.LastStrike last = FightState.of(player).lastStrike;
        if (last != null) {
            FightState.of(player).lastStrike = new FightState.LastStrike(last.combo(), last.step(), last.tick() + ticks);
        }
        FightState fight = FightState.of(player);
        if (fight.lastSpecial != null) {
            fight.lastSpecial += ticks;
        }
        if (fight.lastJumpStab != null) {
            fight.lastJumpStab += ticks;
        }
    }

    static void hitEffects(ServerLevel level, LivingEntity target, Strike strike) {
        Vec3 center = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, strike.power == Strike.Power.NORMAL ? 6 : 14,
                0.25, 0.25, 0.25, 0.3);
        if (strike.power == Strike.Power.KICK) {
            // Polvo bajo el que sale volando
            level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 0.1, target.getZ(), 10, 0.3, 0.05, 0.3, 0.05);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.7f);
        }
    }

    // (los golpes no inmovilizan a nadie, ni jugadores ni mobs: empujan y repelen, pero quien los recibe sigue pudiendo moverse)
    static boolean isBoss(LivingEntity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    // Los monstruos aturdidos se quedan quietos de verdad: dejan de caminar, de tensar el arco y (los creepers) de hincharse.
    // Y si alguien con la caída protegida ya está en el suelo (o en el agua) sin haber caído, la protección se acaba
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            Integer since = FightState.of(player).safeLanding;
            if (since != null && player.server.getTickCount() - since > SAFE_LANDING_GRACE_TICKS
                    && ((player.onGround() && player.fallDistance == 0.0f) || player.isInWater())) {
                FightState.of(player).safeLanding = null;
            }
            return;
        }
        if (!(entity instanceof Mob mob) || !mob.hasEffect(ModEffects.STUNNED)) {
            return;
        }
        mob.getNavigation().stop();
        if (mob.isUsingItem()) {
            mob.stopUsingItem();
        }
        if (mob instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
    }

    // Los demás jugadores que le tienen a la vista ven su animación (él ya la ve en su pantalla)
    // Para el duelo con los mobs: en cuántos ticks llega el próximo impacto de un golpe de este jugador (-1 si no tiene ninguno en camino) y si
    // ese golpe es de espada. Los mobs lo miran para esquivar, cubrirse o chocar espadas con él
    // ¿Está cubierto con la guardia de Combat (puños o espada)?
    public static boolean isGuarding(ServerPlayer player) {
        return (FightState.of(player).guard != null);
    }

    public static int nextImpactIn(ServerPlayer player) {
        int now = player.server.getTickCount();
        int best = -1;
        for (Pending pending : PENDING) {
            if (pending.player() == player) {
                int in = pending.dueTick() - now;
                if (in >= 0 && (best < 0 || in < best)) {
                    best = in;
                }
            }
        }
        return best;
    }

    // Quita los golpes de este jugador que aún no han llegado (el duelo: chocó con otra espada y su golpe se detiene)
    public static void cancelPending(ServerPlayer player) {
        PENDING.removeIf(pending -> pending.player() == player);
    }

    // El jugador salió o reapareció (también los golpes del jugador de antes de morir: es otro objeto con el mismo nombre)
    static void forget(ServerPlayer player) {
        PENDING.removeIf(pending -> pending.player().getUUID().equals(player.getUUID()));
    }

    // Se cerró el servidor (o el mundo de un jugador)
    static void clear() {
        PENDING.clear();
    }

    // ---- Contraataque (riposte) y escudo
    // Acaba de bloquear un golpe: se apunta y se le avisa (su pantalla abre la ventana del contraataque)
    public static void noteBlocked(ServerPlayer player) {
        FightState.of(player).lastBlock = player.server.getTickCount();
        PacketDistributor.sendToPlayer(player, new FistAnimPayload(player.getId(), FistAction.BLOCKED.ordinal(), 0, 0));
    }

    // Rompe la guardia del golpeado: un jugador con escudo lo baja y no puede usarlo un rato; uno cubierto con la guardia de Combat la
    // baja y no puede volver a cubrirse. A los mobs no les hace nada
    public static void breakGuard(LivingEntity target) {
        // (0 = apagado; toTicks da siempre 1 como mínimo)
        if (Config.GUARD_BREAK_SECONDS.get() <= 0.0) {
            return;
        }
        int ticks = Config.toTicks(Config.GUARD_BREAK_SECONDS.get());
        if (target instanceof Player victim) {
            if (victim.isUsingItem() && victim.getUseItem().getItem() instanceof net.minecraft.world.item.ShieldItem) {
                victim.getCooldowns().addCooldown(victim.getUseItem().getItem(), ticks);
                victim.stopUsingItem();
                victim.level().broadcastEntityEvent(victim, (byte) 30);
            }
            if (victim instanceof ServerPlayer serverVictim && (FightState.of(serverVictim).guard != null)) {
                FightState.of(serverVictim).guardLockUntil = serverVictim.server.getTickCount() + ticks;
                stopGuard(serverVictim);
                broadcast(serverVictim, FistAction.GUARD_STOP, 0, 0);
                PacketDistributor.sendToPlayer(serverVictim, new FistAnimPayload(serverVictim.getId(), FistAction.GUARD_STOP.ordinal(), 0, 0));
            }
        }
    }

    static void broadcast(ServerPlayer player, FistAction action, int combo, int step) {
        broadcast(player, action, combo, step, -1);
    }

    // (target = a quién apunta el golpe: los demás ven el brazo y la estela ir hacia él)
    static void broadcast(ServerPlayer player, FistAction action, int combo, int step, int target) {
        PacketDistributor.sendToPlayersTrackingEntity(player, new FistAnimPayload(player.getId(), action.ordinal(), combo, step, target));
    }
}
