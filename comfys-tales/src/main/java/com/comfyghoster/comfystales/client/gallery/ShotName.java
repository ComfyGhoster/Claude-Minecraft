package com.comfyghoster.comfystales.client.gallery;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

// CAMBIAR EL NOMBRE de una captura sin peligro: qué nombres valen y el cambio en el disco.
// Los problemas se devuelven como la clave de su texto (menu.comfystales.gallery_rename_...); null = todo bien
final class ShotName {
    static final int MAX = 100;
    // Lo que Windows no admite en un nombre. (Sin / ni \ tampoco se puede salir de la carpeta)
    private static final String FORBIDDEN = "\\/:*?\"<>|";
    private static final int MAX_PATH = 250;
    // Nombres que Windows se guarda para sus aparatos, también con algo detrás de un punto ("NUL.foto")
    private static final Set<String> RESERVED = Set.of("CON", "PRN", "AUX", "NUL", "CONIN$", "CONOUT$");

    private ShotName() {
    }

    // Sin espacios a los lados, con cada tilde en una sola letra y sin el .png si se ha escrito (se pone solo)
    static String clean(String typed) {
        String name = Normalizer.normalize(typed, Normalizer.Form.NFC).strip();
        if (name.toLowerCase(Locale.ROOT).endsWith(".png")) {
            name = name.substring(0, name.length() - 4).strip();
        }
        return name;
    }

    static String problem(String name) {
        if (name.isEmpty()) {
            return "rename_empty";
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isISOControl(c) || FORBIDDEN.indexOf(c) >= 0) {
                return "rename_chars";
            }
        }
        if (name.endsWith(".")) {
            return "rename_dot";
        }
        int dot = name.indexOf('.');
        String device = (dot < 0 ? name : name.substring(0, dot)).strip().toUpperCase(Locale.ROOT);
        if (RESERVED.contains(device) || device.matches("(COM|LPT)[0-9\u00B9\u00B2\u00B3]")) {
            return "rename_reserved";
        }
        return name.length() > MAX ? "rename_long" : null;
    }

    static Path target(Path file, String name) {
        String old = file.getFileName().toString();
        return file.resolveSibling(name + old.substring(old.length() - 4));
    }

    // Cambia el nombre del archivo (en el hilo de fondo). La fecha no cambia. NUNCA pisa otro archivo
    static String rename(Path file, String name) throws IOException {
        String problem = problem(name);
        if (problem != null) {
            return problem;
        }
        Path target = target(file, name);
        if (!file.getParent().equals(target.normalize().getParent())) {
            return "rename_chars";
        }
        if (target.toString().length() > MAX_PATH) {
            return "rename_long";
        }
        return move(file, target);
    }

    // Mueve un archivo a otro nombre (también a otra carpeta del mismo disco), sin pisar nada
    static String move(Path file, Path target) throws IOException {
        if (!Files.exists(file)) {
            return "rename_gone";
        }
        // (si solo cambian mayúsculas, Windows dice que "ya existe", pero es él mismo)
        boolean taken = Files.exists(target, LinkOption.NOFOLLOW_LINKS);
        if (taken && !Files.isSameFile(file, target)) {
            return "rename_exists";
        }
        // renameTo y no Files.move: en Windows falla si el otro nombre aparece justo ahora, en vez de pisarlo
        if (file.toFile().renameTo(target.toFile())) {
            return null;
        }
        return !Files.exists(file) ? "rename_gone" : !taken && Files.exists(target) ? "rename_exists" : "rename_locked";
    }
}
