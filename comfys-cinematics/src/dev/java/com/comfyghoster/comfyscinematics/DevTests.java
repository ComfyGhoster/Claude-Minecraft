package com.comfyghoster.comfyscinematics;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ClientInit llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo en run/ (cada clase dice el suyo al principio)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        DevCinematicTest.init();
        DevTeleportTest.init();
        DevHordeTest.init();
        DevServerTest.init();
        DevTalesTest.init();
        DevSleepTest.init();
        DevScenesTest.init();
    }
}
