package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

// Guardar un archivo SIN que pueda quedar a medias: se escribe entero en "<nombre>.tmp" y luego se cambia por el de verdad de golpe.
// Si el juego se cierra en mitad de la escritura, el archivo anterior sigue intacto.
// (de uno en uno: el muestreador, el guardado al cerrar y el análisis escriben desde hilos distintos)
final class SafeFiles {
    private SafeFiles() {
    }

    static synchronized void write(File file, String text) throws IOException {
        Path target = file.toPath();
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path tmp = target.resolveSibling(file.getName() + ".tmp");
        try {
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
