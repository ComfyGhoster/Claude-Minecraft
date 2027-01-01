package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.util.Map;
import java.util.HashMap;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;

import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModInfo;

// DESACTIVAR Y ACTIVAR MODS. Un mod de NeoForge no se puede apagar con el juego abierto, así que se hace como los launchers: su archivo pasa a
// llamarse "<mod>.jar.disabled" y el juego ya no lo carga en el siguiente arranque. Siempre hay que REINICIAR:
// - Apagar un mod cargado: Windows no deja renombrar un .jar mientras el juego lo usa, así que se apunta y se renombra AL CERRAR el juego.
//   Si aún está en uso, lo termina ApplyAfterExit: una clase Java de este mismo mod, abierta con el Java del juego, que espera a que se cierre
// - Encender uno desactivado: su archivo no está en uso, así que se renombra al momento
// - Las actualizaciones descargadas (Installer) también se ponen al cerrar, por lo mismo
// - Un mod que otro encendido NECESITA no se puede apagar (NeoForge no arrancaría); al encender uno se encienden los que necesita
// Ojo: un .jar puede llevar varios mods dentro; se apagan todos los de ese archivo. Minecraft, NeoForge y esta lista no se pueden apagar
public final class ModToggle {
    // Archivos .jar de mods cargados que se apagarán al cerrar
    private static final Set<Path> PENDING_OFF = new LinkedHashSet<>();
    private static boolean hookAdded;

    private ModToggle() {
    }

    // El .jar de un mod cargado, o null (las librerías de dentro de otro jar y los de las pruebas, que son carpetas, no se pueden apagar)
    public static Path jarOf(IModInfo mod) {
        if (mod.getOwningFile() == null || mod.getOwningFile().getFile() == null) {
            return null;
        }
        Path path = mod.getOwningFile().getFile().getFilePath();
        return path != null && Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")
                && path.getParent() != null && path.getParent().equals(modsDir()) ? path : Wrapped.JARS.get(mod.getModId());
    }

    // LOS MODS ENVUELTOS: el .jar de algunos (Sodium 0.8) es solo un arranque que carga el mod de verdad desde dentro, y NeoForge no dice de qué
    // archivo salió. Se sabe porque el de fuera también declara el mod (mismo nombre y versión) pero no está cargado como tal. Se mira una vez
    private static final class Wrapped {
        static final Map<String, Path> JARS = find();

        private static Map<String, Path> find() {
            Map<String, Path> out = new HashMap<>();
            Map<String, String> versions = new HashMap<>();
            Set<Path> loaded = new HashSet<>();
            for (IModInfo mod : ModList.get().getMods()) {
                versions.put(mod.getModId(), mod.getVersion().toString());
                if (mod.getOwningFile() != null && mod.getOwningFile().getFile() != null) {
                    loaded.add(mod.getOwningFile().getFile().getFilePath());
                }
            }
            try (DirectoryStream<Path> files = Files.newDirectoryStream(modsDir(), "*.jar")) {
                for (Path file : files) {
                    if (!loaded.contains(file)) {
                        JarInfo.declared(file).forEach((id, version) -> {
                            if (version.equals(versions.get(id))) {
                                out.put(id, file);
                            }
                        });
                    }
                }
            } catch (IOException | RuntimeException e) {
                ComfysModMenu.LOGGER.debug("Comfy's Mod Menu: could not look inside the mods folder", e);
            }
            return Map.copyOf(out);
        }
    }

    public static Path modsDir() {
        return FMLPaths.MODSDIR.get().toAbsolutePath().normalize();
    }

    // ¿Se puede apagar este mod cargado desde la lista?
    public static boolean canToggle(IModInfo mod) {
        String id = mod.getModId();
        if (id.equals("minecraft") || id.equals("neoforge") || id.equals(ComfysModMenu.MODID)) {
            return false;
        }
        Path jar = jarOf(mod);
        if (jar == null) {
            return false;
        }
        // (si el mismo archivo lleva esta lista, tampoco)
        for (IModInfo other : mod.getOwningFile().getMods()) {
            if (other.getModId().equals(ComfysModMenu.MODID) || other.getModId().equals("neoforge")) {
                return false;
            }
        }
        return true;
    }

    // ¿Seguirá encendido al reiniciar?
    public static boolean isOn(IModInfo mod) {
        Path jar = jarOf(mod);
        return jar == null || !PENDING_OFF.contains(jar);
    }

