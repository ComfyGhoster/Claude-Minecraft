package com.comfyghoster.comfyscompanions;

import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// Los gestos del personaje. Cada uno es una animación hecha aquí mismo con "fotogramas clave" (keyframes):
// en el tick X el brazo está girado Y grados, y la librería interpola entre ellos.
//
// IMPORTANTE para que el arma o el objeto de la mano SIEMPRE se vea: solo se animan los ángulos del brazo derecho
// (pitch = subir/bajar hacia delante, yaw = barrer hacia dentro/fuera). No se toca nada del objeto de la mano:
// el objeto va "pegado" al brazo y lo acompaña.
//
// Los ángulos están en grados. Si en el juego un gesto sale al revés (el brazo va hacia atrás en vez de hacia delante,
// o barre hacia el lado contrario), basta con cambiar el signo de las constantes de abajo.
public enum Gesture {
    // "Ven": el brazo BAJO, a la altura de la cadera/estómago, delante del cuerpo. El movimiento viene del hombro:
    // la mano se lleva desde fuera hacia el estómago, tres veces, como llamando a alguien con calma.
    // El CODO se dobla con Player Animator (bendy-lib, la misma que usan Movements y Combat): el antebrazo se recoge cuando la mano
    // tira hacia el estómago y se abre cuando va hacia fuera. Los grados de flexión por tick están en las listas de abajo.
    // pitch: negativo = brazo hacia delante. yaw: positivo = hacia fuera, negativo = hacia el estómago
    COME_ON("come_on", build("come_on", 46, new float[] { 0, 8, 14, 20, 26, 32, 38, 46 }, new float[] { 0, 20, 75, 20, 75, 20, 75, 0 }, (arm) -> {
        key(arm.pitch, 0, 0, Ease.LINEAR);
        key(arm.pitch, 8, -40, Ease.OUTCUBIC);      // el brazo sube un poco hacia delante (baja, a la altura de la cadera)
        key(arm.pitch, 14, -48, Ease.INOUTSINE);
        key(arm.pitch, 20, -40, Ease.INOUTSINE);
        key(arm.pitch, 26, -48, Ease.INOUTSINE);
        key(arm.pitch, 32, -40, Ease.INOUTSINE);
        key(arm.pitch, 38, -48, Ease.INOUTSINE);
        key(arm.pitch, 46, 0, Ease.INOUTSINE);

        key(arm.yaw, 0, 0, Ease.LINEAR);
        key(arm.yaw, 8, 30, Ease.OUTCUBIC);         // preparación: mano hacia fuera
        key(arm.yaw, 14, -25, Ease.INOUTSINE);      // tirón hacia el estómago
        key(arm.yaw, 20, 30, Ease.INOUTSINE);
        key(arm.yaw, 26, -25, Ease.INOUTSINE);
        key(arm.yaw, 32, 30, Ease.INOUTSINE);
        key(arm.yaw, 38, -25, Ease.INOUTSINE);
        key(arm.yaw, 46, 0, Ease.INOUTSINE);
    })),

    // "Lárgate": el brazo se levanta cruzado por delante y barre bruscamente hacia fuera, dos veces
    GO_AWAY("go_away", build("go_away", 34, new float[0], new float[0], (arm) -> {
        key(arm.pitch, 0, 0, Ease.LINEAR);
        key(arm.pitch, 5, -80, Ease.OUTCUBIC);
        key(arm.pitch, 9, -75, Ease.OUTEXPO);
        key(arm.pitch, 14, -80, Ease.INOUTSINE);
        key(arm.pitch, 18, -80, Ease.OUTCUBIC);
        key(arm.pitch, 22, -75, Ease.OUTEXPO);
        key(arm.pitch, 34, 0, Ease.INOUTSINE);

        key(arm.yaw, 0, 0, Ease.LINEAR);
        key(arm.yaw, 5, 35, Ease.OUTCUBIC);     // se prepara: brazo cruzado hacia dentro
        key(arm.yaw, 9, -60, Ease.OUTEXPO);     // barrido brusco hacia fuera
        key(arm.yaw, 14, -55, Ease.INOUTSINE);
        key(arm.yaw, 18, 25, Ease.OUTCUBIC);    // segunda preparación
        key(arm.yaw, 22, -65, Ease.OUTEXPO);    // segundo barrido
        key(arm.yaw, 34, 0, Ease.INOUTSINE);
    }));

    private final String id;
    private final KeyframeAnimation animation;

    Gesture(String id, KeyframeAnimation animation) {
        this.id = id;
        this.animation = animation;
    }

    public String id() {
        return id;
    }

    public KeyframeAnimation animation() {
        return animation;
    }

    // Duración total en ticks (20 ticks = 1 segundo)
    public int lengthTicks() {
        return animation.endTick;
    }

    private interface ArmPose {
        void define(KeyframeAnimation.StateCollection rightArm);
    }

    // elbowTicks / elbowDegrees: el codo doblado (grados) en esos ticks; vacío = el gesto no dobla el codo
    private static KeyframeAnimation build(String name, int lengthTicks, float[] elbowTicks, float[] elbowDegrees, ArmPose pose) {
        KeyframeAnimation.AnimationBuilder builder = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        builder.setName(name);
        builder.setAuthor("ComfyGhoster");
        builder.beginTick = 0;
        builder.endTick = lengthTicks;
        builder.stopTick = lengthTicks;
        pose.define(builder.rightArm);
        // En los brazos el doblez natural va con signo negativo (igual que en Movements)
        for (int i = 0; i < elbowTicks.length; i++) {
            key(builder.rightArm.bend, (int) elbowTicks[i], -elbowDegrees[i], Ease.INOUTSINE);
        }
        return builder.build();
    }

    // Añade un fotograma: "en el tick X, el ángulo vale Y grados". Activa el eje la primera vez
    // (los ejes sin fotogramas siguen con la pose normal del juego)
    private static void key(State axis, int tick, double degrees, Ease ease) {
        axis.setEnabled(true);
        axis.addKeyFrame(tick, (float) degrees, ease, 0, true);
    }
}
