package com.comfyghoster.comfysscarymonsters.client;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ComfysScaryMonstersClient llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo marcador en run/:
//   comfysscarymonsters-cojera.txt (DevShambleTest), -reacciones.txt (DevReactionTest), -sigilo.txt (DevStealthTest),
//   -lunazombie.txt (DevZombieMoonTest), -jugador.txt (DevPlayerAnimTest) y -agarre.txt (DevGrabTest)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        DevShambleTest.init();
        DevReactionTest.init();
        DevStealthTest.init();
        DevZombieMoonTest.init();
        DevPlayerAnimTest.init();
        DevGrabTest.init();
    }
}
