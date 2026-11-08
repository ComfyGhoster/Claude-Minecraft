package com.comfyghoster.comfystales.client;

import net.minecraft.util.Mth;

// El movimiento del "Paso de ciervo" (correr a saltitos), sin dibujar nada: en qué punto del brinco va, cuánto se ve la
// carrera, los brazos arriba y el agachado al parar en el aire. Lo usan igual la pantalla de elección (RacePreview) y el
// personaje en el mundo (DeerStepAnimation), para que se vean idénticos.
//
// La carrera: brincos lentos y flotantes, como un cervatillo. Cada brinco es media vuelta de "phase" (PI): un momento
// corto en el suelo (se agacha un poco, coge impulso) y un vuelo largo. En cada brinco una pierna sube alta por delante y
// la otra se estira hacia atrás (se turnan); los brazos van abiertos y algo hacia atrás y suben en lo alto; el cuerpo va
// un poco echado hacia atrás, con el pecho alto, y se balancea de lado a lado.
//
// Al dejar de correr:
// - con los pies en el suelo: vuelve a la postura normal en ~0,15 s
// - en pleno vuelo: termina el brinco deprisa (cae), sube los brazos "como cayendo de muy alto", al tocar el suelo se
//   agacha un momento y luego se levanta y baja los brazos
// - si salta de verdad, se mete en el agua... (quickStop): se apaga deprisa, sin más
final class DeerStepMotion {
    // Brincos por segundo en la pantalla de elección (parecido a los brincos de verdad del mundo: ~21 ticks cada uno)
    static final float BOUNDS_PER_SECOND = 0.95f;
    // En el mundo los brincos son de verdad (DeerHopController): ticks en el suelo antes de volver a brincar y ticks
    // que dura el vuelo de un brinco normal
    static final int GROUND_TICKS = 2;
    static final int EXPECTED_AIR_TICKS = 17;
    // Parte de cada brinco que pasa en el suelo, altura del brinco en la pantalla (bloques; en el mundo es el salto de
    // verdad) y cuánto se agacha al pisar
    static final float GROUND = 0.2f;
    static final float HOP_HEIGHT = 1.2f;
    static final float LAND_DIP = 0.06f;
    // Inclinación hacia atrás del cuerpo (radianes): siempre, y además en lo alto del brinco
    static final float LEAN_BACK = 0.10f;
    static final float LEAN_BACK_AIR = 0.07f;
    // Al parar en el aire, el brinco se termina así de veces más rápido
    static final float FALL_SPEEDUP = 2.0f;
    // Vuelta a la postura normal (por segundo): normal y "deprisa" (quickStop)
    static final float SETTLE_RATE = 7.0f;
    static final float QUICK_SETTLE_RATE = 12.0f;
    // Brazos arriba: suben (por segundo), se quedan arriba tras aterrizar (segundos) y bajan (por segundo)
    static final float FLAIL_RISE = 12.0f;
    static final float FLAIL_HOLD = 0.18f;
    static final float FLAIL_FALL = 4.0f;
    // Agachado al aterrizar: cuánto (1 = del todo) y cuánto baja todo el cuerpo al agacharse del todo (bloques)
    static final float CROUCH_MAX = 0.75f;
    static final float CROUCH_DROP = 0.12f;

    // Arranque: al EMPEZAR a correr se lanza con el pecho hacia delante y arriba y los dos brazos echados hacia atrás,
    // abiertos (como un abrazo). Sube en 0,12 s, se mantiene hasta 0,7 s (el primer brinco) y se funde con la carrera
    // normal hasta 1,05 s. Torso: cuánto se arquea hacia atrás (radianes; la cadera va hacia delante). Brazos: atrás,
    // abiertos hacia fuera por detrás (yRot) y algo hacia fuera (zRot). Cuerpo: inclinación extra hacia atrás
    static final float LAUNCH_RISE = 0.12f;
    static final float LAUNCH_HOLD = 0.7f;
    static final float LAUNCH_END = 1.05f;
    static final float LAUNCH_TORSO_ARCH = 0.2f;
    static final float LAUNCH_ARM_BACK = 1.3f;
    static final float LAUNCH_ARM_SPREAD = 0.45f;
    static final float LAUNCH_ARM_OPEN = 0.3f;
    static final float LAUNCH_LEAN = 0.12f;
    static final float LAUNCH_HEAD_UP = 0.12f;

    float phase;
    float blend;
    float flail;
    // Segundos desde que empezó a correr (-1 = no está en el arranque)
    float launchTime = -1.0f;
    // Segundos desde que aterrizó tras parar en el aire (-1 = nada)
    float landTimer = -1.0f;
    // true en la actualización en la que pisa el suelo en un brinco (para sacar hojitas)
    boolean landed;
    private boolean finishing;
    private boolean settling;
    private float flailHold;

