package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// Las dos animaciones de la estocada del salto con espada (como el salto de Link en Ocarina of Time):
// - AIR: en el aire, el personaje agarra la espada con LAS DOS MANOS, juntas al centro del cuerpo, con la espada recta apuntando al
//   frente; el cuerpo algo inclinado hacia delante y las piernas en zancada (la derecha adelantada y flexionada, la izquierda
//   atrás). Se mantiene (bucle) hasta tocar el suelo
// - LAND: al caer, las manos y la espada conservan la misma postura (la misma dirección en el mundo) y las piernas hacen la
//   estocada: la DERECHA flexionada en el suelo, sosteniendo el cuerpo (el muslo hacia delante y la rodilla doblada), y la
//   IZQUIERDA completamente estirada hacia atrás. El cuerpo baja a la altura de esa pierna. Se queda así y luego se levanta
// Se construyen para diestros y zurdos (m = -1 espeja los brazos; las piernas son siempre la derecha y la izquierda del personaje).
//
// LA GEOMETRÍA: en Player Animator "body.pitch" negativo inclina TODO el personaje hacia delante, y el pitch de los brazos va
// "relativo al cuerpo". Con el cuerpo inclinado L grados, un brazo con pitch relativo A apunta en el mundo a (A + L) grados desde la
// vertical (-90 = horizontal al frente). Para que la espada quede RECTA con el cuerpo inclinado L: A = -90 - L. Por eso al cambiar
// la inclinación (al caer) los brazos se recalculan: las manos y la espada se quedan donde estaban en el mundo.
// Los grados están calculados a mano: si algo sale al revés en el juego, basta con cambiar el signo del número.
final class JumpStabAnimations {
    static final int LAND_LENGTH = Strike.JUMP_STAB.length;

    // Postura de combate con espada (la misma que WeaponAnimations) a la que se vuelve al acabar
    private static final double STANCE_ARM_PITCH = -60;
    private static final double STANCE_ARM_YAW = -10;
    private static final double STANCE_OTHER_PITCH = -35;
    private static final double STANCE_OTHER_YAW = 20;
    private static final double STANCE_LEAN = -5;
    // Hacia dónde apunta la hoja cuando va alineada con el brazo estirado (con +135 la punta salía mirando hacia ATRÁS)
    private static final double BLADE_ALIGNED = -80;

    // Inclinación del cuerpo en el aire y en la estocada (negativo = hacia delante) y brazo que deja la espada recta en cada una
    private static final double AIR_LEAN = -14;
    private static final double AIR_ARM = -90 + AIR_LEAN;
    private static final double LUNGE_LEAN = -58;
    // Al caer las manos van MÁS ABAJO que los hombros: el brazo apunta 35° por debajo de la horizontal (abs -55) y la hoja se gira (LUNGE_BLADE)
    // para seguir recta al frente, porque gira con el brazo
    private static final double LUNGE_ARM_ABS = -55;
    private static final double LUNGE_ARM = LUNGE_ARM_ABS + LUNGE_LEAN;
    private static final double LUNGE_BLADE = -50;
    // La cabeza compensa la inclinación para seguir mirando al frente (positivo = hacia arriba)
    private static final double AIR_HEAD = 10;
    private static final double LUNGE_HEAD = 48;
    // Las manos se juntan al centro del cuerpo: cada brazo gira hacia dentro (la espada apunta así hacia el centro)
    private static final double HANDS_IN = 14;
    // La estocada: cuánto baja el cuerpo entero (bloques) para que la pierna izquierda estirada toque el suelo con la punta del pie y
    // la derecha quede apoyada; el muslo derecho casi horizontal y la rodilla doblada para que la espinilla quede vertical
    private static final double LUNGE_DROP = -0.4;
    private static final double FRONT_THIGH = -103;
    private static final double FRONT_KNEE_BEND = 90;
    private static final double BACK_LEG = 4;
    // En el aire (la zancada del salto)
    private static final double AIR_FRONT_THIGH = -50;
    private static final double AIR_FRONT_KNEE_BEND = 70;
    private static final double AIR_BACK_LEG = 24;

    // Solo para las capturas de prueba (DevAnimShot): gira el personaje entero este ángulo para verlo de perfil. 0 = normal
    static double devBodyYaw = 0.0;
    // Solo para las capturas de prueba: valor de prueba de la rotación de la hoja (NaN = el normal, BLADE_ALIGNED)
    static double devItem = Double.NaN;

