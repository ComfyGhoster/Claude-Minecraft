package com.comfyghoster.comfysmonitor.dev;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ComfysMonitor llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo en run/ (cada clase dice el suyo al principio)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        DevLagMaker.init();
        DevMonitorTest.init();
        DevReloadTest.init();
        DevPruneTest.init();
    }
}
