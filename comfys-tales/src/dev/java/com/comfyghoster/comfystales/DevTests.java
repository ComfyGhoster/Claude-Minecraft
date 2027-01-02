package com.comfyghoster.comfystales;

import com.comfyghoster.comfystales.client.DevArrowsTest;
import com.comfyghoster.comfystales.client.DevBendTest;
import com.comfyghoster.comfystales.client.DevCreatorTest;
import com.comfyghoster.comfystales.client.DevEarsTest;
import com.comfyghoster.comfystales.client.DevFaceTest;
import com.comfyghoster.comfystales.client.DevHairTest;
import com.comfyghoster.comfystales.client.DevMenuTest;
import com.comfyghoster.comfystales.client.DevOutfitTest;
import com.comfyghoster.comfystales.client.DevPreview;
import com.comfyghoster.comfystales.client.DevTattooTest;
import com.comfyghoster.comfystales.client.gallery.DevGalleryTest;

// Las pruebas de desarrollo (src/dev/java). Solo existen al probar desde el proyecto (runClient): NO van dentro del jar que genera
// "gradlew build". ComfysTalesClient llama a init() por su nombre (si la clase no está, como en el jar publicado, no pasa nada).
// Cada prueba arranca solo si existe su archivo en run/ (cada clase dice el suyo al principio)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        DevPreview.init();
        DevMenuTest.init();
        com.comfyghoster.comfystales.client.DevLookTest.init();
        DevArrowsTest.init();
        DevCreatorTest.init();
        DevEarsTest.init();
        DevBendTest.init();
        DevFaceTest.init();
        DevTattooTest.init();
        DevOutfitTest.init();
        DevGalleryTest.init();
        DevHairTest.init();
        com.comfyghoster.comfystales.client.DevMinecraftFaceTest.init();
        com.comfyghoster.comfystales.client.DevHairMoveTest.init();
        com.comfyghoster.comfystales.client.DevPauseHairTest.init();
        com.comfyghoster.comfystales.client.DevWindTest.init();
        com.comfyghoster.comfystales.client.DevSwayTest.init();
    }
}
