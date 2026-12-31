package com.comfyghoster.comfyscombat.client;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.util.Mth;

// LA TABLA DE LOS GOLPES CON HERRAMIENTA (los usa la capa ToolSwing). Para cada herramienta (ToolKind) hay:
//  - el golpe con el bloque ADECUADO (el pico contra la piedra, el hacha contra la madera, la pala contra la tierra...)
//  - el golpe TORPE, contra un bloque que no es el suyo (el pico se clava en la tierra y hay que tirar de él, el hacha y la pala rebotan en
//    la piedra y vibran, la espada pica con la punta...): así nunca sale el balanceo de Minecraft
//  - a DOS MANOS (la otra mano vacía) o a UNA (la otra lleva algo). La versión a una mano se saca sola de la de dos (oneHanded): el
//    brazo libre lleva lo suyo (una antorcha, que la alza Comfy's Animations; un escudo o cualquier otra cosa, recogido delante)
//  - el gesto de USARLA sobre un bloque (botón derecho): arar con la azada, hacer camino con la pala, descortezar con el hacha
// Cada golpe son tres poses (CARGA arriba, IMPACTO en el bloque y DESPUÉS del impacto: el rebote, el tirón o la palanca) y cómo se reparte
// el ciclo entre ellas. El ciclo ACABA en el impacto: así el golpe cae justo cuando el bloque se rompe (ver ToolSwing).
// Para AÑADIR UNA HERRAMIENTA: un valor en ToolKind y sus golpes en el bloque static de aquí abajo.
// Ángulos en grados, para un diestro (los zurdos, en espejo). Brazos: pitch negativo = hacia delante y arriba (-90 al frente, -180 arriba);
// yaw positivo = la mano hacia la derecha del jugador; codo y rodilla, grados de doblez (0 = recto). Poco movimiento de torso, a propósito:
// el peso lo ponen los brazos, las rodillas y el ritmo, no el cuerpo entero
final class ToolSwings {
    // Una pose: torso, brazo de la herramienta ("main"), el otro brazo, la herramienta en la mano y las rodillas
    static final class Pose {
        float bodyPitch;
        float bodyYaw;
        float bodyRoll;
        float bodyY;
        final float[] main = new float[4];
        final float[] other = new float[4];
        final float[] item = new float[3];
        float knee;
        // Cuánto siguen los brazos a la mirada (0 = nada, 1 = entero): el impacto apunta adonde se mira; la carga, casi nada
        float mainAim;
        float otherAim;
        // Cuánto se inclina el torso de más al mirar hacia abajo (por cada grado)
        float bodyAim;

        Pose body(float pitch, float yaw, float roll, float y) {
            bodyPitch = pitch;
            bodyYaw = yaw;
            bodyRoll = roll;
            bodyY = y;
            return this;
        }

        Pose main(float pitch, float yaw, float roll, float bend) {
            set(main, pitch, yaw, roll, bend);
            return this;
        }

        Pose other(float pitch, float yaw, float roll, float bend) {
            set(other, pitch, yaw, roll, bend);
            return this;
        }

        Pose item(float pitch, float yaw, float roll) {
            item[0] = pitch;
            item[1] = yaw;
            item[2] = roll;
            return this;
        }

        Pose knee(float degrees) {
            knee = degrees;
            return this;
        }

        Pose aim(float mainFollow, float otherFollow, float bodyFollow) {
            mainAim = mainFollow;
            otherAim = otherFollow;
            bodyAim = bodyFollow;
            return this;
        }

        private static void set(float[] arm, float pitch, float yaw, float roll, float bend) {
            arm[0] = pitch;
            arm[1] = yaw;
            arm[2] = roll;
            arm[3] = bend;
        }

        Pose copy() {
            Pose p = new Pose();
            p.copyFrom(this);
            return p;
        }

        void copyFrom(Pose o) {
            bodyPitch = o.bodyPitch;
            bodyYaw = o.bodyYaw;
            bodyRoll = o.bodyRoll;
            bodyY = o.bodyY;
            System.arraycopy(o.main, 0, main, 0, 4);
            System.arraycopy(o.other, 0, other, 0, 4);
            System.arraycopy(o.item, 0, item, 0, 3);
            knee = o.knee;
            mainAim = o.mainAim;
            otherAim = o.otherAim;
            bodyAim = o.bodyAim;
        }

