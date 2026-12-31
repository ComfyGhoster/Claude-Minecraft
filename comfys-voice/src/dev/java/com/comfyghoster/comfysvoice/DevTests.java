package com.comfyghoster.comfysvoice;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ComfysVoiceClient llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo marcador en run/
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        // comfysvoice-pausa: el clic en "Volver al juego" no cuenta como golpe
        DevVoiceTest.init();
    }
}
