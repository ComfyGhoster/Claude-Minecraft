package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

// UN PROGRAMA APARTE, MUY PEQUEÑO (tiene su propio "main"): lo abre ModToggle al cerrar el juego, solo si se ha desactivado algún mod y su
// archivo sigue en uso. Espera a que el juego termine y añade ".disabled" al nombre de esos .jar. Nada más: no borra, no descarga, no escribe
// otros archivos, y se cierra solo. No puede usar nada de Minecraft ni de NeoForge: aquí solo hay Java
// Uso: DisableAfterExit <número de proceso del juego> <archivo.jar>...
public final class DisableAfterExit {
    private DisableAfterExit() {
    }

    public static void main(String[] args) throws Exception {
        long pid = Long.parseLong(args[0]);
        ProcessHandle game = ProcessHandle.of(pid).orElse(null);
        if (game != null) {
            game.onExit().get(90, TimeUnit.SECONDS);
        }
        for (int i = 1; i < args.length; i++) {
            Path jar = Path.of(args[i]);
            if (jar.getFileName().toString().endsWith(".jar")) {
                disable(jar);
            }
        }
    }

    // Lo intenta durante 20 segundos (un antivirus puede tener el archivo abierto un momento)
    private static void disable(Path jar) throws InterruptedException {
        Path target = jar.resolveSibling(jar.getFileName() + ".disabled");
        for (int attempt = 0; attempt < 40; attempt++) {
            if (!Files.exists(jar) || Files.exists(target)) {
                return;
            }
            try {
                Files.move(jar, target);
                return;
            } catch (IOException e) {
                Thread.sleep(500);
            }
        }
    }
}
