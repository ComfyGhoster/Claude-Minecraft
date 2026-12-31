package com.comfyghoster.comfysanimations.client;

// LAS PRUEBAS AUTOMÁTICAS de Animations (solo con runClient: esta carpeta, src/dev/java, no va en el jar publicado).
// ComfysAnimations llama a init() por su nombre si la clase existe. Cada prueba se activa con su archivo en run/ (ver cada una)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        // La postura de jinete
        DevRideTest.init();
        // Apartar la vegetación (run/comfysanimations-hierba.txt)
        DevFoliageTest.init();
        // Los pasos procedurales y las acciones (run/comfysanimations-pasos.txt; antes era una prueba de Movements)
        DevStepTest.init();
        // Alumbrar con la antorcha de la segunda mano (run/comfysanimations-antorcha.txt)
        DevTorchTest.init();
        // Sacar del bolsillo y la antorcha en primera persona (run/comfysanimations-bolsillo.txt)
        DevEquipTest.init();
        // La mano que se queda apartando la hierba, el balanceo al andar y correr, y la antorcha en el retrato (run/comfysanimations-sostener.txt)
        DevHoldTest.init();
        // La cojera por hambre, de lado, de frente y en primera persona (run/comfysanimations-cojera.txt)
        DevLimpTest.init();
        // Volar como Superman, flotar, vadear un charco y nadar como una tortuga (run/comfysanimations-aire.txt)
        DevAirSwimTest.init();
        // La respiración en calma, tras correr y herido (run/comfysanimations-respira.txt)
        DevBreathTest.init();
        DevWaistTest.init();
        DevRunTest.init();
        // Los gestos de espera, medidos fotograma a fotograma (run/comfysanimations-reposo.txt)
        DevIdleTest.init();
        // Tensar el arco (run/comfysanimations-arco.txt)
        DevBowTest.init();
        // Las reacciones a explosiones, truenos, caídas y monstruos (run/comfysanimations-reacciones.txt)
        DevReactTest.init();
        // Las manos que agarran palancas, puertas, cofres y botones (run/comfysanimations-manos.txt)
        DevHandTest.init();
        // Las manos y los antebrazos contra paredes y otros bloques, medido por fotograma (run/comfysanimations-paredes.txt)
        DevWallTest.init();
    }
}
