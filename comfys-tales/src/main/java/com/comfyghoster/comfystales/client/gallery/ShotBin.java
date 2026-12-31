package com.comfyghoster.comfystales.client.gallery;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// LA PAPELERA de la galería: la carpeta screenshots/papelera. Eliminar una captura solo la MUEVE aquí, y nada se borra solo.
// Cuándo se eliminó y cómo se llamaba van en el propio nombre del archivo ("1798689636651~Mi casa.png", la fecha en milisegundos):
// así no hay ninguna lista aparte que se pueda perder o estropear, y sigue ahí al volver a abrir el juego.
// Todo esto se hace en el hilo de fondo. Los problemas son la clave de su texto (menu.comfystales.gallery_...), como en ShotName
final class ShotBin {
    static final String FOLDER = "papelera";
    private static final Pattern NAME = Pattern.compile("(\\d{13})~(.+)", Pattern.DOTALL);

    record Moved(String problem, Path file) {
    }

    private ShotBin() {
    }

    static Path of(Path shots) {
        return shots.resolve(FOLDER);
    }

    // El nombre que tenía (o el que tiene, si alguien ha metido el archivo a mano)
    static String originalName(String name) {
        Matcher m = NAME.matcher(name);
        return m.matches() ? m.group(2) : name;
    }

    static long deletedAt(String name, long otherwise) {
        Matcher m = NAME.matcher(name);
        return m.matches() ? Long.parseLong(m.group(1)) : otherwise;
    }

    static boolean isShot(Path file) {
        return file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png") && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS);
    }

    static int count(Path bin) {
        int n = 0;
        if (Files.isDirectory(bin)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(bin)) {
                for (Path file : stream) {
                    n += isShot(file) ? 1 : 0;
                }
            } catch (IOException | java.nio.file.DirectoryIteratorException e) {
                return n;
            }
        }
        return n;
    }

    // La captura de esta carpeta pasa a su papelera
    static Moved dispose(Path file) throws IOException {
        Path bin = of(file.getParent());
        if (!isShot(file)) {
            return new Moved("rename_gone", null);
        }
        Files.createDirectories(bin);
        if (!inside(bin)) {
            return new Moved("failed", null);
        }
        long now = System.currentTimeMillis();
        for (int i = 0; i < 100; i++) {
            Path to = bin.resolve(now + i + "~" + file.getFileName());
            String problem = ShotName.move(file, to);
            if (!"rename_exists".equals(problem)) {
                return new Moved(problem, to);
            }
        }
        return new Moved("rename_exists", null);
    }

    // Vuelve a la carpeta de capturas con su nombre de antes. Si ya hay otra que se llama así: "nombre (2)", "nombre (3)"...
    static Moved restore(Path file) throws IOException {
        if (!isShot(file)) {
            return new Moved("rename_gone", null);
        }
        if (!inside(file.getParent())) {
            return new Moved("failed", null);
        }
        String name = originalName(file.getFileName().toString());
        String stem = name.substring(0, name.length() - 4);
        String extension = name.substring(name.length() - 4);
        Path shots = file.getParent().getParent();
        for (int i = 1; i < 1000; i++) {
            Path to = shots.resolve(i == 1 ? name : stem + " (" + i + ")" + extension);
            String problem = ShotName.move(file, to);
            if (!"rename_exists".equals(problem)) {
                return new Moved(problem, to);
            }
        }
        return new Moved("rename_exists", null);
    }

    // Lo único que borra de verdad, y solo dentro de la papelera
    static String destroy(Path file) {
        try {
            if (!file.getParent().getFileName().toString().equals(FOLDER) || !inside(file.getParent())) {
                return "failed";
            }
            if (!isShot(file)) {
                return "rename_gone";
            }
            Files.delete(file);
            return null;
        } catch (IOException e) {
            return Files.exists(file) ? "rename_locked" : "rename_gone";
        }
    }

    // ¿Es de verdad una carpeta dentro de la de capturas? (y no un enlace a otro sitio del disco)
    private static boolean inside(Path bin) throws IOException {
        Path real = bin.toRealPath();
        return Files.isDirectory(real) && real.equals(bin.getParent().toRealPath().resolve(FOLDER));
    }
}
