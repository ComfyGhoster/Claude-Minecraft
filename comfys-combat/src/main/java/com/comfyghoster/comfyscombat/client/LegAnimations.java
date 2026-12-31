package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.EnumMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones del estilo ÁGIL (combate a mano con las piernas: patadas, barridos y voltereta; el elfo de Comfy's Tales). Mismo
// sistema y mismos signos que FistAnimations y SpinAnimations: pitch de las piernas negativo = hacia delante; body.pitch
// positivo = echarse hacia atrás; body.yaw positivo = girar a la izquierda; body.y en bloques (negativo = agacharse); en los
// brazos, roll positivo en el derecho = abrirlo hacia fuera.
// Los giros enteros (barrido giratorio, voltereta) van de -360 a 0 (así, al fundirse con la pose normal, no "desgiran"), y por
// eso FistAnimator los pone al instante, sin fundido de entrada.
// Los grados están calculados a mano: si algo sale al revés en el juego, basta con cambiar el signo del número.
public final class LegAnimations {
    private static final double STANCE_ARM_PITCH = -70;
    private static final double STANCE_ARM_YAW = 20;
    private static final double STANCE_LEAN = -5;

    private static final Map<Strike, KeyframeAnimation> ANIMATIONS = new EnumMap<>(Strike.class);
    // Lo que mueve cada patada (para reconstruirla con el movimiento de cuerpo propio de cada combo) y las variantes ya hechas
    private static final Map<Strike, SpinAnimations.Pose> MOVES = new EnumMap<>(Strike.class);
    private static final Map<Long, KeyframeAnimation> VARIANTS = new java.util.HashMap<>();

    static {
        // Patada frontal: rodilla arriba y pierna derecha estirada hacia delante; el cuerpo se echa un poco atrás
        ANIMATIONS.put(Strike.FRONT_KICK, kick("front_kick", Strike.FRONT_KICK, a -> {
            int end = Strike.FRONT_KICK.length;
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.06, Ease.OUTQUAD);
            key(a.body.y, 3, 0, Ease.OUTCUBIC);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 1, -2, Ease.OUTQUAD);
            key(a.body.pitch, 3, 12, Ease.OUTCUBIC);
            key(a.body.pitch, 5, 12, Ease.LINEAR);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 1, -45, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 3, -92, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 5, -92, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            // La pierna de apoyo compensa la inclinación del cuerpo para quedarse recta
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 3, 12, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 5, 12, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
        }));

        // Patada circular: el torso se retuerce a la derecha y la pierna barre hacia la izquierda delante del cuerpo
        ANIMATIONS.put(Strike.ROUNDHOUSE, kick("roundhouse", Strike.ROUNDHOUSE, a -> {
            int end = Strike.ROUNDHOUSE.length;
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 1, -35, Ease.OUTQUAD);
            key(a.body.yaw, 4, 60, Ease.OUTCUBIC);
            key(a.body.yaw, 6, 60, Ease.LINEAR);
            key(a.body.pitch, 2, 5, Ease.OUTQUAD);
            key(a.body.pitch, 4, 14, Ease.OUTCUBIC);
            key(a.body.pitch, 6, 14, Ease.LINEAR);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 1, -50, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 3, -95, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 6, -95, Ease.LINEAR);
            key(a.rightLeg.pitch, 8, -10, Ease.INOUTSINE);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 4, 14, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 6, 14, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            // Brazos abiertos para el equilibrio
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 4, 45, Ease.OUTCUBIC);
            key(a.rightArm.roll, 6, 45, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 4, -45, Ease.OUTCUBIC);
            key(a.leftArm.roll, 6, -45, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
        }));

        // Barrido bajo: se agacha mucho, adelanta el torso y la pierna derecha, estirada, barre por el suelo de derecha a
        // izquierda mientras el cuerpo gira. La pierna de apoyo se dobla hacia delante para que el pie no se hunda
        ANIMATIONS.put(Strike.LOW_SWEEP, kick("low_sweep", Strike.LOW_SWEEP, a -> {
            int end = Strike.LOW_SWEEP.length;
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.38, Ease.OUTQUAD);
            key(a.body.y, 6, -0.38, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 2, -22, Ease.OUTQUAD);
            key(a.body.pitch, 6, -22, Ease.LINEAR);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 1, -45, Ease.OUTQUAD);
            key(a.body.yaw, 5, 85, Ease.OUTCUBIC);
            key(a.body.yaw, 7, 85, Ease.LINEAR);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, -85, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 7, -85, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -60, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 7, -60, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            // Una mano casi al suelo, la otra atrás
            key(a.rightArm.pitch, 2, 30, Ease.OUTQUAD);
            key(a.rightArm.pitch, 7, 30, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -30, Ease.OUTQUAD);
            key(a.leftArm.pitch, 7, -30, Ease.LINEAR);
            key(a.leftArm.yaw, 2, 40, Ease.OUTQUAD);
            key(a.leftArm.yaw, 7, 40, Ease.LINEAR);
        }));

        // Barrido giratorio (remate): agachado, una vuelta entera con la pierna derecha estirada a ras del suelo y los brazos
        // abiertos. La vuelta va de -360 a 0 y se acaba en el tick 11 (el impacto es en el 5, a mitad de vuelta)
        ANIMATIONS.put(Strike.SPIN_SWEEP, build("spin_sweep", Strike.SPIN_SWEEP.length, false, a -> {
            int end = Strike.SPIN_SWEEP.length;
            stanceArms(a, 0, Ease.LINEAR);
            key(a.body.yaw, 0, -360, Ease.LINEAR);
            key(a.body.yaw, 11, 0, Ease.OUTQUAD);
            key(a.body.yaw, end, 0, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.3, Ease.OUTQUAD);
            key(a.body.y, 8, -0.3, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, STANCE_LEAN, Ease.LINEAR);
            key(a.body.pitch, 2, -15, Ease.OUTQUAD);
            key(a.body.pitch, 8, -15, Ease.LINEAR);
            key(a.body.pitch, end, STANCE_LEAN, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, -85, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 9, -85, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -50, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 9, -50, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 2, 70, Ease.OUTQUAD);
            key(a.rightArm.roll, 9, 70, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, -70, Ease.OUTQUAD);
            key(a.leftArm.roll, 9, -70, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
            stretchLeg(a, Strike.SPIN_SWEEP, false);
            stanceArms(a, end, Ease.INOUTSINE);
        }));

        // Patada de voltereta atrás: se agacha, salta hacia atrás dando una vuelta (de -365 a -5, es decir, +360) y en lo alto
        // suelta la patada hacia arriba (impacto en el tick 7). Al caer, retuerce el cuerpo a la derecha y barre con la pierna
        // hacia delante de derecha a izquierda (impacto en el 14). Los brazos suben para dar impulso
        ANIMATIONS.put(Strike.BACKFLIP_KICK, build("backflip_kick", Strike.BACKFLIP_KICK.length, false, a -> {
            int end = Strike.BACKFLIP_KICK.length;
            stanceArms(a, 0, Ease.LINEAR);
            key(a.body.pitch, 0, STANCE_LEAN - 360, Ease.LINEAR);
            key(a.body.pitch, 2, -382, Ease.OUTQUAD);
            key(a.body.pitch, 4, -340, Ease.INOUTSINE);
            key(a.body.pitch, 7, -250, Ease.LINEAR);
            key(a.body.pitch, 10, -120, Ease.LINEAR);
            key(a.body.pitch, 13, -8, Ease.OUTCUBIC);
            key(a.body.pitch, 14, -5, Ease.LINEAR);
            key(a.body.pitch, end, STANCE_LEAN, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.2, Ease.OUTQUAD);
            key(a.body.y, 4, 0, Ease.OUTCUBIC);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 11, 0, Ease.LINEAR);
            key(a.body.yaw, 12, -40, Ease.OUTQUAD);
            key(a.body.yaw, 15, 70, Ease.OUTCUBIC);
            key(a.body.yaw, 18, 70, Ease.LINEAR);
            key(a.body.yaw, end, 0, Ease.INOUTSINE);
            // La pierna derecha: recogida, patada hacia arriba, y luego estirada hacia delante para el barrido
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, 25, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 6, -150, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 8, -150, Ease.LINEAR);
            key(a.rightLeg.pitch, 11, -40, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 13, -90, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 18, -90, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 4, -60, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 9, -60, Ease.LINEAR);
            key(a.leftLeg.pitch, 13, -20, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 18, -20, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            // Brazos arriba para la voltereta y luego abiertos
            key(a.rightArm.pitch, 3, -170, Ease.OUTQUAD);
            key(a.rightArm.pitch, 9, -120, Ease.LINEAR);
            key(a.rightArm.pitch, 13, -60, Ease.INOUTSINE);
            key(a.leftArm.pitch, 3, -170, Ease.OUTQUAD);
            key(a.leftArm.pitch, 9, -120, Ease.LINEAR);
            key(a.leftArm.pitch, 13, -60, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 14, 40, Ease.OUTQUAD);
            key(a.rightArm.roll, 18, 40, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 14, -40, Ease.OUTQUAD);
            key(a.leftArm.roll, 18, -40, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
            stretchLeg(a, Strike.BACKFLIP_KICK, false);
            stanceArms(a, end, Ease.INOUTSINE);
        }));

        // Patada giratoria en el aire (sin altura para el martillazo): una vuelta entera de -360 a 0 con la pierna derecha estirada
        // casi horizontal; el impacto (tick 7) es al llegar la pierna a la zona de delante, justo antes de acabar la vuelta (tick
        // 8). Como la patada cargada del suelo, pero solo golpea de frente
        ANIMATIONS.put(Strike.AIR_SPIN_KICK, build("air_spin_kick", Strike.AIR_SPIN_KICK.length, false, a -> {
            int end = Strike.AIR_SPIN_KICK.length;
            int spinEnd = 8;
            stanceArms(a, 0, Ease.LINEAR);
            key(a.body.yaw, 0, -360, Ease.LINEAR);
            key(a.body.yaw, spinEnd, 0, Ease.LINEAR);
            key(a.body.yaw, end, 0, Ease.LINEAR);
            key(a.body.pitch, 0, STANCE_LEAN, Ease.LINEAR);
            key(a.body.pitch, 2, 8, Ease.OUTQUAD);
            key(a.body.pitch, spinEnd, 8, Ease.LINEAR);
            key(a.body.pitch, end, STANCE_LEAN, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, -85, Ease.OUTQUAD);
            key(a.rightLeg.pitch, spinEnd + 1, -85, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -15, Ease.OUTQUAD);
            key(a.leftLeg.pitch, spinEnd + 1, -15, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            // Brazos abiertos para el equilibrio
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 2, 85, Ease.OUTQUAD);
            key(a.rightArm.roll, spinEnd + 1, 85, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, -85, Ease.OUTQUAD);
            key(a.leftArm.roll, spinEnd + 1, -85, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
            stretchLeg(a, Strike.AIR_SPIN_KICK, false);
            stanceArms(a, end, Ease.INOUTSINE);
        }));

        // Golpe en el aire con las dos piernas: recoge las rodillas arriba (echado atrás) y las lanza de golpe hacia abajo
        // como una pisada; los brazos abiertos para el equilibrio. Hace lo mismo que el martillazo
        ANIMATIONS.put(Strike.AIR_STOMP, build("air_stomp", Strike.AIR_STOMP.length, false, a -> {
            int end = Strike.AIR_STOMP.length;
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, -95, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 4, 5, Ease.INCUBIC);
            key(a.rightLeg.pitch, 6, 5, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -95, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 4, 5, Ease.INCUBIC);
            key(a.leftLeg.pitch, 6, 5, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, 18, Ease.OUTQUAD);
            key(a.body.pitch, 4, -18, Ease.INCUBIC);
            key(a.body.pitch, 6, -18, Ease.LINEAR);
            key(a.body.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 2, 60, Ease.OUTQUAD);
            key(a.rightArm.roll, 5, 20, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, -60, Ease.OUTQUAD);
            key(a.leftArm.roll, 5, -20, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
            stretchLeg(a, Strike.AIR_STOMP, true);
        }));
    }

    private LegAnimations() {
    }

    // La animación de un golpe de este estilo, o null si no es suyo
    public static KeyframeAnimation of(Strike strike) {
        return of(strike, -1, 0);
    }

    // El golpe "step" del combo "combo": cada combo mueve el cuerpo a su manera (BodyMotion). Combo -1: valores por defecto
    public static KeyframeAnimation of(Strike strike, int combo, int step) {
        SpinAnimations.Pose moves = MOVES.get(strike);
        if (moves == null || combo < 0) {
            return ANIMATIONS.get(strike);
        }
        long key = ((long) strike.ordinal() << 24) | ((long) (combo + 1) << 12) | step;
        return VARIANTS.computeIfAbsent(key, k -> buildKick(strike.name().toLowerCase() + "_" + combo + "_" + step, strike, moves,
                combo, step));
    }

    // Un golpe: la postura de pelea (puños delante del pecho) al principio y al final, y en medio lo que ponga "moves"
    private static KeyframeAnimation kick(String name, Strike strike, SpinAnimations.Pose moves) {
        MOVES.put(strike, moves);
        return buildKick(name, strike, moves, -1, 0);
    }

    private static KeyframeAnimation buildKick(String name, Strike strike, SpinAnimations.Pose moves, int combo, int step) {
        return build(name, strike.length, false, a -> {
            stanceArms(a, 0, Ease.LINEAR);
            key(a.body.pitch, 0, STANCE_LEAN, Ease.LINEAR);
            moves.define(a);
            // Taijutsu: los brazos libres se abren para el equilibrio, los codos de la guardia se abren algo y la rodilla carga la patada
            if (Taijutsu.free(a.rightArm)) {
                Taijutsu.counter(a.rightArm, 1, strike, STANCE_ARM_PITCH, -STANCE_ARM_YAW, 0.8);
            }
            if (Taijutsu.free(a.leftArm)) {
                Taijutsu.counter(a.leftArm, -1, strike, STANCE_ARM_PITCH, STANCE_ARM_YAW, 0.8);
            }
            Taijutsu.elbows(a.rightArm, strike, false, FistAnimations.GUARD_ELBOW);
            Taijutsu.elbows(a.leftArm, strike, false, FistAnimations.GUARD_ELBOW);
            if (strike == Strike.FRONT_KICK || strike == Strike.ROUNDHOUSE || strike == Strike.LOW_SWEEP || strike == Strike.SPIN_SWEEP) {
                Taijutsu.kickKnees(a.rightLeg, a.leftLeg, strike);
            }
            // Y el cuerpo entero acompaña al golpe (cabeza, pies, cadera, inclinación y paso)
            BodyMotion.apply(a, strike, BodyMotion.specOf(combo, step), 1.0);
            stretchLeg(a, strike, false);
            stanceArms(a, strike.length, Ease.INOUTSINE);
            key(a.body.pitch, strike.length, STANCE_LEAN, Ease.INOUTSINE);
            key(a.body.yaw, strike.length, 0, Ease.INOUTSINE);
        });
    }

    // La pierna que golpea se estira y engorda en cada impacto (squash & stretch, ver LimbStretch): simula que llega más lejos y
    // que el cuerpo la proyecta fuera de sí, para que se vea el alcance real del golpe (el mismo que marca la estela). La pisada
    // del aire usa las dos piernas, algo menos estiradas
    private static void stretchLeg(AnimationBuilder a, Strike strike, boolean both) {
        double length = both ? LimbStretch.STOMP_LENGTH : LimbStretch.LEG_LENGTH;
        LimbStretch.apply(a.rightLeg, strike, length, -LimbStretch.OUT);
        if (both) {
            LimbStretch.apply(a.leftLeg, strike, length, LimbStretch.OUT);
        }
    }

    private static void stanceArms(AnimationBuilder a, int tick, Ease ease) {
        key(a.rightArm.pitch, tick, STANCE_ARM_PITCH, ease);
        key(a.rightArm.yaw, tick, -STANCE_ARM_YAW, ease);
        key(a.leftArm.pitch, tick, STANCE_ARM_PITCH, ease);
        key(a.leftArm.yaw, tick, STANCE_ARM_YAW, ease);
        key(a.rightArm.bend, tick, FistAnimations.GUARD_ELBOW * Taijutsu.ARM_BEND, ease);
        key(a.leftArm.bend, tick, FistAnimations.GUARD_ELBOW * Taijutsu.ARM_BEND, ease);
    }
}
