package com.comfyghoster.comfyscombat.client;

import net.minecraft.util.Mth;

// Los golpes al picar un bloque A MANO (mano vacía o algo que no es un arma): el humano lo golpea con los puños y el elfo (estilo
// ágil) con las manos abiertas si apunta al frente (bloques lejanos) y con las piernas (pisotones) si mira al suelo. Cada golpe tiene tres poses: la de guardia (entre golpes), la de carga y la del impacto; MiningSwing pasa
// de una a otra (rápido al golpear) y, en el impacto, se queda quieto un instante (el "impact frame").
// Los golpes van hacia donde se mira (el ángulo "aim": cuánto mira hacia abajo). Mirando al suelo, otros golpes: martillazos con
// los puños o pisotones (rectos y en diagonal). Se encadenan en "combos" que alternan las dos manos o las dos piernas.
// Ángulos "visibles" en grados (como se ven en el mundo); brazos y piernas: negativo = hacia delante. side = 1 para la mano o
// pierna derecha y -1 para la izquierda: los giros hacia los lados (yaw y roll) se dan para la derecha y se reflejan
// Su número (ordinal) viaja por la red (FistAction.BLOCK_STRIKE): añadir solo al FINAL
public enum MiningMoves {
    // ---- Humano, mirando al frente
    JAB_L(Kind.JAB, -1),
    CROSS_R(Kind.CROSS, 1),
    HOOK_L(Kind.HOOK, -1),
    UPPER_R(Kind.UPPER, 1),
    // ---- Humano, mirando al suelo: martillazos (rectos y en diagonal)
    HAMMER_R(Kind.HAMMER, 1),
    HAMMER_L(Kind.HAMMER, -1),
    HAMMER_DIAG_R(Kind.HAMMER_DIAG, 1),
    HAMMER_DIAG_L(Kind.HAMMER_DIAG, -1),
    // ---- Elfo, mirando al frente: patadas que barren como tajos, y patadas frontales
    SWEEP_R(Kind.SWEEP, 1),
    SWEEP_L(Kind.SWEEP, -1),
    FRONT_R(Kind.FRONT, 1),
    FRONT_L(Kind.FRONT, -1),
    // ---- Elfo, mirando al suelo: pisotones (rectos y en diagonal)
    STOMP_R(Kind.STOMP, 1),
    STOMP_L(Kind.STOMP, -1),
    STOMP_DIAG_R(Kind.STOMP_DIAG, 1),
    STOMP_DIAG_L(Kind.STOMP_DIAG, -1),
    // Golpe recto con la otra mano (para que el combo del humano alterne siempre)
    JAB_R(Kind.JAB, 1),
    CROSS_L(Kind.CROSS, -1),
    // ---- Elfo, mirando al frente (bloques lejanos): ahora con las manos, alternando. Canto de la mano que corta y palma que empuja
    CHOP_R(Kind.CHOP, 1),
    CHOP_L(Kind.CHOP, -1),
    PALM_R(Kind.PALM, 1),
    PALM_L(Kind.PALM, -1),
    // ---- TAJADAS con la mano abierta, como quien aparta algo de su vista: con ellas se empieza siempre a picar a mano, y son lo único que
    // se ve al romper cosas que se quitan de un toque (hierba, flores). Las del humano y las del elfo solo cambian en la guardia
    SWIPE_R(Kind.SWIPE, 1),
    SWIPE_L(Kind.SWIPE, -1),
    SWIPE_ELF_R(Kind.SWIPE_ELF, 1),
    SWIPE_ELF_L(Kind.SWIPE_ELF, -1);

    // Los combos (se repiten en bucle mientras se pica; siempre alternando lado)
    private static final MiningMoves[] HUMAN_FRONT = { JAB_L, CROSS_R, HOOK_L, CROSS_R, JAB_L, UPPER_R };
    private static final MiningMoves[] HUMAN_DOWN = { HAMMER_R, HAMMER_L, HAMMER_DIAG_R, HAMMER_DIAG_L };
    private static final MiningMoves[] ELF_FRONT = { CHOP_R, CHOP_L, PALM_R, CHOP_L, CHOP_R, PALM_L };
    private static final MiningMoves[] ELF_DOWN = { STOMP_R, STOMP_DIAG_L, STOMP_DIAG_R, STOMP_L };

