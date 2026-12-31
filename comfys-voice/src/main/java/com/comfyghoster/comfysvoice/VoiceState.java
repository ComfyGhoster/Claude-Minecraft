package com.comfyghoster.comfysvoice;

import net.minecraft.resources.ResourceLocation;

// Datos temporales de cada jugador (no se guardan en el mundo) que necesitan algunas acciones
// para saber "desde cuándo" o "cuántas veces" ocurre algo, y qué voz está sonando ahora mismo
public class VoiceState {
    private static final long START_NANOS = System.nanoTime();

    // El reloj de las voces, en milisegundos. No es la hora de Windows: si el ordenador corrige su hora hacia atrás, la voz se quedaría muda
    // hasta que la hora volviera a alcanzarse. Empieza en un millón para que los "última vez" que valen 0 cuenten como "hace mucho"
    static long now() {
        return 1_000_000L + (System.nanoTime() - START_NANOS) / 1_000_000L;
    }

    // Correr: ticks seguidos corriendo, ticks sin correr (para perdonar paradas muy breves)
    // y ticks desde el último jadeo
    int sprintTicks;
    int notSprintingTicks;
    int ticksSincePant;
    boolean panted;

    // Aire: último valor de aire visto y si se llegó a quedar con poco
    int lastAir = 300;
    boolean lowAir;

    // Hambre: si ya avisó de que tiene hambre (se reactiva al recuperar comida)
    boolean hungerWarned;

    // Voz que suena ahora: cuál es, su sonido (para poder cortarlo) y cuándo termina (en milisegundos reales)
    VoiceAction currentAction;
    ResourceLocation currentSound;
    long playingUntilMs;

    // Cuándo sonó por última vez la voz de quemarse (el fuego hace daño cada segundo: no suena en cada uno)
    long lastBurnMs;

    // Tras una caída fuerte (aviso de Comfy's Movements), hasta cuándo no debe sonar el quejido normal de caída
    long hardLandingUntilMs;

    // Saltos seguidos: cuántos van en la racha actual y cuándo fue el último (milisegundos reales)
    int jumpStreak;
    long lastJumpMs;

    // Cuándo se aceptó el último clic de ataque para sonar (para esperar lo que tarda el arma en recargarse)
    long lastAttackAcceptedMs;

    // Cuándo sonó el último golpe de Comfy's Combat (VoiceEvents.onStrike)
    long lastStrikeMs;

    // Hasta cuándo no puede sonar otro gruñido por golpear un bloque a mano, y cuándo fue el último golpe a un bloque
    long nextBlockStrikeMs;
    long lastBlockStrikeMs;

    // Última voz que empezó a sonar y cuándo (para el tiempo de espera entre sonidos)
    VoiceAction lastAction;
    long lastStartMs;
}
