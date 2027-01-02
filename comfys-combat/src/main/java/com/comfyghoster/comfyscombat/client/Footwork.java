package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.util.Mth;

// El juego de pies de los golpes: cuánto se desplaza el personaje hacia delante con cada uno (de verdad, no solo en la
// animación) y cuánto se abren las piernas para que se vea el paso. No todos avanzan: la ráfaga de esgrima, la patada alta y
// los barridos de pierna se dan en el sitio, y los golpes en el aire tienen su propio movimiento.
// El paso ocurre en los últimos ticks antes del impacto y el pie de delante se planta justo al golpear (FistController lo
// aplica; BodyMotion mueve las piernas a juego)
final class Footwork {
    // Largo de la pierna del modelo (bloques)
    private static final double LEG_LENGTH = 0.75;

    private Footwork() {
    }

    // Todos los pasos de abajo, reducidos (el usuario los quería más cortos): 0,6 = el 60 % de lo que eran
    private static final double STEP_SCALE = 0.6;

    // Bloques que avanza con este golpe (antes de la escala de la configuración, strikeStep)
    static double advanceOf(Strike strike) {
        return STEP_SCALE * baseAdvanceOf(strike);
    }

    private static double baseAdvanceOf(Strike strike) {
        return switch (strike) {
            // ---- Espada: el tajo desde arriba y la estocada con zancada son los que más avanzan
            case SLASH_R -> 0.55;
            case SLASH_L -> 0.45;
            case OVERHEAD -> 0.9;
            // (el ascendente, lanzándose hacia delante como el barrido con dash, pero solo una zancada)
            case RISING_SLASH -> 1.0;
            case THRUST -> 0.8;
            case LUNGE_STAB -> 1.4;
            case X_SLASH -> 0.5;
            // Según la postura: los tajos a dos manos avanzan con su peso (el remate, el que más); los cortes rápidos apenas (ya se va andando);
            // el tajo al pasar corriendo no da paso (su empuje es el de la carrera)
            case TWO_HAND_DIAGONAL -> 0.6;
            case TWO_HAND_SWEEP -> 0.4;
            case TWO_HAND_CLEAVE -> 0.9;
            case TWO_HAND_RISING -> 0.6;
            case QUICK_CUT_IN, QUICK_CUT_OUT -> 0.25;
            case QUICK_RISE -> 0.35;
            case RUNNING_CUT -> 0.0;
            case FLURRY -> 0.0;
            // (quitarse al zombi de encima: se hace en el sitio)
            case SHAKE_SWORD, SHAKE_AXE, SHAKE_MACE, SHAKE_TRIDENT, SHAKE_PICK, SHAKE_SHOVEL, SHAKE_HOE, SHAKE_SHIELD, SHAKE_BOW, SHAKE_FISTS -> 0.0;
            // ---- A mano: el jab apenas entra; el directo, la palma y la palmada doble se lanzan con el cuerpo
            case JAB -> 0.3;
            case CROSS -> 0.55;
            case HOOK -> 0.45;
            case RIGHT_HOOK -> 0.35;
            case UPPERCUT -> 0.4;
            case ELBOW -> 0.5;
            case PALM -> 0.6;
            case DOUBLE_PALM -> 1.0;
            case RISING_KICK -> 0.0;
            case BODY_SHOT -> 0.4;
            case FLOW_PALM -> 0.7;
            case FLOW_BACKFIST -> 0.6;
            case FLOW_CRESCENT -> 0.4;
            case FLOW_SIDE_KICK -> 0.6;
            case FLOW_HEEL -> 0.5;
            case FLOW_BUTTERFLY -> 1.0;
            // ---- Estilo ágil: la patada frontal entra; la circular, un poco; los barridos, en el sitio
            case FRONT_KICK -> 0.5;
            case ROUNDHOUSE -> 0.3;
            case LOW_SWEEP, SPIN_SWEEP, BACKFLIP_KICK -> 0.0;
            // ---- En el aire o con su propio impulso (martillazo, patada voladora, estocada del salto, tajo en el aire y en picado)
            case AIR_SMASH, AIR_STOMP, AIR_SPIN_KICK, DROPKICK, JUMP_STAB, AIR_SLASH, PLUNGE, SLIDE_KICK, DIVE_KICK, AIR_RISING -> 0.0;
            // ---- Según hacia dónde se mira: hacia arriba apenas se avanza; hacia abajo, un paso corto
            case SKY_SLASH, SKY_UPPERCUT -> 0.2;
            case GROUND_SLASH -> 0.35;
            case HAMMER_FIST -> 0.3;
            // ---- El barrido con dash: la zancada larga (las piernas); lo que avanza de verdad es dashSlashDistance (FistController)
            case DASH_SLASH -> 1.5;
            // ---- Desde la guardia con espada: la estocada y el contraataque entran; el pomo y el corte bajo, un paso corto
            case GUARD_THRUST -> 0.6;
            case RIPOSTE -> 0.9;
            case GUARD_BREAKER -> 0.7;
            case POMMEL_STRIKE -> 0.45;
            case LOW_CUT -> 0.35;
            // ---- Escudo: el golpe empuja con el cuerpo detrás; la carga ya lleva su propio impulso (FistController)
            case SHIELD_BASH_HIT -> 0.8;
            case SHIELD_UPPER -> 0.5;
            case SHIELD_CHARGE -> 0.6;
            // ---- Hacha: pasos pesados; el hachazo vertical y el golpe al suelo entran con el cuerpo; el hachazo con salto, el que más
            case AXE_SWING_R, AXE_SWING_L -> 0.6;
            case AXE_CHOP -> 1.0;
            case AXE_RISING -> 0.8;
            case AXE_WHIRL -> 0.5;
            case AXE_SMASH -> 0.9;
            case AXE_AIR -> 0.0;
            case HAFT_BASH -> 0.7;
            case AXE_LEAP -> 2.2;
            // ---- Pico, pala y azada: pasos cortos en los rápidos; el de arriba abajo y los remates entran con el cuerpo
            case PICK_PECK, PICK_PECK_BACK -> 0.4;
            case PICK_OVERHEAD -> 0.8;
            case PICK_IMPALE -> 0.7;
            case SHOVEL_SLAP -> 0.5;
            case SHOVEL_SWEEP -> 0.4;
            case SHOVEL_THRUST -> 0.8;
            case SHOVEL_SCOOP -> 0.6;
            case HOE_REAP, HOE_REAP_BACK -> 0.5;
            case HOE_HOOK -> 0.3;
            case HOE_SPIN -> 0.4;
            // ---- Escudo en la mano: empujones con el cuerpo detrás; la puerta, un paso largo para llegar a la cabeza
            case SHIELD_EDGE -> 0.8;
            case SHIELD_BACKHAND -> 0.5;
            case SHIELD_DOOR -> 0.9;
            // ---- Remates al suelo: casi en el sitio (el enemigo ya está a los pies); la patada que aparta y la estocada, un paso corto.
            // Lanzadores de las herramientas: un paso corto al subir
            case GROUND_STOMP, JUMP_STOMP, GROUND_POUND, GROUND_TOE_KICK -> 0.1;
            case GROUND_PUNT, GROUND_STAB, PICK_GROUND_STRIKE, HOE_GROUND_STRIKE, SHOVEL_GROUND_SCOOP -> 0.25;
            case AXE_GROUND_CHOP, SHIELD_CRUSH -> 0.3;
            case PICK_UPPER, SHOVEL_UPPER, HOE_UPPER, SHIELD_UPPERCUT -> 0.3;
            // ---- Mazo: pasos pesados; el vertical y el golpe al suelo entran con todo el cuerpo; el lanzador, un paso corto al subir
            case MACE_SWING_R, MACE_SWING_L -> 0.55;
            case TIDE_SWEEP_R, TIDE_SWEEP_L, TIDE_TWIRL -> 0.5;
            case TIDE_THRUST -> 0.9;
            case TIDE_RISE, TIDE_CRASH -> 0.45;
            case TIDE_AIR, TIDE_GROUND_STAB -> 0.0;
            case TIDE_SLIDE -> 1.2;
            case TIDE_STAB, TIDE_STAB_LOW, TIDE_STAB_HIGH -> 0.5;
            case TIDE_STAB_DOUBLE -> 0.7;
            case MACE_OVERHEAD -> 0.9;
            case MACE_UPPER -> 0.35;
            case MACE_SLAM -> 0.8;
            case MACE_AIR -> 0.0;
            case MACE_GROUND_SMASH -> 0.3;
            case MACE_TOSS, BOOK_TOSS -> 0.25;
        };
    }

    // Ticks que dura el paso: los últimos antes del primer impacto (como mucho 3)
    static int stepTicks(Strike strike) {
        return Mth.clamp(strike.impactTick(0) - 1, 1, 3);
    }

    // Grados que se adelanta la pierna de delante para un paso de esa longitud: el pie llega más lejos cuanto más largo es el
    // paso (sin pasar de unos 53°). Zancadas amplias: que se vea el paso
    static double frontLegFor(double advance) {
        return Math.toDegrees(Math.asin(Math.min(0.8, (0.25 + 0.55 * advance) / LEG_LENGTH)));
    }

    // Grados que se queda atrás la de detrás (empuja), sin pasar de unos 44°
    static double backLegFor(double advance) {
        return Math.toDegrees(Math.asin(Math.min(0.7, (0.18 + 0.45 * advance) / LEG_LENGTH)));
    }
}