    // A partir de cuántos grados mirando hacia abajo se golpea al suelo (martillazos, pisotones)
    static final float DOWN_DEGREES = 45.0f;

    enum Kind {
        // length = ticks que dura; windup = tick en que acaba de cargar; impact = tick del golpe
        JAB(7, 2, 4, false), CROSS(8, 3, 5, false), HOOK(8, 3, 5, false), UPPER(9, 4, 6, false),
        HAMMER(9, 4, 6, false), HAMMER_DIAG(9, 4, 6, false),
        SWEEP(8, 3, 5, true), FRONT(8, 3, 5, true), STOMP(9, 4, 6, true), STOMP_DIAG(9, 4, 6, true),
        // Las manos del elfo: golpean con la guardia ágil (brazos algo abiertos), no con los puños delante
        CHOP(9, 4, 6, false, true), PALM(8, 3, 5, false, true),
        // Las tajadas: muy rápidas (dos caben antes de que se rompa un bloque de tierra, que a mano tarda 15 ticks)
        SWIPE(5, 1, 3, false), SWIPE_ELF(5, 1, 3, false, true);

        final int length;
        final int windup;
        final int impact;
        final boolean legs;
        // La guardia de entre golpes: la ágil (brazos abiertos, piernas rectas) o la de puños delante
        final boolean agile;

        Kind(int length, int windup, int impact, boolean legs) {
            this(length, windup, impact, legs, legs);
        }

        Kind(int length, int windup, int impact, boolean legs, boolean agile) {
            this.length = length;
            this.windup = windup;
            this.impact = impact;
            this.legs = legs;
            this.agile = agile;
        }
    }

    final Kind kind;
    final int side;

    MiningMoves(Kind kind, int side) {
        this.kind = kind;
        this.side = side;
    }

