package com.comfyghoster.comfyscombat;

import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;

// Lo que el SERVIDOR recuerda del combate de cada jugador, todo junto (antes eran 21 mapas sueltos en ServerFists, uno por dato).
// Cada dato vale null cuando no hay nada que recordar. Los ticks son los del servidor (server.getTickCount()). Se olvida solo cuando el
// jugador sale del juego (el mapa es "débil": no retiene al jugador)
final class FightState {
    private static final Map<ServerPlayer, FightState> ALL = new WeakHashMap<>();

    // Último golpe aceptado de cada jugador (para comprobar el orden y los tiempos del siguiente)
    record LastStrike(int combo, int step, int tick) {
    }

    // Cuándo levantó la guardia y cuándo la levantó la vez anterior
    record Guard(int startTick, int previousStartTick) {
    }

    // El enganche en el agua (ServerWaterLatch): a quién, último golpe y cuándo empezó
    record Latch(int targetId, int lastHit, int startedAt) {
    }

    // ---- Golpes
    LastStrike lastStrike;
    // Quién ha acertado con la patada de voltereta de un combo (para rebotar al acabar sus dos impactos) y cuándo
    Integer backflipHit;
    // El último golpe a un bloque
    Integer lastBlockStrike;
    Integer lastBlockPlace;

    // ---- Guardia (ServerGuard)
    // La guardia levantada (null = bajada) y cuándo se levantó la última vez
    Guard guard;
    Integer lastGuardStart;
    // La guardia con los brazos como un escudo: golpes seguidos que ha bloqueado {cuántos, último tick} y hasta cuándo no puede volver a
    // cubrirse tras ceder
    int[] guardHits;
    Integer guardLockUntil;
    // Cuándo bloqueó por última vez (con la guardia o con el escudo): el contraataque que llega pronto hace más daño
    Integer lastBlock;
    // Cuándo pasó un poco de daño de un filo por la guardia a puño: ese golpe no empuja (ServerGuard)
    Integer chippedAt;

    // ---- Ataques especiales y en el aire (AirBounce)
    // Último martillazo o patada voladora
    Integer lastSpecial;
    // Acertó un martillazo o una patada voladora y no ha vuelto a tocar el suelo (sin daño de caída): desde cuándo
    Integer safeLanding;
    // Última estocada de salto (para que no se pueda repetir más rápido de lo que dura) y hasta cuándo es invulnerable durante ella
    Integer lastJumpStab;
    Integer jumpStabShieldUntil;
    // La que está en el aire (null = ninguna): solo se puede clavar una que haya empezado
    Integer jumpStabStart;
    // Está haciendo la pisada en diagonal (la patada en picado con Strike.DIAGONAL_STOMP_VARIANT): si acierta, rebota
    Integer diagonalStomp;
    // Hasta qué tick está haciendo un ataque pesado que lo deja abierto (barrida deslizándose, patada voladora, patada en picado,
    // barrido con dash, estocada en picado): recibe menos daño (heavyMoveDamageReduction)
    Integer heavyMoveUntil;
    // Estocada en picado: cuándo empezó la que está en marcha (para aceptar el golpe al llegar abajo) y la última
    Integer plungeStart;
    Integer lastPlunge;
    // Rebotes seguidos con el mazo sin tocar el suelo (MaceBounce)
    int maceBounces;
    // Mazazo en picado: cuándo empezó el que está en marcha (para aceptar el golpe, a un enemigo o al suelo)
    Integer maceDiveStart;
    // ...cuándo empezó a ponerse cabeza abajo, desde qué altura cae y cuándo amortiguó la caída el mazo
    Integer maceDiveTurn;
    double maceDiveFrom;
    Integer maceCushioned;
    // Los golpes martillo (la patada martillo y la estocada en picado) solo hacen rebotar UNA vez por salto: ya rebotó en este salto
    Boolean hammerBounced;
    // La cadena de remates en el aire de este salto (ver AirBounce.HAMMER_USED, HAMMER_BOUNCED_STAGE y AIR_DONE)
    Integer airFinisher;
    // La última voltereta del arco en el aire
    Integer lastAirBowFlip;

    // ---- Enganche en el agua (ServerWaterLatch)
    Latch latch;
    // Desde cuándo el siguiente golpe engancha (tras un dash nadando)
    Integer latchArmed;

    private FightState() {
    }

    // El de este jugador (si no tenía, uno vacío)
    static FightState of(ServerPlayer player) {
        return ALL.computeIfAbsent(player, p -> new FightState());
    }

    // El de este jugador, o null si nunca peleó
    static FightState peek(ServerPlayer player) {
        return ALL.get(player);
    }

    // Lo olvida todo de este jugador (al reaparecer o salir: ver FightCleanup)
    static void forget(ServerPlayer player) {
        ALL.remove(player);
    }

    static Collection<FightState> all() {
        return ALL.values();
    }
}