    // running: debe correr a saltitos. quickStop: si para, que se apague deprisa (saltó de verdad, agua...)
    void update(boolean running, boolean quickStop, float dt, float boundsPerSecond) {
        float before = bound(phase);
        float blendBefore = blend;
        updateLaunch(running, blendBefore, dt);
        if (running) {
            // (Si vuelve a correr mientras paraba, sigue desde donde iba)
            finishing = false;
            settling = false;
            blend = approach(blend, 1.0f, dt * 4.0f);
            phase += dt * Mth.PI * boundsPerSecond;
        } else if (blend <= 0.0f) {
            phase = 0.0f;
            finishing = false;
            settling = false;
        } else if (quickStop && !finishing) {
            settling = true;
            blend = approach(blend, 0.0f, dt * QUICK_SETTLE_RATE);
        } else {
            if (!settling) {
                if (!finishing && bound(phase) < GROUND) {
                    // Paró con los pies en el suelo: no hace falta terminar ningún salto
                    settling = true;
                } else {
                    // Paró en el aire: termina el brinco deprisa, hasta tocar el suelo
                    finishing = true;
                    float b = bound(phase);
                    phase += dt * Mth.PI * Math.max(boundsPerSecond, BOUNDS_PER_SECOND) * FALL_SPEEDUP;
                    if (bound(phase) < b) {
                        // Ya en el suelo: se queda justo en el aterrizaje (piernas juntas, sin altura)
                        phase = Mth.PI * (float) Math.floor(phase / Mth.PI);
                        finishing = false;
                        settling = true;
                        flailHold = FLAIL_HOLD;
                        landTimer = 0.0f;
                    }
                }
            }
            if (settling) {
                blend = approach(blend, 0.0f, dt * SETTLE_RATE);
            }
        }

        updateArmsAndLanding(running, quickStop, dt);
        landed = blendBefore > 0.5f && blend > 0.5f && bound(phase) < before;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // En el mundo: el brinco es de verdad, así que en vez de un reloj manda lo que hace el jugador: si pisa el suelo o
    // está en el aire, y cuántos ticks lleva así. (Vale igual para el propio jugador y para los demás.)

    private int boundCount;
    private boolean wasInAir;

    // active: debe brincar (elfo corriendo). quickStop: si para, que se apague deprisa (agua, caída larga, Movements...)
    void updateDriven(boolean active, boolean quickStop, boolean onGround, int groundTicks, int airTicks, float dt) {
        landed = false;
        boolean touchdown = onGround && wasInAir;
        wasInAir = !onGround;
        updateLaunch(active, blend, dt);
        if (active) {
            finishing = false;
            settling = false;
            blend = approach(blend, 1.0f, dt * 6.0f);
            if (touchdown) {
                boundCount++;
                landed = true;
            }
            phase = Mth.PI * (boundCount + drivenBound(onGround, groundTicks, airTicks));
        } else if (blend <= 0.0f) {
            finishing = false;
            settling = false;
        } else if (quickStop && !finishing) {
            settling = true;
            blend = approach(blend, 0.0f, dt * QUICK_SETTLE_RATE);
        } else if (!onGround && !settling) {
            // Dejó de correr en pleno brinco: la caída de verdad sigue (más deprisa) con los brazos arriba
            finishing = true;
            phase = Mth.PI * (boundCount + drivenBound(false, 0, airTicks));
        } else {
            if (finishing && onGround) {
                // Acaba de aterrizar tras parar en el aire: piernas juntas, se agacha y luego baja los brazos
                finishing = false;
                boundCount++;
                phase = Mth.PI * boundCount;
                flailHold = FLAIL_HOLD;
                landTimer = 0.0f;
                landed = true;
            }
            settling = true;
            blend = approach(blend, 0.0f, dt * SETTLE_RATE);
        }
        updateArmsAndLanding(active, quickStop, dt);
    }

    // En qué punto del brinco va (0..1, ver bound) según el suelo y el aire de verdad
    private static float drivenBound(boolean onGround, int groundTicks, int airTicks) {
        if (onGround) {
            return GROUND * Math.min(1.0f, groundTicks / (float) GROUND_TICKS) * 0.95f;
        }
        return GROUND + (1.0f - GROUND) * Math.min(0.97f, airTicks / (float) EXPECTED_AIR_TICKS);
    }

    // El arranque empieza cuando se pone a correr partiendo de quieto (sin nada de carrera puesta)
    private void updateLaunch(boolean running, float blendBefore, float dt) {
        if (running && blendBefore <= 0.01f && launchTime < 0.0f) {
            launchTime = 0.0f;
        } else if (launchTime >= 0.0f) {
            launchTime += dt;
            if (launchTime > LAUNCH_END) {
                launchTime = -1.0f;
            }
        }
    }

    // Cuánto se ve el arranque (0..1) a los t segundos de empezar a correr
    static float launchWeight(float t) {
        if (t < 0.0f || t >= LAUNCH_END) {
            return 0.0f;
        }
        if (t < LAUNCH_RISE) {
            return smooth(t / LAUNCH_RISE);
        }
        if (t < LAUNCH_HOLD) {
            return 1.0f;
        }
        return 1.0f - smooth((t - LAUNCH_HOLD) / (LAUNCH_END - LAUNCH_HOLD));
    }

    private void updateArmsAndLanding(boolean running, boolean quickStop, float dt) {
        // Los brazos arriba: suben deprisa mientras cae, se quedan un instante al aterrizar y bajan
        if (finishing) {
            flail = approach(flail, 1.0f, dt * FLAIL_RISE);
        } else if (flailHold > 0.0f) {
            flailHold -= dt;
        } else {
            flail = approach(flail, 0.0f, dt * (running || quickStop ? FLAIL_FALL * 2.0f : FLAIL_FALL));
        }
        if (landTimer >= 0.0f) {
            landTimer += dt;
            if (landTimer > 0.5f || running) {
                landTimer = -1.0f;
            }
        }
    }

    boolean isActive() {
        return blend > 0.0f || flail > 0.0f || landTimer >= 0.0f;
    }

    // Arranque ahora mismo (0..1), ya multiplicado por cuánto se ve la carrera
    float launch() {
        return launchWeight(launchTime) * blend;
    }

    void copyFrom(DeerStepMotion other) {
        phase = other.phase;
        blend = other.blend;
        flail = other.flail;
        landTimer = other.landTimer;
        launchTime = other.launchTime;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Cálculos a partir de "phase"

    // En qué punto del brinco está: 0 = acaba de aterrizar, 1 = a punto de aterrizar en el siguiente
    static float bound(float phase) {
        float u = phase / Mth.PI;
        return u - (float) Math.floor(u);
    }

    // Cuánto está en el aire (0 en el suelo, 1 en lo más alto)
    static float air(float phase) {
        float u = bound(phase);
        return u < GROUND ? 0.0f : Mth.sin(Mth.PI * (u - GROUND) / (1.0f - GROUND));
    }

    // Altura del cuerpo (bloques; negativo = agachado al tomar impulso), sin contar cuánto se ve la carrera
    static float hop(float phase) {
        float u = bound(phase);
        return u < GROUND ? -LAND_DIP * Mth.sin(Mth.PI * u / GROUND) : HOP_HEIGHT * (float) Math.pow(air(phase), 0.8f);
    }

    // Inclinación hacia atrás (radianes, positivo = hacia atrás)
    static float leanBack(float phase) {
        return LEAN_BACK + LEAN_BACK_AIR * air(phase);
    }

    // Pierna (giro hacia delante/atrás, radianes; negativo = hacia delante). s = sin(phase) para la derecha y -s para
    // la izquierda. En lo alto del brinco, la de delante sube hasta quedar casi horizontal (~92°) y la de detrás se estira
    // bien hacia atrás (~60°), como un ciervo en pleno salto
    static final float LEG_FORWARD = 1.6f;
    static final float LEG_BACK = 1.05f;

    static float legSwing(float s) {
        return s < 0.0f ? LEG_FORWARD * s : LEG_BACK * s;
    }

    // Brazos: hacia atrás (radianes, positivo = atrás) y abiertos (hacia fuera); se mecen al revés que las piernas
    static float armBack(float phase) {
        return 0.5f - 0.38f * air(phase);
    }

    static float armOpen(float phase) {
        return 0.2f + 0.16f * air(phase);
    }

    static final float ARM_SWING = 0.22f;

    // Brazos arriba: casi rectos hacia el cielo (xRot), abiertos (zRot; con el brazo levantado "hacia fuera" es al revés
    // que con el brazo colgando) y agitándose un poco
    static final float FLAIL_ARM_X = -2.9f;
    static final float FLAIL_ARM_OPEN = 0.45f;

    static float flailWiggle(float seconds) {
        return Mth.sin(seconds * 28.0f) * 0.12f;
    }

    // Cuánto se agacha al aterrizar (0..CROUCH_MAX): baja deprisa con el golpe (0,08 s), se queda (hasta 0,2 s) y se
    // levanta despacio (hasta 0,5 s)
    static float landCrouch(float t) {
        float c;
        if (t < 0.0f || t >= 0.5f) {
            c = 0.0f;
        } else if (t < 0.08f) {
            c = smooth(t / 0.08f);
        } else if (t < 0.2f) {
            c = 1.0f;
        } else {
            c = 1.0f - smooth((t - 0.2f) / 0.3f);
        }
        return CROUCH_MAX * c;
    }

    static float approach(float value, float goal, float step) {
        return value < goal ? Math.min(goal, value + step) : Math.max(goal, value - step);
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
