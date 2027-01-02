package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones de los golpes de PICO, PALA, AZADA y del ESCUDO EN LA MANO PRINCIPAL (las llama WeaponAnimations, que les pone luego la
// guardia, los codos, el contrapeso del brazo libre, el movimiento del cuerpo y las piernas de BodyMotion).
// Mismo convenio que WeaponAnimations: escrito para un diestro (herramienta en el brazo derecho) y "m" = -1 espeja para los zurdos.
// - brazo: pitch negativo = alzarlo hacia delante (-90 horizontal, -180 por encima de la cabeza); yaw positivo = hacia fuera (para el
//   brazo de la herramienta, hacia su lado)
// - torso: yaw positivo = girar a la izquierda; pitch positivo = arquearse atrás, negativo = doblarse hacia delante
// - objeto: pitch positivo = la cabeza de la herramienta cae hacia delante (de punta / de filo); roll = gira sobre el mango
// Las herramientas de dos manos llevan el otro brazo cerca del mango, y además TwoHandGrip le pone la mano EXACTAMENTE en el mango cada
// fotograma (si la otra mano está libre). Los tiempos: preparación con el peso (anticipación), golpe rápido y recuperación más lenta
final class ToolAnimations {
    private ToolAnimations() {
    }

    static boolean handles(Strike strike) {
        return strike.isTool() || strike.isShieldHand();
    }

    static void animate(AnimationBuilder a, Strike strike, StateCollection main, StateCollection other, StateCollection mainLeg,
            StateCollection otherLeg, double m) {
        int end = strike.length;
        switch (strike) {
            // ==== PICO
            // Picotazo: sube el pico por encima del hombro (el torso se enrosca hacia la mano) y lo baja de punta en un arco corto y seco
            // hasta el pecho del rival; el otro brazo lo acompaña en el mango
            case PICK_PECK, PICK_PECK_BACK -> {
                double s = strike == Strike.PICK_PECK ? 1.0 : -1.0;
                key(main.pitch, 2, -150, Ease.INQUAD);
                key(main.pitch, 4, -62, Ease.OUTQUAD);
                key(main.pitch, 6, -48, Ease.OUTBACK);
                key(main.yaw, 2, 28 * s * m, Ease.INQUAD);
                key(main.yaw, 4, -6 * s * m, Ease.OUTQUAD);
                key(main.yaw, 6, -18 * s * m, Ease.OUTBACK);
                key(other.pitch, 2, -140, Ease.INQUAD);
                key(other.pitch, 4, -58, Ease.OUTQUAD);
                key(other.pitch, 6, -45, Ease.OUTBACK);
                key(other.yaw, 2, -10 * s * m, Ease.INQUAD);
                key(other.yaw, 4, 18 * m, Ease.OUTQUAD);
                key(other.yaw, 6, 14 * m, Ease.OUTBACK);
                key(a.body.yaw, 2, -26 * s * m, Ease.INQUAD);
                key(a.body.yaw, 4, 14 * s * m, Ease.OUTQUAD);
                key(a.body.yaw, 6, 20 * s * m, Ease.OUTBACK);
                key(a.body.pitch, 2, 9, Ease.INQUAD);
                key(a.body.pitch, 4, -20, Ease.OUTQUAD);
                key(a.body.pitch, 6, -16, Ease.OUTBACK);
            }
            // De arriba abajo: las dos manos suben el pico muy por detrás de la cabeza (el cuerpo arqueado, un instante arriba) y cae de
            // punta doblándose entero
            case PICK_OVERHEAD -> {
                key(main.pitch, 4, -176, Ease.OUTQUAD);
                key(main.pitch, 5, -180, Ease.INCUBIC);
                key(main.pitch, 7, -42, Ease.OUTQUAD);
                key(main.pitch, 10, -46, Ease.LINEAR);
                key(main.yaw, 4, -6 * m, Ease.OUTQUAD);
                key(main.yaw, 7, -10 * m, Ease.LINEAR);
                key(other.pitch, 4, -168, Ease.OUTQUAD);
                key(other.pitch, 5, -172, Ease.INCUBIC);
                key(other.pitch, 7, -46, Ease.OUTQUAD);
                key(other.pitch, 10, -50, Ease.LINEAR);
                key(other.yaw, 4, 12 * m, Ease.OUTQUAD);
                key(other.yaw, 7, 16 * m, Ease.LINEAR);
                key(a.body.pitch, 4, 16, Ease.OUTQUAD);
                key(a.body.pitch, 5, 18, Ease.INCUBIC);
                key(a.body.pitch, 7, -32, Ease.OUTQUAD);
                key(a.body.pitch, 10, -28, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 4, 0.04, Ease.OUTQUAD);
                key(a.body.y, 7, -0.2, Ease.OUTQUAD);
                key(a.body.y, 10, -0.18, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
            }
            // Clavar y arrancar: lo sube y lo CLAVA de punta (impacto 1, el cuerpo doblado encima); se queda un instante clavado, se echa
            // atrás tirando con las dos manos (el cuerpo se retrasa) y lo ARRANCA hacia arriba (impacto 2, que acerca al rival)
            case PICK_IMPALE -> {
                key(main.pitch, 4, -165, Ease.INCUBIC);
                key(main.pitch, 7, -38, Ease.OUTQUAD);
                key(main.pitch, 10, -34, Ease.INOUTSINE);
                key(main.pitch, 13, -20, Ease.INQUAD);
                key(main.pitch, 15, -105, Ease.OUTCUBIC);
                key(main.pitch, 18, -100, Ease.LINEAR);
                key(main.yaw, 4, -4 * m, Ease.INCUBIC);
                key(main.yaw, 7, -8 * m, Ease.LINEAR);
                key(main.yaw, 15, 6 * m, Ease.LINEAR);
                key(other.pitch, 4, -158, Ease.INCUBIC);
                key(other.pitch, 7, -42, Ease.OUTQUAD);
                key(other.pitch, 10, -38, Ease.INOUTSINE);
                key(other.pitch, 13, -22, Ease.INQUAD);
                key(other.pitch, 15, -100, Ease.OUTCUBIC);
                key(other.pitch, 18, -96, Ease.LINEAR);
                key(other.yaw, 4, 12 * m, Ease.INCUBIC);
                key(other.yaw, 15, 14 * m, Ease.LINEAR);
                key(a.body.pitch, 4, 14, Ease.INCUBIC);
                key(a.body.pitch, 7, -34, Ease.OUTQUAD);
                key(a.body.pitch, 10, -30, Ease.INOUTSINE);
                key(a.body.pitch, 13, 6, Ease.INQUAD);
                key(a.body.pitch, 15, 14, Ease.OUTCUBIC);
                key(a.body.pitch, 18, 8, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 4, 0.03, Ease.INCUBIC);
                key(a.body.y, 7, -0.2, Ease.OUTQUAD);
                key(a.body.y, 10, -0.2, Ease.INOUTSINE);
                key(a.body.y, 13, -0.1, Ease.INQUAD);
                key(a.body.y, 15, 0.02, Ease.OUTCUBIC);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(a.body.z, 0, 0, Ease.LINEAR);
                key(a.body.z, 7, -0.12, Ease.OUTQUAD);
                key(a.body.z, 10, -0.1, Ease.INOUTSINE);
                key(a.body.z, 13, 0.2, Ease.INQUAD);
                key(a.body.z, 15, 0.16, Ease.OUTCUBIC);
                key(a.body.z, end, 0, Ease.INOUTSINE);
            }
            // ==== PALA
            // Paletazo: la pala se abre atrás por el lado de la mano con el plano por delante y barre de lado como una raqueta
            case SHOVEL_SLAP -> {
                key(main.pitch, 3, -78, Ease.INQUAD);
                key(main.pitch, 5, -92, Ease.OUTQUAD);
                key(main.pitch, 8, -84, Ease.OUTBACK);
                key(main.yaw, 3, 105 * m, Ease.INQUAD);
                key(main.yaw, 5, -5 * m, Ease.OUTQUAD);
                key(main.yaw, 8, -95 * m, Ease.OUTBACK);
                key(main.roll, 0, 0, Ease.LINEAR);
                key(main.roll, 3, 25 * m, Ease.INQUAD);
                key(main.roll, 8, -10 * m, Ease.OUTBACK);
                key(main.roll, end, 0, Ease.INOUTSINE);
                key(other.pitch, 3, -66, Ease.INQUAD);
                key(other.pitch, 5, -86, Ease.OUTQUAD);
                key(other.pitch, 8, -80, Ease.OUTBACK);
                key(other.yaw, 3, 75 * m, Ease.INQUAD);
                key(other.yaw, 5, 12 * m, Ease.OUTQUAD);
                key(other.yaw, 8, -60 * m, Ease.OUTBACK);
                key(a.body.yaw, 3, -50 * m, Ease.INQUAD);
                key(a.body.yaw, 5, 8 * m, Ease.OUTQUAD);
                key(a.body.yaw, 8, 52 * m, Ease.OUTBACK);
                key(a.body.pitch, 3, 4, Ease.INQUAD);
                key(a.body.pitch, 6, -12, Ease.OUTQUAD);
            }
            // Barrido bajo: se agacha mucho (rodilla de delante doblada, la de atrás casi en el suelo) y la pala barre a ras de suelo de
            // fuera a dentro
            case SHOVEL_SWEEP -> {
                // (la pala, tendida hacia delante a ras de suelo, no clavada hacia abajo)
                key(main.pitch, 3, -74, Ease.INQUAD);
                key(main.pitch, 5, -78, Ease.OUTQUAD);
                key(main.pitch, 8, -74, Ease.OUTBACK);
                key(main.yaw, 3, 66 * m, Ease.INQUAD);
                key(main.yaw, 5, 0, Ease.OUTQUAD);
                key(main.yaw, 8, -62 * m, Ease.OUTBACK);
                key(other.pitch, 3, -26, Ease.INQUAD);
                key(other.pitch, 5, -40, Ease.OUTQUAD);
                key(other.pitch, 8, -36, Ease.OUTBACK);
                key(other.yaw, 3, 70 * m, Ease.INQUAD);
                key(other.yaw, 5, 12 * m, Ease.OUTQUAD);
                key(other.yaw, 8, -55 * m, Ease.OUTBACK);
                key(a.body.yaw, 3, -45 * m, Ease.INQUAD);
                key(a.body.yaw, 5, 5 * m, Ease.OUTQUAD);
                key(a.body.yaw, 8, 45 * m, Ease.OUTBACK);
                key(a.body.pitch, 0, 0, Ease.LINEAR);
                key(a.body.pitch, 3, -26, Ease.INQUAD);
                key(a.body.pitch, 8, -30, Ease.OUTBACK);
                key(a.body.pitch, end, 0, Ease.INOUTSINE);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 3, -0.34, Ease.INQUAD);
                key(a.body.y, 8, -0.36, Ease.OUTBACK);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                crouch(mainLeg, otherLeg, 3, 8, end);
            }
            // Empujón con la punta: recoge la pala con las dos manos al costado y la empuja recta al frente con el cuerpo detrás
            case SHOVEL_THRUST -> {
                key(main.pitch, 2, -62, Ease.OUTCUBIC);
                key(main.pitch, 4, -90, Ease.OUTQUAD);
                key(main.pitch, 6, -88, Ease.OUTBACK);
                key(main.yaw, 2, 18 * m, Ease.OUTCUBIC);
                key(main.yaw, 4, -4 * m, Ease.OUTQUAD);
                key(other.pitch, 2, -58, Ease.OUTCUBIC);
                key(other.pitch, 4, -86, Ease.OUTQUAD);
                key(other.pitch, 6, -84, Ease.OUTBACK);
                key(other.yaw, 2, 30 * m, Ease.OUTCUBIC);
                key(other.yaw, 4, 14 * m, Ease.OUTQUAD);
                key(a.body.yaw, 2, -22 * m, Ease.OUTCUBIC);
                key(a.body.yaw, 4, 10 * m, Ease.OUTQUAD);
                key(a.body.pitch, 2, 6, Ease.OUTCUBIC);
                key(a.body.pitch, 4, -14, Ease.OUTQUAD);
                key(a.body.z, 0, 0, Ease.LINEAR);
                key(a.body.z, 2, 0.16, Ease.OUTCUBIC);
                key(a.body.z, 4, -0.24, Ease.OUTQUAD);
                key(a.body.z, end, 0, Ease.INOUTSINE);
            }
            // Palada: la clava en el suelo delante (agachado, el cuerpo encima), hace palanca un instante y la levanta de golpe hasta por
            // encima de la cabeza, lanzando la tierra; se queda arriba con el cuerpo arqueado
            case SHOVEL_SCOOP -> {
                key(main.pitch, 3, -55, Ease.INQUAD);
                key(main.pitch, 5, -18, Ease.OUTQUAD);
                key(main.pitch, 7, -14, Ease.INCUBIC);
                key(main.pitch, 9, -150, Ease.OUTCUBIC);
                key(main.pitch, 12, -158, Ease.LINEAR);
                key(main.yaw, 3, 20 * m, Ease.INQUAD);
                key(main.yaw, 5, 6 * m, Ease.LINEAR);
                key(main.yaw, 12, -6 * m, Ease.LINEAR);
                key(other.pitch, 3, -50, Ease.INQUAD);
                key(other.pitch, 5, -16, Ease.OUTQUAD);
                key(other.pitch, 7, -12, Ease.INCUBIC);
                key(other.pitch, 9, -142, Ease.OUTCUBIC);
                key(other.pitch, 12, -150, Ease.LINEAR);
                key(other.yaw, 3, 26 * m, Ease.INQUAD);
                key(other.yaw, 12, 14 * m, Ease.LINEAR);
                key(a.body.pitch, 3, -14, Ease.INQUAD);
                key(a.body.pitch, 5, -34, Ease.OUTQUAD);
                key(a.body.pitch, 7, -36, Ease.INCUBIC);
                key(a.body.pitch, 9, 14, Ease.OUTCUBIC);
                key(a.body.pitch, 12, 10, Ease.LINEAR);
                key(a.body.yaw, 3, -20 * m, Ease.INQUAD);
                key(a.body.yaw, 9, 6 * m, Ease.OUTCUBIC);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 5, -0.26, Ease.OUTQUAD);
                key(a.body.y, 7, -0.28, Ease.INCUBIC);
                key(a.body.y, 9, 0.06, Ease.OUTCUBIC);
                key(a.body.y, 12, 0.03, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                crouch(mainLeg, otherLeg, 5, 7, 10);
            }
            // ==== AZADA
            // Siega: la hoja de la azada por delante, abierta atrás y alta por el lado de la mano, y barre en una curva amplia de guadaña
            // hasta el otro lado, bajando; la siega de vuelta, al revés
            case HOE_REAP, HOE_REAP_BACK -> {
                double s = strike == Strike.HOE_REAP ? 1.0 : -1.0;
                // (sin pasarse: el torso y Expressive lo agrandan, y con más giro la azada daba la vuelta por detrás y caía en vez de segar)
                key(main.pitch, 3, -96, Ease.INQUAD);
                key(main.pitch, 5, -90, Ease.OUTQUAD);
                key(main.pitch, 8, -80, Ease.OUTBACK);
                key(main.yaw, 3, 66 * s * m, Ease.INQUAD);
                key(main.yaw, 5, 0, Ease.OUTQUAD);
                key(main.yaw, 8, -62 * s * m, Ease.OUTBACK);
                key(main.roll, 0, 0, Ease.LINEAR);
                key(main.roll, 3, 32 * s * m, Ease.INQUAD);
                key(main.roll, 8, -12 * s * m, Ease.OUTBACK);
                key(main.roll, end, 0, Ease.INOUTSINE);
                key(other.pitch, 3, -104, Ease.INQUAD);
                key(other.pitch, 5, -82, Ease.OUTQUAD);
                key(other.pitch, 8, -58, Ease.OUTBACK);
                key(other.yaw, 3, 54 * s * m, Ease.INQUAD);
                key(other.yaw, 5, 12 * m, Ease.OUTQUAD);
                key(other.yaw, 8, -48 * s * m, Ease.OUTBACK);
                key(a.body.yaw, 3, -40 * s * m, Ease.INQUAD);
                key(a.body.yaw, 5, 6 * s * m, Ease.OUTQUAD);
                key(a.body.yaw, 8, 42 * s * m, Ease.OUTBACK);
                key(a.body.pitch, 3, 6, Ease.INQUAD);
                key(a.body.pitch, 6, -14, Ease.OUTQUAD);
            }
            // Gancho: estira la azada lejos por delante (el cuerpo echado hacia el rival) y tira hacia sí y hacia abajo de golpe, con la
            // hoja enganchando, echándose atrás
            case HOE_HOOK -> {
                key(main.pitch, 4, -118, Ease.OUTQUAD);
                key(main.pitch, 5, -112, Ease.INCUBIC);
                key(main.pitch, 7, -38, Ease.OUTQUAD);
                key(main.pitch, 10, -30, Ease.LINEAR);
                key(main.yaw, 4, 12 * m, Ease.OUTQUAD);
                key(main.yaw, 7, 32 * m, Ease.OUTQUAD);
                key(other.pitch, 4, -105, Ease.OUTQUAD);
                key(other.pitch, 5, -100, Ease.INCUBIC);
                key(other.pitch, 7, -30, Ease.OUTQUAD);
                key(other.pitch, 10, -24, Ease.LINEAR);
                key(other.yaw, 4, 14 * m, Ease.OUTQUAD);
                key(other.yaw, 7, 30 * m, Ease.OUTQUAD);
                key(a.body.pitch, 4, -22, Ease.OUTQUAD);
                key(a.body.pitch, 5, -24, Ease.INCUBIC);
                key(a.body.pitch, 7, 12, Ease.OUTQUAD);
                key(a.body.pitch, 10, 8, Ease.LINEAR);
                key(a.body.yaw, 4, 10 * m, Ease.OUTQUAD);
                key(a.body.yaw, 7, -24 * m, Ease.OUTQUAD);
                key(a.body.z, 0, 0, Ease.LINEAR);
                key(a.body.z, 4, -0.26, Ease.OUTQUAD);
                key(a.body.z, 5, -0.28, Ease.INCUBIC);
                key(a.body.z, 7, 0.18, Ease.OUTQUAD);
                key(a.body.z, end, 0, Ease.INOUTSINE);
            }
            // Vuelta entera: se retuerce hacia la mano con la azada estirada al lado (una mano) y da una vuelta completa barriendo todo
            // alrededor; el otro brazo pegado al pecho. Acaba de frente sin "desgirar"
            case HOE_SPIN -> {
                key(main.pitch, 0, -60, Ease.LINEAR);
                key(main.pitch, 3, -92, Ease.OUTQUAD);
                key(main.pitch, 11, -95, Ease.LINEAR);
                key(main.pitch, 14, -75, Ease.OUTCUBIC);
                key(main.yaw, 3, 88 * m, Ease.OUTQUAD);
                key(main.yaw, 11, 84 * m, Ease.LINEAR);
                key(main.yaw, 14, 20 * m, Ease.OUTCUBIC);
                key(main.roll, 0, 0, Ease.LINEAR);
                key(main.roll, 3, 22 * m, Ease.OUTQUAD);
                key(main.roll, 11, 22 * m, Ease.LINEAR);
                key(main.roll, end, 0, Ease.INOUTSINE);
                key(other.pitch, 3, -55, Ease.OUTQUAD);
                key(other.pitch, 11, -55, Ease.LINEAR);
                key(other.yaw, 3, -35 * m, Ease.OUTQUAD);
                key(other.yaw, 11, -35 * m, Ease.LINEAR);
                key(a.body.yaw, 0, 0, Ease.LINEAR);
                key(a.body.yaw, 3, -55 * m, Ease.INQUAD);
                key(a.body.yaw, 11, 360 * m, Ease.LINEAR);
                key(a.body.yaw, 11, 0, Ease.OUTQUAD);
                key(a.body.yaw, end, 0, Ease.INOUTSINE);
                key(a.body.pitch, 3, -8, Ease.OUTQUAD);
                key(a.body.pitch, 11, -10, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 3, -0.16, Ease.OUTQUAD);
                key(a.body.y, 11, -0.12, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
            }
            // ==== ESCUDO EN LA MANO PRINCIPAL
            // Empujón de canto: el escudo sale de frente con el hombro y todo el cuerpo detrás
            case SHIELD_EDGE -> {
                key(main.pitch, 1, -48, Ease.OUTQUAD);
                key(main.pitch, 2, -52, Ease.OUTCUBIC);
                key(main.pitch, 4, -96, Ease.OUTQUAD);
                key(main.pitch, 6, -94, Ease.LINEAR);
                key(main.yaw, 1, -28 * m, Ease.OUTQUAD);
                key(main.yaw, 4, -6 * m, Ease.OUTQUAD);
                key(main.yaw, 6, -6 * m, Ease.LINEAR);
                key(a.body.yaw, 1, -28 * m, Ease.OUTQUAD);
                key(a.body.yaw, 2, -30 * m, Ease.OUTCUBIC);
                key(a.body.yaw, 4, 30 * m, Ease.OUTQUAD);
                key(a.body.yaw, 6, 28 * m, Ease.LINEAR);
                key(a.body.pitch, 1, 6, Ease.OUTQUAD);
                key(a.body.pitch, 4, -16, Ease.OUTQUAD);
                key(a.body.pitch, 6, -14, Ease.LINEAR);
            }
            // Revés con el canto: el escudo cruza delante del pecho hasta el otro lado (el torso enroscado) y barre de vuelta hacia fuera
            // con el canto por delante
            case SHIELD_BACKHAND -> {
                key(main.pitch, 3, -82, Ease.INQUAD);
                key(main.pitch, 5, -94, Ease.OUTQUAD);
                key(main.pitch, 8, -86, Ease.OUTBACK);
                key(main.yaw, 3, -95 * m, Ease.INQUAD);
                key(main.yaw, 5, 10 * m, Ease.OUTQUAD);
                key(main.yaw, 8, 70 * m, Ease.OUTBACK);
                key(main.roll, 0, 0, Ease.LINEAR);
                key(main.roll, 3, -20 * m, Ease.INQUAD);
                key(main.roll, 8, 15 * m, Ease.OUTBACK);
                key(main.roll, end, 0, Ease.INOUTSINE);
                key(a.body.yaw, 3, 45 * m, Ease.INQUAD);
                key(a.body.yaw, 5, -10 * m, Ease.OUTQUAD);
                key(a.body.yaw, 8, -40 * m, Ease.OUTBACK);
                key(a.body.pitch, 3, 4, Ease.INQUAD);
                key(a.body.pitch, 6, -12, Ease.OUTQUAD);
            }
            // LA PUERTA: agarra el escudo con LAS DOS MANOS y lo sube despacio por encima de la cabeza (de puntillas, el cuerpo arqueado
            // atrás: la anticipación larga, que se vea venir), se queda arriba un instante y lo estampa de golpe sobre la cabeza del rival,
            // doblándose y bajando la cadera; rebota un poco al astillarse y vuelve
            case SHIELD_DOOR -> {
                int up = 8;
                int top = 10;
                int hit = strike.impact;
                double[] mainUp = { -172, -12 * m, 0 };
                key(main.pitch, 3, -110, Ease.INOUTSINE);
                key(main.pitch, up, mainUp[0], Ease.OUTQUAD);
                key(main.pitch, top, -178, Ease.INCUBIC);
                key(main.pitch, hit, -62, Ease.OUTQUAD);
                key(main.pitch, hit + 2, -72, Ease.OUTBACK);
                key(main.pitch, hit + 6, -60, Ease.LINEAR);
                key(main.yaw, 3, -20 * m, Ease.INOUTSINE);
                key(main.yaw, up, mainUp[1], Ease.OUTQUAD);
                key(main.yaw, hit, -18 * m, Ease.OUTQUAD);
                key(main.yaw, hit + 6, -18 * m, Ease.LINEAR);
                key(other.pitch, 3, -108, Ease.INOUTSINE);
                key(other.pitch, up, -172, Ease.OUTQUAD);
                key(other.pitch, top, -178, Ease.INCUBIC);
                key(other.pitch, hit, -62, Ease.OUTQUAD);
                key(other.pitch, hit + 2, -72, Ease.OUTBACK);
                key(other.pitch, hit + 6, -60, Ease.LINEAR);
                key(other.yaw, 3, 20 * m, Ease.INOUTSINE);
                key(other.yaw, up, 12 * m, Ease.OUTQUAD);
                key(other.yaw, hit, 18 * m, Ease.OUTQUAD);
                key(other.yaw, hit + 6, 18 * m, Ease.LINEAR);
                // (los brazos algo abiertos: las manos en los dos lados del escudo)
                key(main.roll, 0, 0, Ease.LINEAR);
                key(main.roll, up, 14 * m, Ease.OUTQUAD);
                key(main.roll, hit, 10 * m, Ease.OUTQUAD);
                key(main.roll, end, 0, Ease.INOUTSINE);
                key(other.roll, 0, 0, Ease.LINEAR);
                key(other.roll, up, -14 * m, Ease.OUTQUAD);
                key(other.roll, hit, -10 * m, Ease.OUTQUAD);
                key(other.roll, end, 0, Ease.INOUTSINE);
                key(a.body.pitch, 3, 6, Ease.INOUTSINE);
                key(a.body.pitch, up, 16, Ease.OUTQUAD);
                key(a.body.pitch, top, 19, Ease.INCUBIC);
                key(a.body.pitch, hit, -34, Ease.OUTQUAD);
                key(a.body.pitch, hit + 2, -28, Ease.OUTBACK);
                key(a.body.pitch, hit + 6, -30, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, up, 0.06, Ease.OUTQUAD);
                key(a.body.y, top, 0.08, Ease.INCUBIC);
                key(a.body.y, hit, -0.24, Ease.OUTQUAD);
                key(a.body.y, hit + 2, -0.2, Ease.OUTBACK);
                key(a.body.y, hit + 6, -0.22, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                // Las piernas: de puntillas arriba (estiradas, la de delante adelantada) y, al estampar, una rodilla adelante muy doblada
                // y la otra atrás
                key(otherLeg.pitch, 0, Taijutsu.FRONT_LEG, Ease.LINEAR);
                key(otherLeg.pitch, top, -14, Ease.INCUBIC);
                key(otherLeg.pitch, hit, -42, Ease.OUTQUAD);
                key(otherLeg.pitch, hit + 6, -40, Ease.LINEAR);
                key(otherLeg.pitch, end, Taijutsu.FRONT_LEG, Ease.INOUTSINE);
                key(otherLeg.bend, 0, Taijutsu.KNEE, Ease.LINEAR);
                key(otherLeg.bend, top, 8, Ease.INCUBIC);
                key(otherLeg.bend, hit, 70, Ease.OUTQUAD);
                key(otherLeg.bend, hit + 6, 66, Ease.LINEAR);
                key(otherLeg.bend, end, Taijutsu.KNEE, Ease.INOUTSINE);
                key(mainLeg.pitch, 0, Taijutsu.BACK_LEG, Ease.LINEAR);
                key(mainLeg.pitch, top, 10, Ease.INCUBIC);
                key(mainLeg.pitch, hit, 34, Ease.OUTQUAD);
                key(mainLeg.pitch, hit + 6, 32, Ease.LINEAR);
                key(mainLeg.pitch, end, Taijutsu.BACK_LEG, Ease.INOUTSINE);
                key(mainLeg.bend, 0, Taijutsu.BACK_KNEE, Ease.LINEAR);
                key(mainLeg.bend, top, 4, Ease.INCUBIC);
                key(mainLeg.bend, hit, 28, Ease.OUTQUAD);
                key(mainLeg.bend, hit + 6, 26, Ease.LINEAR);
                key(mainLeg.bend, end, Taijutsu.BACK_KNEE, Ease.INOUTSINE);
            }
            default -> {
            }
        }
    }

    // Agachado: la pierna de delante (la del otro lado) muy adelantada y con la rodilla doblada, la de atrás estirada atrás y algo
    // doblada; se mantiene de "from" a "to" y vuelve a la postura al final
    private static void crouch(StateCollection mainLeg, StateCollection otherLeg, int from, int to, int end) {
        key(otherLeg.pitch, 0, Taijutsu.FRONT_LEG, Ease.LINEAR);
        key(otherLeg.pitch, from, -58, Ease.INQUAD);
        key(otherLeg.pitch, to, -60, Ease.OUTBACK);
        key(otherLeg.pitch, end, Taijutsu.FRONT_LEG, Ease.INOUTSINE);
        key(otherLeg.bend, 0, Taijutsu.KNEE, Ease.LINEAR);
        key(otherLeg.bend, from, 88, Ease.INQUAD);
        key(otherLeg.bend, to, 90, Ease.OUTBACK);
        key(otherLeg.bend, end, Taijutsu.KNEE, Ease.INOUTSINE);
        key(mainLeg.pitch, 0, Taijutsu.BACK_LEG, Ease.LINEAR);
        key(mainLeg.pitch, from, 40, Ease.INQUAD);
        key(mainLeg.pitch, to, 42, Ease.OUTBACK);
        key(mainLeg.pitch, end, Taijutsu.BACK_LEG, Ease.INOUTSINE);
        key(mainLeg.bend, 0, Taijutsu.BACK_KNEE, Ease.LINEAR);
        key(mainLeg.bend, from, 48, Ease.INQUAD);
        key(mainLeg.bend, to, 50, Ease.OUTBACK);
        key(mainLeg.bend, end, Taijutsu.BACK_KNEE, Ease.INOUTSINE);
    }

    // Cómo gira la herramienta (o el escudo) en la mano durante el golpe. true si lo ha puesto
    static boolean blade(Strike strike, StateCollection item, double m) {
        int end = strike.length;
        switch (strike) {
            // El pico cae de punta (la cabeza se echa atrás al subir y cae por delante en el impacto)
            case PICK_PECK, PICK_PECK_BACK, PICK_OVERHEAD, PICK_IMPALE -> {
                int hit = strike.impact;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, Math.max(1, hit - 2), -35, Ease.INQUAD);
                key(item.pitch, hit, 100, Ease.OUTQUAD);
                key(item.pitch, hit + 2, 96, Ease.LINEAR);
                if (strike == Strike.PICK_IMPALE) {
                    // (clavado hasta que tira; al arrancarlo, la punta sale hacia arriba)
                    key(item.pitch, 12, 100, Ease.INQUAD);
                    key(item.pitch, 15, -25, Ease.OUTCUBIC);
                    key(item.pitch, 18, -15, Ease.LINEAR);
                }
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // La pala: de plano en el paletazo y el barrido (girada sobre el mango), de punta en el empujón; en la palada, la hoja baja
            // a clavarse y sube cargada
            case SHOVEL_SLAP, SHOVEL_SWEEP -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 3, 30, Ease.INQUAD);
                key(item.pitch, 5, 85, Ease.OUTQUAD);
                key(item.pitch, 8, 88, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 3, -70 * m, Ease.INQUAD);
                key(item.roll, 5, -90 * m, Ease.OUTQUAD);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case SHOVEL_THRUST -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, 80, Ease.OUTCUBIC);
                key(item.pitch, 4, 92, Ease.OUTQUAD);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case SHOVEL_SCOOP -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 5, 115, Ease.OUTQUAD);
                key(item.pitch, 7, 110, Ease.INCUBIC);
                key(item.pitch, 9, -10, Ease.OUTCUBIC);
                key(item.pitch, 12, -5, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // La azada: la hoja por delante en las siegas (como la cabeza del hacha en sus barridos), enganchando hacia abajo en el gancho
            case HOE_REAP, HOE_REAP_BACK -> {
                double side = strike == Strike.HOE_REAP ? 1.0 : -1.0;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 3, 40, Ease.INQUAD);
                key(item.pitch, 5, 92, Ease.OUTQUAD);
                key(item.pitch, 8, 95, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 3, -45 * side * m, Ease.INQUAD);
                key(item.roll, 5, 0, Ease.OUTQUAD);
                key(item.roll, 8, 30 * side * m, Ease.OUTBACK);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case HOE_HOOK -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 4, 70, Ease.OUTQUAD);
                key(item.pitch, 7, 125, Ease.OUTQUAD);
                key(item.pitch, 10, 120, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case HOE_SPIN -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 3, 85, Ease.OUTQUAD);
                key(item.pitch, 11, 88, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // El escudo: de canto por delante en el revés; en la puerta, tumbado (plano) sobre la cabeza y cae de plano
            case SHIELD_BACKHAND -> {
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 3, 60 * m, Ease.INQUAD);
                key(item.roll, 8, 30 * m, Ease.OUTBACK);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case SHIELD_DOOR -> {
                int hit = strike.impact;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 8, -30, Ease.OUTQUAD);
                key(item.pitch, 10, -35, Ease.INCUBIC);
                key(item.pitch, hit, 40, Ease.OUTQUAD);
                key(item.pitch, hit + 6, 35, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