        static void lerp(Pose out, Pose a, Pose b, float t) {
            out.bodyPitch = Mth.lerp(t, a.bodyPitch, b.bodyPitch);
            out.bodyYaw = Mth.lerp(t, a.bodyYaw, b.bodyYaw);
            out.bodyRoll = Mth.lerp(t, a.bodyRoll, b.bodyRoll);
            out.bodyY = Mth.lerp(t, a.bodyY, b.bodyY);
            for (int i = 0; i < 4; i++) {
                out.main[i] = Mth.lerp(t, a.main[i], b.main[i]);
                out.other[i] = Mth.lerp(t, a.other[i], b.other[i]);
            }
            for (int i = 0; i < 3; i++) {
                out.item[i] = Mth.lerp(t, a.item[i], b.item[i]);
            }
            out.knee = Mth.lerp(t, a.knee, b.knee);
            out.mainAim = Mth.lerp(t, a.mainAim, b.mainAim);
            out.otherAim = Mth.lerp(t, a.otherAim, b.otherAim);
            out.bodyAim = Mth.lerp(t, a.bodyAim, b.bodyAim);
        }
    }

    // Un golpe (en bucle mientras se pica, o una sola vez al usar la herramienta)
    static final class Motion {
        final String name;
        final Pose raised;
        final Pose impact;
        final Pose after;
        // Ticks que dura un golpe a su ritmo natural, y lo más rápido y lo más lento que se deja llevar para ir al compás del bloque
        float ideal = 10.0f;
        float min = 5.0f;
        float max = 15.0f;
        // El ciclo (de 0 a 1, el impacto al final): hasta "settle" pasa del impacto a la pose de después; hasta "wind" carga (sube) y el resto
        // es el golpe, cada vez más rápido. "hold" = la parte del principio en que se queda quieto en el impacto (el peso del golpe)
        float settle = 0.22f;
        float wind = 0.62f;
        float hold = 0.25f;
        // Vibración después del impacto (grados; el rebote en un bloque duro)
        float shake;
        // Golpes alternos (la espada: un tajo de derecha, otro de revés)
        boolean alternate;
        // ¿Con las dos manos en el mango?
        boolean twoHands = true;
        // La versión a una mano de este golpe (se calcula al crearlo)
        Motion oneHand;

        Motion(String name, Pose raised, Pose impact, Pose after) {
            this.name = name;
            this.raised = raised;
            this.impact = impact;
            this.after = after;
        }

        Motion timing(float ideal, float min, float max) {
            this.ideal = ideal;
            this.min = min;
            this.max = max;
            return this;
        }

        Motion phases(float settle, float wind, float hold) {
            this.settle = settle;
            this.wind = wind;
            this.hold = hold;
            return this;
        }

        Motion shake(float degrees) {
            this.shake = degrees;
            return this;
        }

        Motion alternate() {
            this.alternate = true;
            return this;
        }

