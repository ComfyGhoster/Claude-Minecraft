package com.comfyghoster.comfysmovements.client;

import java.io.File;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// LAS PRUEBAS AUTOMÁTICAS de Movements (solo con runClient: esta carpeta, src/dev/java, no va en el jar publicado).
// ComfysMovementsClient llama a init() por su nombre si la clase existe. Cada prueba se activa con su archivo en run/ (ver cada una)
public final class DevTests {
    private DevTests() {
    }

    public static void init() {
        // Gatear (run/comfysmovements-test.txt)
        DevCrawlTest.init();
        DevDodgeTest.init();
        DevSlideTest.init();
        DevSwimTest.init();
        DevJumpTest.init();
        DevDashTest.init();
        // Volar en creativo (run/comfysmovements-vuelo.txt)
        DevFlyTest.init();
        // Flotar en lo alto del salto: alturas, tiempos y distancias con y sin flotar (run/comfysmovements-flotar.txt)
        DevHangTest.init();
        // Cuándo sale el salto de pared (run/comfysmovements-pared.txt)
        DevWallJumpTest.init();
        // Flotar y sumergirse (run/comfysmovements-flotando.txt)
        DevFloatTest.init();
        DevPressureTest.init();
        // Caminar lento y levantarse al correr o saltar (run/comfysmovements-lento.txt)
        DevSlowWalkTest.init();
        // Correr tensando el arco (run/comfysmovements-tensar.txt)
        DevDrawSprintTest.init();
        // El culazo, la bola del esquive y el arco tensado en movimiento (run/comfysmovements-aire.txt)
        DevAirMovesTest.init();
        DevCrawlJumpTest.init();
        // Remo rápido y hambre de correr rápido (run/comfysmovements-remo.txt)
        DevRowTest.init();
        // Con run/primera-persona.txt las pruebas se hacen en primera persona
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && new File(mc.gameDirectory, "primera-persona.txt").exists()) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
        });
    }
}