    private static double blade() {
        return Double.isNaN(devItem) ? BLADE_ALIGNED : devItem;
    }

    private static final KeyframeAnimation[] AIR = new KeyframeAnimation[2];
    private static final KeyframeAnimation[] LAND = new KeyframeAnimation[2];

    private JumpStabAnimations() {
    }

    static KeyframeAnimation air(boolean leftHanded) {
        int i = leftHanded ? 1 : 0;
        if (AIR[i] == null) {
            AIR[i] = buildAir(leftHanded);
        }
        return AIR[i];
    }

    static KeyframeAnimation land(boolean leftHanded) {
        int i = leftHanded ? 1 : 0;
        if (LAND[i] == null) {
            LAND[i] = buildLand(leftHanded);
        }
        return LAND[i];
    }

    // Para volver a construirlas (las capturas de prueba cambian devBodyYaw)
    static void clearCache() {
        AIR[0] = null;
        AIR[1] = null;
        LAND[0] = null;
        LAND[1] = null;
    }

    // Las dos, para construirlas al arrancar (si falla algo, que salga en el registro y no en pleno salto)
    static void warmUp() {
        air(false);
        air(true);
        land(false);
        land(true);
    }

    private static KeyframeAnimation buildAir(boolean leftHanded) {
        double m = leftHanded ? -1.0 : 1.0;
        return build("jump_stab_air" + (leftHanded ? "_left" : "_right"), 4, true, a -> {
            var main = leftHanded ? a.leftArm : a.rightArm;
            var other = leftHanded ? a.rightArm : a.leftArm;
            var item = leftHanded ? a.leftItem : a.rightItem;
            // De la postura de combate a la pose del salto en 3 ticks
            key(a.body.pitch, 0, STANCE_LEAN, Ease.LINEAR);
            key(a.body.pitch, 3, AIR_LEAN, Ease.OUTCUBIC);
            key(a.body.pitch, 4, AIR_LEAN, Ease.LINEAR);
            key(a.head.pitch, 0, 0, Ease.LINEAR);
            key(a.head.pitch, 3, AIR_HEAD, Ease.OUTCUBIC);
            key(a.head.pitch, 4, AIR_HEAD, Ease.LINEAR);
            devYaw(a, 0, 4);
            // Los dos brazos estirados al frente (la espada recta) y girados hacia dentro para juntar las manos al centro
            key(main.pitch, 0, STANCE_ARM_PITCH, Ease.LINEAR);
            key(main.pitch, 3, AIR_ARM, Ease.OUTCUBIC);
            key(main.pitch, 4, AIR_ARM, Ease.LINEAR);
            key(main.yaw, 0, STANCE_ARM_YAW * m, Ease.LINEAR);
            key(main.yaw, 3, -HANDS_IN * m, Ease.OUTCUBIC);
            key(main.yaw, 4, -HANDS_IN * m, Ease.LINEAR);
            key(other.pitch, 0, STANCE_OTHER_PITCH, Ease.LINEAR);
            key(other.pitch, 3, AIR_ARM, Ease.OUTCUBIC);
            key(other.pitch, 4, AIR_ARM, Ease.LINEAR);
            key(other.yaw, 0, STANCE_OTHER_YAW * m, Ease.LINEAR);
            key(other.yaw, 3, HANDS_IN * m, Ease.OUTCUBIC);
            key(other.yaw, 4, HANDS_IN * m, Ease.LINEAR);
            // La hoja alineada con el brazo: la punta mira al frente
            key(item.pitch, 0, 0, Ease.LINEAR);
            key(item.pitch, 3, blade(), Ease.OUTCUBIC);
            key(item.pitch, 4, blade(), Ease.LINEAR);
            // Zancada de salto: la pierna derecha adelantada con la rodilla flexionada, la izquierda atrás
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 3, AIR_FRONT_THIGH, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 4, AIR_FRONT_THIGH, Ease.LINEAR);
            key(a.rightLeg.bend, 0, 0, Ease.LINEAR);
            key(a.rightLeg.bend, 3, AIR_FRONT_KNEE_BEND, Ease.OUTCUBIC);
            key(a.rightLeg.bend, 4, AIR_FRONT_KNEE_BEND, Ease.LINEAR);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 3, AIR_BACK_LEG, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 4, AIR_BACK_LEG, Ease.LINEAR);
        });
    }

    private static KeyframeAnimation buildLand(boolean leftHanded) {
        double m = leftHanded ? -1.0 : 1.0;
        int end = LAND_LENGTH;
        // Cuánto dura con la estocada hecha: hasta el tick 12 (luego se levanta hasta el final). El bloqueo de movimiento lo pone
        // JumpStabController con jumpStabRecoverySeconds
        int up = 12;
        return build("jump_stab_land" + (leftHanded ? "_left" : "_right"), end, false, a -> {
            var main = leftHanded ? a.leftArm : a.rightArm;
            var other = leftHanded ? a.rightArm : a.leftArm;
            var item = leftHanded ? a.leftItem : a.rightItem;
            // El cuerpo baja y se inclina un poco más hacia delante (la estocada); la cabeza sigue mirando al frente
            key(a.body.pitch, 0, AIR_LEAN, Ease.LINEAR);
            key(a.body.pitch, 2, LUNGE_LEAN, Ease.INCUBIC);
            key(a.body.pitch, up, LUNGE_LEAN, Ease.LINEAR);
            key(a.body.pitch, end, STANCE_LEAN, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, LUNGE_DROP, Ease.INCUBIC);
            key(a.body.y, up, LUNGE_DROP, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.head.pitch, 0, AIR_HEAD, Ease.LINEAR);
            key(a.head.pitch, 2, LUNGE_HEAD, Ease.INCUBIC);
            key(a.head.pitch, up, LUNGE_HEAD, Ease.LINEAR);
            key(a.head.pitch, end, 0, Ease.INOUTSINE);
            devYaw(a, 0, end);
            // Las manos y la espada CONSERVAN la postura: el brazo se recalcula con la inclinación nueva para que la espada siga
            // recta al frente
            key(main.pitch, 0, AIR_ARM, Ease.LINEAR);
            key(main.pitch, 2, LUNGE_ARM, Ease.INCUBIC);
            key(main.pitch, up, LUNGE_ARM, Ease.LINEAR);
            key(main.pitch, end, STANCE_ARM_PITCH, Ease.INOUTSINE);
            key(main.yaw, 0, -HANDS_IN * m, Ease.LINEAR);
            key(main.yaw, up, -HANDS_IN * m, Ease.LINEAR);
            key(main.yaw, end, STANCE_ARM_YAW * m, Ease.INOUTSINE);
            key(other.pitch, 0, AIR_ARM, Ease.LINEAR);
            key(other.pitch, 2, LUNGE_ARM, Ease.INCUBIC);
            key(other.pitch, up, LUNGE_ARM, Ease.LINEAR);
            key(other.pitch, end, STANCE_OTHER_PITCH, Ease.INOUTSINE);
            key(other.yaw, 0, HANDS_IN * m, Ease.LINEAR);
            key(other.yaw, up, HANDS_IN * m, Ease.LINEAR);
            key(other.yaw, end, STANCE_OTHER_YAW * m, Ease.INOUTSINE);
            key(item.pitch, 0, blade(), Ease.LINEAR);
            key(item.pitch, 2, LUNGE_BLADE, Ease.INCUBIC);
            key(item.pitch, up, LUNGE_BLADE, Ease.LINEAR);
            key(item.pitch, end, 0, Ease.INOUTSINE);
            // La pierna derecha: el muslo casi horizontal hacia delante y la rodilla doblada (la espinilla vertical, el pie en el
            // suelo), sosteniendo el cuerpo
            key(a.rightLeg.pitch, 0, AIR_FRONT_THIGH, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, FRONT_THIGH, Ease.INCUBIC);
            key(a.rightLeg.pitch, up, FRONT_THIGH, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightLeg.bend, 0, AIR_FRONT_KNEE_BEND, Ease.LINEAR);
            key(a.rightLeg.bend, 2, FRONT_KNEE_BEND, Ease.INCUBIC);
            key(a.rightLeg.bend, up, FRONT_KNEE_BEND, Ease.LINEAR);
            key(a.rightLeg.bend, end, 0, Ease.INOUTSINE);
            // La izquierda, completamente estirada hacia atrás (sin doblar), con la punta del pie en el suelo
            key(a.leftLeg.pitch, 0, AIR_BACK_LEG, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, BACK_LEG, Ease.INCUBIC);
            key(a.leftLeg.pitch, up, BACK_LEG, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
        });
    }

    // (solo pruebas) gira el personaje entero para verlo de perfil
    private static void devYaw(dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder a, int from, int to) {
        if (devBodyYaw != 0.0) {
            key(a.body.yaw, from, devBodyYaw, Ease.LINEAR);
            key(a.body.yaw, to, devBodyYaw, Ease.LINEAR);
        }
    }
}
