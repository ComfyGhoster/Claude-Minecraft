package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.client.settings.DevArrowsShot;
import com.comfyghoster.comfyshud.client.settings.DevKeyTest;
import com.comfyghoster.comfyshud.client.settings.DevLayoutShot;
import com.comfyghoster.comfyshud.client.settings.DevSettingsShot;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ComfysHudClient llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo marcador en run/ (cada clase dice el suyo al principio)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        // preview: capturas del HUD
        DevHudShot.init();
        DevLayoutShot.init();
        DevSettingsShot.init();
        DevArrowsShot.init();
        // tecla: la tecla de los ajustes
        DevKeyTest.init();
        DevOrbTest.init();
        DevFreeHandTest.init();
        // efectos: el panel de efectos junto al inventario
        DevEffectsShot.init();
        // creativo: el inventario creativo
        DevCreativeShot.init();
        // papelera
        DevTrashTest.init();
        // mochila: guardar, sacar, morir, cambiar de dimensión, creativo...
        DevPouchTest.init();
        // comer: el muslo que flota con lo que ha rellenado la comida
        DevFoodGainTest.init();
        DevDamageTest.init();
        // aire: quedarse sin aire bajo el agua
        DevAirTest.init();
    }
}
