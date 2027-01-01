package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

// UN PROGRAMA APARTE, MUY PEQUEÑO (tiene su propio "main"): lo abre ModToggle al cerrar el juego, solo si hay algo pendiente y los archivos
// siguen en uso. Espera a que el juego termine y hace lo que el jugador pidió en la lista de mods:
//  - disable: añade ".disabled" al nombre de un .jar
//  - replace: cambia un .jar por su versión nueva, ya descargada y comprobada. El viejo NO se borra: pasa a la carpeta de versiones viejas
// Nada más: no descarga nada y se cierra solo. No puede usar nada de Minecraft ni de NeoForge: aquí solo hay Java
// Uso: ApplyAfterExit <número de proceso del juego> [disable <jar>]... [replace <jar viejo> <archivo nuevo> <destino> <carpeta de viejos>]...
public final class ApplyAfterExit {
    private ApplyAfterExit() {
    }

    public static void main(String[] args) throws Exception {
        long pid = Long.parseLong(args[0]);
        ProcessHandle game = ProcessHandle.of(pid).orElse(null);
        if (game != null) {
            game.onExit().get(90, TimeUnit.SECONDS);
        }
        List<List<String>> tasks = new ArrayList<>();
        for (int i = 1; i < args.length;) {
            int size = args[i].equals("replace") ? 5 : 2;
            tasks.add(List.of(args).subList(i, i + size));
            i += size;
        }
        // Lo intenta durante 20 segundos (un antivirus puede tener un archivo abierto un momento)
        for (int attempt = 0; attempt < 40 && !tasks.isEmpty(); attempt++) {
            if (attempt > 0) {
                Thread.sleep(500);
            }
            tasks.removeIf(ApplyAfterExit::done);
        }
    }

    // Hace una tarea. false = un archivo sigue en uso y todo está como antes: se puede volver a intentar
    static boolean done(List<String> task) {
        try {
            if (task.get(0).equals("replace")) {
                replace(Path.of(task.get(1)), Path.of(task.get(2)), Path.of(task.get(3)), Path.of(task.get(4)));
            } else {
                disable(Path.of(task.get(1)));
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void disable(Path jar) throws IOException {
        Path target = jar.resolveSibling(jar.getFileName() + ".disabled");
        if (jar.getFileName().toString().endsWith(".jar") && Files.exists(jar) && !Files.exists(target)) {
            Files.move(jar, target);
        }
    }

    // Primero se aparta el viejo y luego entra el nuevo: nunca están los dos a la vez (el juego no arrancaría). Si el nuevo no puede entrar,
    // el viejo vuelve a su sitio
    private static void replace(Path old, Path fresh, Path target, Path oldVersions) throws IOException {
        if (!Files.exists(old) || !Files.exists(fresh) || Files.exists(target) && !Files.isSameFile(old, target)) {
            return;
        }
        Files.createDirectories(oldVersions);
        Path kept = oldVersions.resolve(old.getFileName());
        Files.move(old, kept, StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.move(fresh, target);
        } catch (IOException e) {
            Files.move(kept, old);
            throw e;
        }
    }
}