        Motion oneHanded() {
            this.twoHands = false;
            return this;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    // Los golpes de cada herramienta: [0] = adecuado, [1] = torpe
    private static final Map<ToolKind, Motion[]> LOOPS = new EnumMap<>(ToolKind.class);
    private static final Map<ToolKind, Motion> USES = new EnumMap<>(ToolKind.class);

    // El brazo libre cuando la otra mano lleva algo que no es una antorcha (un escudo, comida, un bloque...): recogido delante, a la altura
    // de la cintura, acompañando un poco el golpe
    private static final float[] CARRY_RAISED = { -32.0f, 14.0f, -6.0f, 48.0f };
    private static final float[] CARRY_IMPACT = { -24.0f, 10.0f, -10.0f, 40.0f };

    private ToolSwings() {
    }

    static Pose pose() {
        return new Pose();
    }

    // El golpe en bucle al picar con esta herramienta
    static Motion loop(ToolKind kind, boolean suits, boolean twoHands) {
        Motion[] pair = LOOPS.get(kind);
        Motion m = pair[suits ? 0 : 1];
        return twoHands || !m.twoHands ? m : m.oneHand;
    }

    // El gesto de usarla (botón derecho) sobre un bloque, o null si no tiene
    static Motion use(ToolKind kind, boolean twoHands) {
        Motion m = USES.get(kind);
        if (m == null) {
            return null;
        }
        return twoHands || !m.twoHands ? m : m.oneHand;
    }

    private static void loops(ToolKind kind, Motion suits, Motion clumsy) {
        LOOPS.put(kind, new Motion[] { withOneHand(suits), withOneHand(clumsy) });
    }

    // La versión a UNA MANO de un golpe a dos manos: el brazo de la herramienta, sin la otra mano que lo cierre hacia el centro, va algo más
    // abierto, carga menos alto y dobla más el codo; el torso gira la mitad; el otro brazo, recogido (CARRY_*). Golpes ya a una mano: igual
    private static Motion withOneHand(Motion m) {
        if (!m.twoHands) {
            m.oneHand = m;
            return m;
        }
        Pose raised = oneHandPose(m.raised, CARRY_RAISED, 14.0f);
        Pose impact = oneHandPose(m.impact, CARRY_IMPACT, 0.0f);
        Pose after = oneHandPose(m.after, CARRY_IMPACT, 4.0f);
        Motion one = new Motion(m.name + "_one_hand", raised, impact, after).timing(m.ideal, m.min, m.max)
                .phases(m.settle, m.wind, m.hold).shake(m.shake).oneHanded();
        one.alternate = m.alternate;
        m.oneHand = one;
        return m;
    }

    private static Pose oneHandPose(Pose two, float[] carry, float lower) {
        Pose p = two.copy();
        // (cargando por encima de la cabeza a una mano se iría muy atrás: baja un poco)
        if (p.main[0] < -120.0f) {
            p.main[0] += lower;
        }
        p.main[1] += 10.0f;
        p.main[3] += 8.0f;
        p.bodyYaw *= 0.5f;
        p.bodyRoll *= 0.5f;
        System.arraycopy(carry, 0, p.other, 0, 4);
        p.otherAim = 0.0f;
        return p;
    }

    static {
        // ---- PICO contra piedra, minerales...: un picazo por encima del hombro. Sube a dos manos con los codos doblados, cae en arco hasta el
        // bloque de la mira (las rodillas ceden un poco con el golpe) y se queda un instante clavado antes de volver a cargar
        Pose pickUp = pose().body(-3, -7, 0, 0).main(-158, 6, 8, 58).other(-150, 26, -6, 66).knee(10).aim(0.15f, 0.15f, 0.0f);
        Pose pickHit = pose().body(7, 5, 0, -0.05f).main(-72, -10, -4, 14).other(-66, 30, 4, 30).knee(22).aim(0.75f, 0.75f, 0.12f);
        Pose pickAfter = pose().body(6, 4, 0, -0.04f).main(-80, -8, -2, 22).other(-74, 28, 2, 36).knee(18).aim(0.7f, 0.7f, 0.1f);
        Motion pick = new Motion("pickaxe", pickUp, pickHit, pickAfter).timing(10.0f, 6.0f, 15.0f).phases(0.2f, 0.62f, 0.3f);
        // ---- PICO contra tierra, madera, arena...: no es lo suyo. Sube menos, la punta se CLAVA y hay que tirar de él hacia atrás (un tirón con
        // el cuerpo echándose atrás y un temblor), más lento, como cansado
        Pose pickBadUp = pose().body(-2, -5, 0, 0).main(-140, 6, 8, 50).other(-134, 26, -6, 58).knee(8).aim(0.1f, 0.1f, 0.0f);
        Pose pickBadHit = pose().body(6, 4, 0, -0.04f).main(-70, -10, -4, 12).other(-64, 30, 4, 28).knee(20).aim(0.75f, 0.75f, 0.1f);
        Pose pickBadPull = pose().body(-5, 2, 0, -0.02f).main(-52, -6, -2, 42).other(-48, 26, 2, 52).knee(14).aim(0.7f, 0.7f, 0.0f);
        Motion pickBad = new Motion("pickaxe_stuck", pickBadUp, pickBadHit, pickBadPull).timing(13.0f, 8.0f, 18.0f).phases(0.36f, 0.72f, 0.35f)
                .shake(3.5f);
        loops(ToolKind.PICKAXE, pick, pickBad);

        // ---- HACHA contra madera: hachazo en diagonal desde el hombro del hacha (las manos atrás, junto a la oreja) hasta el tronco, cruzando
        // por delante; la hoja va de lado, como al talar
        Pose axeUp = pose().body(0, -12, 0, 0).main(-128, 48, 22, 52).other(-118, 62, 8, 72).item(0, 0, -25).knee(10).aim(0.1f, 0.1f, 0.0f);
        Pose axeHit = pose().body(5, 10, 0, -0.04f).main(-84, -22, -8, 14).other(-80, 6, -2, 34).item(0, 0, -35).knee(20).aim(0.55f, 0.55f, 0.1f);
        Pose axeAfter = pose().body(4, 12, 0, -0.03f).main(-80, -28, -10, 20).other(-76, 0, -4, 40).item(0, 0, -35).knee(16).aim(0.5f, 0.5f, 0.08f);
        Motion axe = new Motion("axe", axeUp, axeHit, axeAfter).timing(10.0f, 6.0f, 15.0f).phases(0.2f, 0.62f, 0.3f);
        // ---- HACHA contra piedra, tierra...: el golpe REBOTA. Los brazos salen despedidos hacia arriba y atrás, el hacha vibra y el cuerpo
        // se echa atrás (como al dar contra algo que no cede)
        Pose axeBadUp = pose().body(0, -9, 0, 0).main(-118, 40, 18, 48).other(-110, 56, 6, 66).item(0, 0, -20).knee(8).aim(0.1f, 0.1f, 0.0f);
        Pose axeBadHit = pose().body(4, 8, 0, -0.03f).main(-82, -16, -6, 14).other(-78, 10, -2, 32).item(0, 0, -30).knee(18).aim(0.55f, 0.55f, 0.08f);
        Pose axeBadBounce = pose().body(-5, 2, 0, 0).main(-112, 10, 6, 36).other(-104, 30, 0, 50).item(-12, 0, -20).knee(12).aim(0.4f, 0.4f, 0.0f);
        Motion axeBad = new Motion("axe_bounce", axeBadUp, axeBadHit, axeBadBounce).timing(12.0f, 7.0f, 17.0f).phases(0.34f, 0.68f, 0.15f)
                .shake(6.0f);
        loops(ToolKind.AXE, axe, axeBad);
        // (el MAZO pica como el hacha: el mismo golpe pesado a dos manos)
        loops(ToolKind.MACE, axe, axeBad);

        // ---- PALA contra tierra, arena, grava, nieve: CAVAR. La pala atrás, a la altura de la cadera (la mano de atrás baja, la de delante en
        // el mango); se hunde hacia delante y abajo en el bloque (las rodillas empujan) y luego hace PALANCA: la mano de atrás baja y la de
        // delante sube, levantando la tierra
        Pose digBack = pose().body(-2, -6, 0, 0).main(-32, 12, 4, 56).other(-78, 30, -4, 44).item(-20, 0, 0).knee(12).aim(0.2f, 0.25f, 0.0f);
        Pose digIn = pose().body(9, 4, 0, -0.06f).main(-62, -2, 0, 16).other(-74, 24, 2, 18).item(-15, 0, 0).knee(26).aim(0.8f, 0.8f, 0.15f);
        Pose digLever = pose().body(3, 0, 0, -0.03f).main(-26, 4, 2, 30).other(-100, 26, 0, 30).item(10, 0, 0).knee(16).aim(0.5f, 0.55f, 0.05f);
        Motion dig = new Motion("shovel", digBack, digIn, digLever).timing(11.0f, 6.0f, 16.0f).phases(0.42f, 0.64f, 0.2f);
        // ---- PALA contra piedra, madera...: se clava de punta y no entra: REBOTA hacia atrás con un temblor en las manos
        Pose digBadBack = pose().body(-2, -5, 0, 0).main(-36, 10, 4, 52).other(-80, 28, -4, 42).item(-20, 0, 0).knee(10).aim(0.2f, 0.25f, 0.0f);
        Pose digBadIn = pose().body(7, 3, 0, -0.04f).main(-64, -2, 0, 16).other(-76, 24, 2, 18).item(-15, 0, 0).knee(20).aim(0.8f, 0.8f, 0.12f);
        Pose digBadBounce = pose().body(-4, -2, 0, 0).main(-44, 8, 4, 44).other(-86, 28, -2, 36).item(-25, 0, 0).knee(12).aim(0.6f, 0.6f, 0.0f);
        Motion digBad = new Motion("shovel_bounce", digBadBack, digBadIn, digBadBounce).timing(12.0f, 7.0f, 17.0f).phases(0.36f, 0.68f, 0.12f)
                .shake(5.0f);
        loops(ToolKind.SHOVEL, dig, digBad);

        // ---- AZADA contra hojas, heno, musgo...: golpes cortos de arriba abajo, tirando luego hacia uno mismo (como quien escarda)
        Pose hoeUp = pose().body(-2, -4, 0, 0).main(-128, 8, 6, 50).other(-116, 26, -4, 58).knee(8).aim(0.15f, 0.15f, 0.0f);
        Pose hoeHit = pose().body(7, 3, 0, -0.04f).main(-58, -6, -2, 14).other(-54, 26, 2, 24).knee(20).aim(0.8f, 0.8f, 0.12f);
        Pose hoePull = pose().body(5, 2, 0, -0.03f).main(-34, -4, 0, 40).other(-36, 24, 2, 48).knee(16).aim(0.6f, 0.6f, 0.1f);
        Motion hoe = new Motion("hoe", hoeUp, hoeHit, hoePull).timing(9.0f, 5.0f, 14.0f).phases(0.34f, 0.64f, 0.2f);
        // ---- AZADA contra lo que no es suyo (tierra, piedra...): rasca. Sube poco, rasca hacia atrás con un temblor, sin ganas
        Pose hoeBadUp = pose().body(-1, -3, 0, 0).main(-104, 8, 6, 46).other(-96, 26, -4, 54).knee(6).aim(0.2f, 0.2f, 0.0f);
        Pose hoeBadHit = pose().body(5, 2, 0, -0.03f).main(-60, -6, -2, 14).other(-56, 26, 2, 24).knee(16).aim(0.8f, 0.8f, 0.1f);
        Pose hoeBadScrape = pose().body(3, 1, 0, -0.02f).main(-40, -4, 0, 34).other(-42, 24, 2, 42).knee(12).aim(0.7f, 0.7f, 0.06f);
        Motion hoeBad = new Motion("hoe_scrape", hoeBadUp, hoeBadHit, hoeBadScrape).timing(12.0f, 7.0f, 17.0f).phases(0.4f, 0.72f, 0.1f)
                .shake(3.0f);
        loops(ToolKind.HOE, hoe, hoeBad);

        // ---- ESPADA contra telarañas, hojas, plantas, bambú: tajos rápidos a una mano, uno de derecha y otro de revés. El otro brazo, abierto
        // para el equilibrio
        Pose cutUp = pose().body(0, -6, 0, 0).main(-122, 42, 30, 38).other(-22, 0, -16, 22).item(0, 0, 0).knee(8).aim(0.2f, 0.0f, 0.0f);
        Pose cutHit = pose().body(3, 7, 0, -0.03f).main(-76, -30, -14, 10).other(-30, 0, -20, 26).item(0, 0, 0).knee(14).aim(0.6f, 0.0f, 0.08f);
        Pose cutAfter = pose().body(3, 8, 0, -0.02f).main(-70, -40, -18, 14).other(-28, 0, -18, 24).item(0, 0, 0).knee(12).aim(0.55f, 0.0f, 0.06f);
        Motion cut = new Motion("sword_cut", cutUp, cutHit, cutAfter).timing(7.0f, 5.0f, 11.0f).phases(0.18f, 0.58f, 0.25f).alternate().oneHanded();
        // ---- ESPADA contra piedra, tierra, madera...: no corta: PICA CON LA PUNTA, la hoja recta hacia el bloque, con el brazo recogido y
        // estirándose; al dar, la mano tiembla y retrocede un poco
        Pose pokeBack = pose().body(-2, -6, 0, 0).main(-50, 16, 6, 78).other(-24, 0, -16, 24).item(-78, 0, 0).knee(8).aim(0.5f, 0.0f, 0.0f);
        Pose pokeHit = pose().body(5, 4, 0, -0.03f).main(-84, -6, -2, 6).other(-30, 0, -20, 26).item(-82, 0, 0).knee(14).aim(0.85f, 0.0f, 0.08f);
        Pose pokeRecoil = pose().body(1, 1, 0, -0.01f).main(-74, 0, 0, 30).other(-26, 0, -18, 24).item(-80, 0, 0).knee(10).aim(0.8f, 0.0f, 0.04f);
        Motion poke = new Motion("sword_poke", pokeBack, pokeHit, pokeRecoil).timing(10.0f, 6.0f, 15.0f).phases(0.32f, 0.66f, 0.15f)
                .shake(4.0f).oneHanded();
        loops(ToolKind.SWORD, cut, poke);

        // ---- OTRO OBJETO (tridente, maza, tijeras, un arma de otro mod...): si le va al bloque (las tijeras a la lana), golpes cortos y rápidos;
        // si no, un "porrazo": sube poco, golpea y rebota con un temblor
        Pose tapUp = pose().body(0, -4, 0, 0).main(-118, 12, 10, 44).other(-22, 0, -14, 22).knee(6).aim(0.2f, 0.0f, 0.0f);
        Pose tapHit = pose().body(4, 4, 0, -0.03f).main(-70, -10, -4, 12).other(-28, 0, -18, 24).knee(14).aim(0.7f, 0.0f, 0.08f);
        Pose tapAfter = pose().body(3, 3, 0, -0.02f).main(-76, -8, -2, 18).other(-26, 0, -16, 24).knee(12).aim(0.65f, 0.0f, 0.06f);
        Motion tap = new Motion("item_tap", tapUp, tapHit, tapAfter).timing(8.0f, 5.0f, 13.0f).phases(0.2f, 0.6f, 0.25f).oneHanded();
        Pose bonkUp = pose().body(-1, -3, 0, 0).main(-126, 10, 10, 40).other(-22, 0, -14, 22).knee(6).aim(0.15f, 0.0f, 0.0f);
        Pose bonkHit = pose().body(4, 3, 0, -0.03f).main(-72, -8, -4, 12).other(-28, 0, -18, 24).knee(14).aim(0.7f, 0.0f, 0.08f);
        Pose bonkBounce = pose().body(-3, 0, 0, 0).main(-100, 4, 4, 30).other(-24, 0, -16, 22).knee(10).aim(0.45f, 0.0f, 0.0f);
        Motion bonk = new Motion("item_bonk", bonkUp, bonkHit, bonkBounce).timing(12.0f, 7.0f, 17.0f).phases(0.36f, 0.7f, 0.12f).shake(5.0f)
                .oneHanded();
        loops(ToolKind.OTHER, tap, bonk);

        // ---- USAR LA HERRAMIENTA (botón derecho, una vez): ver ToolSwing.USE_*
        // Azada: ARAR. Sube, la clava en la tierra delante y tira de ella hacia los pies, removiendo
        Pose tillUp = pose().body(-2, -4, 0, 0).main(-120, 8, 6, 48).other(-110, 26, -4, 56).knee(8).aim(0.15f, 0.15f, 0.0f);
        Pose tillIn = pose().body(8, 3, 0, -0.05f).main(-52, -6, -2, 14).other(-48, 26, 2, 22).knee(22).aim(0.8f, 0.8f, 0.14f);
        Pose tillPull = pose().body(6, 2, 0, -0.04f).main(-24, -4, 0, 44).other(-28, 24, 2, 52).knee(18).aim(0.55f, 0.55f, 0.12f);
        USES.put(ToolKind.HOE, withOneHand(new Motion("hoe_till", tillUp, tillIn, tillPull)));
        // Pala: HACER CAMINO. La pala plana, aplasta la hierba de delante y la empuja un poco hacia delante, alisando
        Pose pathUp = pose().body(-1, -3, 0, 0).main(-58, 10, 4, 40).other(-92, 28, -2, 34).item(-30, 0, 0).knee(8).aim(0.3f, 0.3f, 0.0f);
        Pose pathPress = pose().body(8, 2, 0, -0.05f).main(-50, 0, 0, 20).other(-70, 24, 2, 20).item(-40, 0, 0).knee(22).aim(0.75f, 0.75f, 0.12f);
        Pose pathPush = pose().body(7, 2, 0, -0.04f).main(-64, -2, 0, 10).other(-84, 22, 2, 12).item(-40, 0, 0).knee(18).aim(0.8f, 0.8f, 0.12f);
        USES.put(ToolKind.SHOVEL, withOneHand(new Motion("shovel_path", pathUp, pathPress, pathPush)));
        // Hacha: DESCORTEZAR. Apoya la hoja en el tronco y la arrastra hacia abajo, arrancando la corteza
        Pose stripUp = pose().body(0, -5, 0, 0).main(-118, 18, 10, 46).other(-108, 40, 0, 60).item(0, 0, -15).knee(6).aim(0.3f, 0.3f, 0.0f);
        Pose stripOn = pose().body(3, 3, 0, -0.02f).main(-92, -8, -2, 22).other(-86, 18, 0, 36).item(0, 0, -20).knee(12).aim(0.6f, 0.6f, 0.06f);
        Pose stripDrag = pose().body(5, 2, 0, -0.03f).main(-58, -6, 0, 30).other(-54, 18, 0, 42).item(0, 0, -20).knee(16).aim(0.6f, 0.6f, 0.08f);
        USES.put(ToolKind.AXE, withOneHand(new Motion("axe_strip", stripUp, stripOn, stripDrag)));
    }
}