    static MiningMoves byId(int id) {
        MiningMoves[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    // El golpe número "index" del combo que toca: con las piernas (elfo) o los puños, mirando al suelo o al frente
    static MiningMoves next(boolean legs, boolean down, int index) {
        MiningMoves[] combo = legs ? (down ? ELF_DOWN : ELF_FRONT) : (down ? HUMAN_DOWN : HUMAN_FRONT);
        return combo[Math.floorMod(index, combo.length)];
    }

    // Las dos poses de COLOCAR un bloque (PlaceSwing): el brazo recogido con el bloque, y estirado asentándolo donde se mira. "again" = viene de
    // colocar otro: se recoge menos. En el suelo se agacha un poco; por encima de la cabeza se estira
    static void placePoses(Pose gather, Pose press, int side, float lookPitch, boolean again) {
        guard(gather, true);
        guard(press, true);
        float low = Mth.clamp(lookPitch / 60.0f, 0.0f, 1.0f);
        float aim = Mth.clamp(-74.0f + lookPitch, -150.0f, -14.0f);
        // (recogido abajo, junto a la cintura: más arriba, en primera persona el bloque pasaba pegado a los ojos)
        limb(gather, false, side, aim * 0.45f, 2.0f, 8.0f, again ? 30.0f : 38.0f);
        gather.bodyYaw = -8.0f * side;
        limb(press, false, side, aim, -14.0f, 0.0f, 6.0f);
        press.bodyYaw = 15.0f * side;
        press.bodyPitch = -5.0f - 11.0f * low;
        for (Pose pose : new Pose[] { gather, press }) {
            float k = pose == press ? 1.0f : 0.5f;
            limb(pose, true, -1, -12.0f - 26.0f * low * k, -4.0f, -3.0f, 16.0f + 44.0f * low * k);
            limb(pose, true, 1, 8.0f, 8.0f, 3.0f, 8.0f + 34.0f * low * k);
        }
    }

    // La tajada de ese lado, con la guardia de su estilo
    static MiningMoves swipe(boolean elf, boolean left) {
        return elf ? (left ? SWIPE_ELF_L : SWIPE_ELF_R) : (left ? SWIPE_L : SWIPE_R);
    }

    boolean isSwipe() {
        return kind == Kind.SWIPE || kind == Kind.SWIPE_ELF;
    }

    // Una pose del cuerpo: el torso (inclinación, giro, ladeo, altura) y cada brazo y pierna (pitch, yaw, roll y cuánto se dobla el codo o la
    // rodilla), en grados visibles
    static final class Pose {
        float bodyPitch;
        float bodyYaw;
        float bodyRoll;
        float bodyY;
        final float[] rightArm = new float[4];
        final float[] leftArm = new float[4];
        final float[] rightLeg = new float[4];
        final float[] leftLeg = new float[4];

        static void lerp(Pose out, Pose a, Pose b, float t) {
            lerp(out, a, b, t, t, t);
        }

        // CADA PARTE A SU RITMO, como en un golpe de verdad: primero la cadera y las piernas (body), luego el brazo (arm) y al final el
        // codo, que sale como un látigo (elbow). Si todo va a la vez, el muñeco se ve ortopédico
        static void lerp(Pose out, Pose a, Pose b, float body, float arm, float elbow) {
            out.bodyPitch = Mth.lerp(body, a.bodyPitch, b.bodyPitch);
            out.bodyYaw = Mth.lerp(body, a.bodyYaw, b.bodyYaw);
            out.bodyRoll = Mth.lerp(body, a.bodyRoll, b.bodyRoll);
            out.bodyY = Mth.lerp(body, a.bodyY, b.bodyY);
            for (int i = 0; i < 4; i++) {
                float t = i == 3 ? elbow : arm;
                out.rightArm[i] = Mth.lerp(t, a.rightArm[i], b.rightArm[i]);
                out.leftArm[i] = Mth.lerp(t, a.leftArm[i], b.leftArm[i]);
                out.rightLeg[i] = Mth.lerp(body, a.rightLeg[i], b.rightLeg[i]);
                out.leftLeg[i] = Mth.lerp(body, a.leftLeg[i], b.leftLeg[i]);
            }
        }

        void set(Pose p) {
            lerp(this, p, p, 0.0f);
        }

        // Cuánto baja la cadera (píxeles) para que la pierna más larga llegue justo al suelo: con las rodillas dobladas las dos se acortan
        float hipDrop() {
            return 12.0f - Math.max(height(rightLeg), height(leftLeg));
        }

        private static float height(float[] leg) {
            return 6.0f * Mth.cos(leg[0] * Mth.DEG_TO_RAD) + 6.0f * Mth.cos((leg[0] + leg[3]) * Mth.DEG_TO_RAD);
        }
    }

    // Pone el brazo (legs = false) o la pierna del lado "side" en esa pose (yaw y roll dados para la derecha: se reflejan). bend = cuánto se
    // dobla el codo o la rodilla (0 = recto)
    private static void limb(Pose pose, boolean legs, int side, float pitch, float yaw, float roll, float bend) {
        float[] part = legs ? (side > 0 ? pose.rightLeg : pose.leftLeg) : (side > 0 ? pose.rightArm : pose.leftArm);
        part[0] = pitch;
        part[1] = yaw * side;
        part[2] = roll * side;
        part[3] = bend;
    }

    // Las piernas de quien pega: la izquierda delante con la rodilla doblada, la derecha detrás. push = cuánto se echa el peso delante (0 = en
    // guardia; 1 = en el golpe: la de delante se dobla más y la de atrás se estira y empuja; negativo = cargando, el peso atrás)
    private static void stand(Pose pose, float push) {
        limb(pose, true, -1, -22.0f - 10.0f * push, -4.0f, -3.0f, 34.0f + 14.0f * push);
        limb(pose, true, 1, 14.0f + 10.0f * push, 10.0f, 3.0f, 16.0f - 10.0f * push);
    }

    // La guardia: el humano, como un boxeador, con los codos doblados y los puños a la altura de la barbilla; el elfo, con los brazos sueltos
    // y algo abiertos para el equilibrio
    static void guard(Pose pose, boolean agile) {
        pose.bodyPitch = agile ? -2.0f : -5.0f;
        pose.bodyYaw = 0.0f;
        pose.bodyRoll = 0.0f;
        pose.bodyY = 0.0f;
        if (agile) {
            limb(pose, false, 1, -22.0f, -8.0f, 16.0f, 42.0f);
            limb(pose, false, -1, -30.0f, -8.0f, 14.0f, 48.0f);
        } else {
            limb(pose, false, 1, -42.0f, -16.0f, 4.0f, 88.0f);
            limb(pose, false, -1, -52.0f, -14.0f, 3.0f, 78.0f);
        }
        stand(pose, 0.0f);
    }

    // Las poses de carga e impacto de este golpe. "lookPitch" = hacia dónde mira (grados, positivo = abajo): los golpes van ahí
    void poses(Pose windup, Pose impact, float lookPitch) {
        boolean agile = kind.agile;
        guard(windup, agile);
        guard(impact, agile);
        stand(windup, -0.5f);
        stand(impact, 1.0f);
        int s = side;
        // Hacia donde se mira: un brazo o una pierna estirados apuntando ahí (-90 = al frente; mirando abajo, más bajo)
        float armAim = Mth.clamp(-90.0f + lookPitch, -160.0f, -10.0f);
        float legAim = Mth.clamp(-90.0f + lookPitch, -115.0f, -40.0f);
        if (!kind.legs && !agile) {
            // La mano que no golpea vuelve a la barbilla mientras la otra sale (tira hacia atrás: equilibra el giro)
            limb(impact, false, -s, -38.0f, -20.0f, 6.0f, 104.0f);
        }
        switch (kind) {
            // Golpe recto con la mano de delante: corto, el codo se recoge y se estira de golpe
            case JAB -> {
                limb(windup, false, s, -30.0f, -4.0f, 10.0f, 108.0f);
                windup.bodyYaw = -9.0f * s;
                limb(impact, false, s, armAim, -12.0f, 0.0f, 6.0f);
                impact.bodyYaw = 22.0f * s;
                impact.bodyPitch = -8.0f;
                impact.bodyRoll = -3.0f * s;
            }
            // Directo: el hombro entra con todo el torso y la pierna de atrás empuja
            case CROSS -> {
                limb(windup, false, s, -8.0f, 2.0f, 16.0f, 116.0f);
                windup.bodyYaw = -24.0f * s;
                windup.bodyPitch = -1.0f;
                limb(impact, false, s, armAim, -18.0f, 0.0f, 3.0f);
                impact.bodyYaw = 36.0f * s;
                impact.bodyPitch = -13.0f;
                impact.bodyRoll = -5.0f * s;
            }
            // Gancho: el codo sube abierto por el lado y el puño cruza por delante, con el brazo a medio doblar
            case HOOK -> {
                limb(windup, false, s, -58.0f, 42.0f, 26.0f, 82.0f);
                windup.bodyYaw = -26.0f * s;
                windup.bodyRoll = 4.0f * s;
                limb(impact, false, s, armAim + 8.0f, -30.0f, 12.0f, 34.0f);
                impact.bodyYaw = 38.0f * s;
                impact.bodyPitch = -8.0f;
                impact.bodyRoll = -7.0f * s;
            }
            // Gancho hacia arriba: se agacha con el puño abajo y sube estirando las piernas
            case UPPER -> {
                limb(windup, false, s, 14.0f, 0.0f, 10.0f, 74.0f);
                windup.bodyPitch = -16.0f;
                windup.bodyYaw = -18.0f * s;
                windup.bodyRoll = 6.0f * s;
                limb(windup, true, -1, -42.0f, -4.0f, -3.0f, 66.0f);
                limb(windup, true, 1, 4.0f, 10.0f, 3.0f, 42.0f);
                limb(impact, false, s, Math.max(-150.0f, armAim - 12.0f), -14.0f, 0.0f, 38.0f);
                impact.bodyPitch = 3.0f;
                impact.bodyYaw = 26.0f * s;
                limb(impact, true, -1, -12.0f, -4.0f, -3.0f, 14.0f);
                limb(impact, true, 1, 14.0f, 10.0f, 3.0f, 4.0f);
            }
            // Martillazo: se estira hacia arriba con el puño detrás de la cabeza y cae con todo el cuerpo, doblando las rodillas
            case HAMMER -> {
                limb(windup, false, s, -150.0f, -6.0f, 8.0f, 72.0f);
                windup.bodyPitch = 7.0f;
                windup.bodyYaw = -12.0f * s;
                limb(windup, true, -1, -10.0f, -4.0f, -3.0f, 12.0f);
                limb(windup, true, 1, 10.0f, 10.0f, 3.0f, 6.0f);
                limb(impact, false, s, armAim - 6.0f, -12.0f, 0.0f, 8.0f);
                impact.bodyPitch = -24.0f;
                impact.bodyYaw = 14.0f * s;
                limb(impact, false, -s, 12.0f, 0.0f, 22.0f, 46.0f);
                limb(impact, true, -1, -46.0f, -4.0f, -3.0f, 72.0f);
                limb(impact, true, 1, 8.0f, 10.0f, 3.0f, 46.0f);
            }
            // Martillazo en diagonal: de arriba y por fuera, cruzando hacia dentro con el torso
            case HAMMER_DIAG -> {
                limb(windup, false, s, -132.0f, 28.0f, 34.0f, 80.0f);
                windup.bodyYaw = -26.0f * s;
                windup.bodyPitch = 5.0f;
                windup.bodyRoll = 5.0f * s;
                limb(windup, true, -1, -10.0f, -4.0f, -3.0f, 12.0f);
                limb(windup, true, 1, 10.0f, 10.0f, 3.0f, 6.0f);
                limb(impact, false, s, armAim - 4.0f, -28.0f, -8.0f, 12.0f);
                impact.bodyYaw = 32.0f * s;
                impact.bodyPitch = -21.0f;
                impact.bodyRoll = -6.0f * s;
                limb(impact, false, -s, 8.0f, 0.0f, 26.0f, 50.0f);
                limb(impact, true, -1, -42.0f, -4.0f, -3.0f, 66.0f);
                limb(impact, true, 1, 10.0f, 10.0f, 3.0f, 38.0f);
            }
            // Canto de la mano: el brazo sube abierto por el lado y corta en diagonal por delante, con el torso girando (el otro brazo, atrás)
            case CHOP -> {
                limb(windup, false, s, -122.0f, 18.0f, 42.0f, 86.0f);
                windup.bodyYaw = -28.0f * s;
                windup.bodyPitch = 3.0f;
                windup.bodyRoll = 5.0f * s;
                limb(impact, false, s, armAim, -24.0f, -8.0f, 6.0f);
                impact.bodyYaw = 36.0f * s;
                impact.bodyPitch = -7.0f;
                impact.bodyRoll = -6.0f * s;
                limb(impact, false, -s, 20.0f, 0.0f, 28.0f, 40.0f);
            }
            // Palma: el brazo se recoge junto al costado y sale recto hacia donde se mira, con el hombro entrando
            case PALM -> {
                limb(windup, false, s, 8.0f, 6.0f, 14.0f, 112.0f);
                windup.bodyYaw = -24.0f * s;
                windup.bodyPitch = 2.0f;
                limb(impact, false, s, armAim, -12.0f, 0.0f, 3.0f);
                impact.bodyYaw = 30.0f * s;
                impact.bodyPitch = -12.0f;
                limb(impact, false, -s, 16.0f, 0.0f, 30.0f, 58.0f);
            }
            // Tajada: la mano abierta viene de fuera y barre por delante hasta el otro lado; la otra ya se abre para la siguiente
            case SWIPE, SWIPE_ELF -> {
                // (mirando al suelo el brazo no baja del todo: colgando, el barrido no se vería)
                float sweep = Mth.clamp(-88.0f + lookPitch * 0.6f, -130.0f, -45.0f);
                limb(windup, false, s, sweep - 12.0f, 48.0f, 10.0f, 52.0f);
                windup.bodyYaw = -14.0f * s;
                windup.bodyRoll = 3.0f * s;
                limb(impact, false, s, sweep, -46.0f, 0.0f, 14.0f);
                limb(impact, false, -s, sweep + 14.0f, 36.0f, 10.0f, 72.0f);
                impact.bodyYaw = 20.0f * s;
                impact.bodyPitch = -7.0f - Math.max(0.0f, lookPitch) * 0.12f;
                impact.bodyRoll = -4.0f * s;
                stand(windup, 0.0f);
                stand(impact, 0.4f);
            }
            // Patada que barre como un tajo: la rodilla sube abierta por el lado y la pierna se estira cruzando por delante
            case SWEEP -> {
                limb(windup, true, s, -52.0f, 0.0f, 42.0f, 88.0f);
                limb(windup, true, -s, -8.0f, 0.0f, 0.0f, 20.0f);
                windup.bodyYaw = -25.0f * s;
                windup.bodyPitch = 4.0f;
                limb(impact, true, s, Math.min(-40.0f, legAim + 10.0f), 0.0f, -10.0f, 4.0f);
                limb(impact, true, -s, -6.0f, 0.0f, 0.0f, 16.0f);
                impact.bodyYaw = 30.0f * s;
                impact.bodyPitch = 8.0f;
                // El brazo del lado de la pierna, atrás; el otro, delante (equilibrio)
                limb(impact, false, s, 25.0f, 0.0f, 25.0f, 30.0f);
                limb(impact, false, -s, -45.0f, 0.0f, 15.0f, 70.0f);
            }
            // Patada frontal: la rodilla sube al pecho y la pierna sale recta hacia donde se mira, echando el cuerpo atrás
            case FRONT -> {
                limb(windup, true, s, -70.0f, 0.0f, 0.0f, 100.0f);
                limb(windup, true, -s, -8.0f, 0.0f, 0.0f, 20.0f);
                windup.bodyPitch = 4.0f;
                limb(impact, true, s, legAim, 0.0f, 0.0f, 3.0f);
                limb(impact, true, -s, -4.0f, 0.0f, 0.0f, 14.0f);
                impact.bodyPitch = 12.0f;
                limb(impact, false, s, 20.0f, 0.0f, 30.0f, 34.0f);
                limb(impact, false, -s, -30.0f, 0.0f, 30.0f, 60.0f);
            }
            // Pisotón: la rodilla sube al pecho y el pie baja de golpe contra el suelo
            case STOMP -> {
                limb(windup, true, s, -82.0f, 0.0f, 0.0f, 96.0f);
                limb(windup, true, -s, -4.0f, 0.0f, 0.0f, 10.0f);
                windup.bodyPitch = 5.0f;
                limb(windup, false, s, -20.0f, 0.0f, 34.0f, 60.0f);
                limb(windup, false, -s, -46.0f, 0.0f, 24.0f, 60.0f);
                limb(impact, true, s, -26.0f, 0.0f, 0.0f, 34.0f);
                limb(impact, true, -s, 10.0f, 0.0f, 0.0f, 30.0f);
                impact.bodyPitch = -16.0f;
                limb(impact, false, s, 18.0f, 0.0f, 32.0f, 34.0f);
                limb(impact, false, -s, 18.0f, 0.0f, 32.0f, 34.0f);
            }
            // Pisotón en diagonal: la rodilla sube por fuera y el pie baja cruzando hacia dentro
            case STOMP_DIAG -> {
                limb(windup, true, s, -72.0f, 0.0f, 32.0f, 92.0f);
                limb(windup, true, -s, -4.0f, 0.0f, 0.0f, 10.0f);
                windup.bodyYaw = -14.0f * s;
                windup.bodyPitch = 4.0f;
                limb(windup, false, s, -20.0f, 0.0f, 38.0f, 55.0f);
                limb(windup, false, -s, -40.0f, 0.0f, 24.0f, 60.0f);
                limb(impact, true, s, -26.0f, 0.0f, -8.0f, 32.0f);
                limb(impact, true, -s, 10.0f, 0.0f, 0.0f, 28.0f);
                impact.bodyYaw = 18.0f * s;
                impact.bodyPitch = -14.0f;
                limb(impact, false, s, 14.0f, 0.0f, 36.0f, 34.0f);
                limb(impact, false, -s, -16.0f, 0.0f, 26.0f, 50.0f);
            }
        }
    }
}