    public static void set(IModInfo mod, boolean on) {
        if (!canToggle(mod)) {
            return;
        }
        Path jar = jarOf(mod);
        if (on) {
            if (PENDING_OFF.remove(jar)) {
                turnOnNeeds(mod);
            }
        } else if (neededBy(mod).isEmpty()) {
            PENDING_OFF.add(jar);
            addHook();
        }
    }

    // Los mods encendidos que NECESITAN alguno de los de este archivo (sus nombres): mientras haya alguno, no se puede apagar
    public static List<String> neededBy(IModInfo mod) {
        Set<String> ids = new HashSet<>();
        for (IModInfo own : mod.getOwningFile().getMods()) {
            ids.add(own.getModId());
        }
        List<String> names = new ArrayList<>();
        for (IModInfo other : ModList.get().getMods()) {
            if (ids.contains(other.getModId()) || !isOn(other)) {
                continue;
            }
            for (IModInfo.ModVersion need : other.getDependencies()) {
                if (need.getType() == IModInfo.DependencyType.REQUIRED && ids.contains(need.getModId())) {
                    names.add(other.getDisplayName());
                    break;
                }
            }
        }
        return names;
    }

    // Al volver a encender un mod, también los que necesita (si se habían apagado)
    private static void turnOnNeeds(IModInfo mod) {
        for (IModInfo own : mod.getOwningFile().getMods()) {
            for (IModInfo.ModVersion need : own.getDependencies()) {
                if (need.getType() == IModInfo.DependencyType.REQUIRED) {
                    ModList.get().getModContainerById(need.getModId()).ifPresent(c -> set(c.getModInfo(), true));
                }
            }
        }
    }

    // Cuántos cambios hay pendientes de reiniciar (apagados de esta sesión)
    public static int pendingCount() {
        return PENDING_OFF.size();
    }

    // Los otros mods que van en el mismo archivo (se apagan juntos)
    public static List<String> siblings(IModInfo mod) {
        List<String> names = new ArrayList<>();
        for (IModInfo other : mod.getOwningFile().getMods()) {
            if (!other.getModId().equals(mod.getModId())) {
                names.add(other.getDisplayName());
            }
        }
        return names;
    }

    // ---- Mods desactivados (los .jar.disabled de la carpeta): se renombran al momento

    // Cambia un archivo desactivado: on = quitarle el ".disabled"; devuelve su nombre nuevo (o el mismo si no se pudo)
    public static Path setDisabledFile(Path file, boolean on) {
        String name = file.getFileName().toString();
        boolean isDisabled = name.endsWith(".disabled");
        if (on == !isDisabled) {
            return file;
        }
        Path target = on ? file.resolveSibling(name.substring(0, name.length() - ".disabled".length())) : file.resolveSibling(name + ".disabled");
        try {
            // (si ya hay otro archivo con ese nombre, no se pisa: Files.move falla y todo sigue igual)
            Files.move(file, target);
            return target;
        } catch (IOException e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: no se pudo renombrar {}", file, e);
            return file;
        }
    }

    // ---- Al cerrar el juego: se renombran los .jar de los mods apagados y se cambian los que tienen su versión nueva descargada

    static synchronized void addHook() {
        if (hookAdded) {
            return;
        }
        hookAdded = true;
        Runtime.getRuntime().addShutdownHook(new Thread(ModToggle::applyPending, "Comfy's Mod Menu: aplicar cambios"));
    }

    // ---- Cerrar el juego para aplicar los cambios (como el botón "Salir del juego": guarda el mundo). Se vuelve a abrir desde el launcher:
    // reabrirlo desde aquí obligaría a leer y guardar la sesión con la que lo abrió el launcher, y eso no se debe tocar
    public static void closeGame() {
        Minecraft.getInstance().stop();
    }

    private static void applyPending() {
        List<List<String>> tasks = new ArrayList<>(Installer.replacements(PENDING_OFF));
        for (Path jar : PENDING_OFF) {
            // (los que además se actualizan ya entran desactivados)
            if (tasks.stream().noneMatch(t -> t.get(1).equals(jar.toString()))) {
                tasks.add(List.of("disable", jar.toString()));
            }
        }
        Installer.commitNotes();
        // (Windows: los archivos siguen en uso por este mismo Java; lo termina ApplyAfterExit cuando se cierre)
        tasks.removeIf(ApplyAfterExit::done);
        if (!tasks.isEmpty()) {
            try {
                Helpers.start(ApplyAfterExit.class, 32, tasks.stream().flatMap(List::stream).toList());
            } catch (IOException | RuntimeException e) {
                // (el registro del juego ya puede estar cerrado)
                System.err.println("Comfy's Mod Menu: could not apply " + tasks + ": " + e);
            }
        }
    }
}
