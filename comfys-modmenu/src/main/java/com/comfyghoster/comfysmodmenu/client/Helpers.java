package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;

import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.LoadingModList;

// ABRE LOS PROGRAMITAS DE ESTE MOD (ApplyAfterExit y CrashNotice): clases de este mismo jar, con el mismo Java del juego. Hacen falta aparte
// porque trabajan cuando el juego ya se ha cerrado. (No usa nada de Minecraft: CrashWatch lo llama antes de que cargue)
final class Helpers {
    private Helpers() {
    }

    static void start(Class<?> program, int megabytes, List<String> args) throws IOException {
        Path self = LoadingModList.get().getModFileById(ComfysModMenu.MODID).getFile().getFilePath();
        String java = ProcessHandle.current().info().command().orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        List<String> command = new ArrayList<>(List.of(java, "-Xmx" + megabytes + "m", "-cp", self.toString(), program.getName(),
                Long.toString(ProcessHandle.current().pid())));
        command.addAll(args);
        new ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }

    // La carpeta de este mod dentro de la del juego
    static Path folder() {
        return FMLPaths.GAMEDIR.get().toAbsolutePath().normalize().resolve("comfysmodmenu");
    }
}
