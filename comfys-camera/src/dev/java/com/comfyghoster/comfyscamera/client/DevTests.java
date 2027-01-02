package com.comfyghoster.comfyscamera.client;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ComfysCamera llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo en run/ (cada clase dice el suyo al principio)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        DevCameraTest.init();
        DevAimTest.init();
        DevGrassTest.init();
        DevSideFlightTest.init();
        DevViewTest.init();
        DevShootTest.init();
        DevFlightTest.init();
    }
}
