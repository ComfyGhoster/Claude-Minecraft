package com.comfyghoster.comfyshud.client.settings;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

import com.comfyghoster.comfyshud.ComfysHud;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;

import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModInfo;

// DESACTIVAR UN MOD COMFY'S ENTERO (el interruptor del principio de cada pestaña de los ajustes). Comfy's HUD NO toca ningún archivo ni lanza
// ningún programa: solo se ofrece si está instalado Comfy's Mod Menu, y es él quien lo hace (se le llama por reflexión). Sin él, no hay
// interruptores ni pestañas de mods desactivados. Siempre requiere reiniciar el juego.
// Un mod que otro encendido necesita no se puede apagar (neededBy), y al encender uno se encienden los que necesita.
// Comfy's HUD no se puede apagar desde aquí (es la propia pantalla). En pruebas (runClient) los mods no son .jar: no se puede.
public final class ModToggle {
    static final String MOD_MENU = "comfysmodmenu";
    // Un mod desactivado: su archivo ahora mismo (.jar.disabled, o ya .jar si lo encendiste) y los ids de los mods que necesita
    private record Disabled(String id, String name, List<String> needs, Path file) {
    }

    // Mods desactivados que se ven en los ajustes, por su id
    private static final Map<String, Disabled> DISABLED = new LinkedHashMap<>();
    // Lo que responde neededBy (se pregunta en cada fotograma): se olvida al encender o apagar algo
    private static final Map<String, List<String>> NEEDED_BY = new HashMap<>();
    // El nombre antiguo de Comfy's HUD: si queda su .jar desactivado no se ofrece encenderlo (serían dos HUD a la vez)
    private static final String OLD_ID = "comfyspack";

    private static boolean resolved;
    private static Method canToggle;
    private static Method isOn;
    private static Method set;
    private static Method setDisabledFile;

    private ModToggle() {
    }

    // ¿Está Comfy's Mod Menu para hacerlo? (se busca una sola vez)
    public static boolean available() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded(MOD_MENU)) {
                try {
                    Class<?> toggle = Class.forName("com.comfyghoster.comfysmodmenu.client.ModToggle");
                    canToggle = toggle.getMethod("canToggle", IModInfo.class);
                    isOn = toggle.getMethod("isOn", IModInfo.class);
                    set = toggle.getMethod("set", IModInfo.class, boolean.class);
                    setDisabledFile = toggle.getMethod("setDisabledFile", Path.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    setDisabledFile = null;
                    ComfysHud.LOGGER.warn("Comfy's Mod Menu is installed but its mod switches were not found (old version?)", e);
                }
            }
        }
        return setDisabledFile != null;
    }

    // Llama a Comfy's Mod Menu; si falla, se deja de ofrecer
    private static Object call(Method method, Object... args) {
        try {
            return method.invoke(null, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            setDisabledFile = null;
            ComfysHud.LOGGER.warn("Calling Comfy's Mod Menu failed; the mod switches are hidden", e);
            return null;
        }
    }

    // Los datos de un mod cargado
    private static IModInfo infoOf(String modId) {
        return ModList.get().getModContainerById(modId).map(mod -> mod.getModInfo()).orElse(null);
    }

    // Solo mods Comfy's: por su id y por su nombre (así nunca se toca el archivo de otro autor)
    private static boolean isComfys(String modId, String name) {
        return modId.startsWith("comfys") && name.startsWith("Comfy's ") && !modId.equals(ComfysHud.MODID) && !modId.equals(OLD_ID);
    }

    // ¿Se puede apagar/encender este mod desde los ajustes? (su .jar tiene que llevar solo ese mod)
    public static boolean canToggle(String modId) {
        if (!available()) {
            return false;
        }
        IModInfo info = infoOf(modId);
        if (info == null) {
            return DISABLED.containsKey(modId);
        }
        return isComfys(modId, info.getDisplayName()) && info.getOwningFile().getMods().size() == 1 && Boolean.TRUE.equals(call(canToggle, info));
    }

    // Los mods encendidos que NECESITAN a este (su nombre): mientras haya alguno no se puede apagar, porque NeoForge no arrancaría el juego
    // (por ejemplo, Comfy's Core con Comfy's Combat encendido)
    public static List<String> neededBy(String modId) {
        return NEEDED_BY.computeIfAbsent(modId, id -> {
            List<String> names = new ArrayList<>();
            for (IModInfo info : ModList.get().getMods()) {
                if (requiredBy(info).contains(id) && isOn(info.getModId())) {
                    names.add(info.getDisplayName());
                }
            }
            for (Disabled mod : DISABLED.values()) {
                if (isOn(mod.id()) && mod.needs().contains(id)) {
                    names.add(mod.name());
                }
            }
            return names;
        });
    }

    // Los ids de los mods obligatorios de un mod cargado
    private static List<String> requiredBy(IModInfo info) {
        List<String> ids = new ArrayList<>();
        for (IModInfo.ModVersion need : info.getDependencies()) {
            if (need.getType() == IModInfo.DependencyType.REQUIRED) {
                ids.add(need.getModId());
            }
        }
        return ids;
    }

    // ¿Está (o estará tras reiniciar) encendido?
    public static boolean isOn(String modId) {
        IModInfo info = infoOf(modId);
        if (info != null) {
            return !available() || !Boolean.FALSE.equals(call(isOn, info));
        }
        Disabled mod = DISABLED.get(modId);
        return mod != null && !mod.file().getFileName().toString().endsWith(".disabled");
    }

    // ¿Cambiará algo al reiniciar? (para el aviso rojo)
    public static boolean changedSinceStart(String modId) {
        return ModList.get().isLoaded(modId) != isOn(modId);
    }

    // Enciende o apaga un mod (al reiniciar). Devuelve si se ha podido
    public static boolean set(String modId, boolean on) {
        if (!canToggle(modId) || isOn(modId) == on || !on && !neededBy(modId).isEmpty()) {
            return false;
        }
        NEEDED_BY.clear();
        IModInfo info = infoOf(modId);
        List<String> needs;
        if (info != null) {
            call(set, info, on);
            needs = requiredBy(info);
        } else {
            Disabled mod = DISABLED.get(modId);
            if (call(setDisabledFile, mod.file(), on) instanceof Path now) {
                DISABLED.put(modId, new Disabled(modId, mod.name(), mod.needs(), now));
            }
            needs = mod.needs();
        }
        // (si no se pudo renombrar el archivo, sigue como estaba)
        if (isOn(modId) != on) {
            return false;
        }
        if (on) {
            turnOnNeeds(needs);
        }
        return true;
    }

    // Al encender un mod, también los Comfy's que necesita (si no, NeoForge no arrancaría)
    private static void turnOnNeeds(List<String> needs) {
        for (String id : needs) {
            if (!isOn(id)) {
                set(id, true);
            }
        }
    }

    // Los mods Comfy's desactivados (archivos "comfys*.jar.disabled" de la carpeta de mods). Su id, nombre y mods obligatorios se leen de dentro
    // del archivo. Se mira cada vez que se abren los ajustes: Comfy's Mod Menu también los puede cambiar por su lado
    public static List<String> disabledMods() {
        NEEDED_BY.clear();
        if (!available()) {
            DISABLED.clear();
            return List.of();
        }
        // Los ya conocidos: puede que ahora se llamen con o sin ".disabled" (o que ya no estén)
        for (Disabled mod : List.copyOf(DISABLED.values())) {
            if (Files.exists(mod.file())) {
                continue;
            }
            String name = mod.file().getFileName().toString();
            Path other = mod.file().resolveSibling(name.endsWith(".disabled") ? name.substring(0, name.length() - ".disabled".length())
                    : name + ".disabled");
            if (Files.exists(other)) {
                DISABLED.put(mod.id(), new Disabled(mod.id(), mod.name(), mod.needs(), other));
            } else {
                DISABLED.remove(mod.id());
            }
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(FMLPaths.MODSDIR.get(), "comfys*.jar.disabled")) {
            for (Path file : files) {
                Disabled mod = read(file);
                if (mod != null && !ModList.get().isLoaded(mod.id())) {
                    DISABLED.putIfAbsent(mod.id(), mod);
                }
            }
        } catch (IOException | RuntimeException e) {
            ComfysHud.LOGGER.warn("Could not look for disabled Comfy's mods in the mods folder", e);
        }
        return new ArrayList<>(DISABLED.keySet());
    }

    // Lee el neoforge.mods.toml de un .jar desactivado; null si no es de un mod Comfy's (o no se puede leer)
    private static Disabled read(Path file) {
        try (JarFile jar = new JarFile(file.toFile())) {
            JarEntry entry = jar.getJarEntry("META-INF/neoforge.mods.toml");
            if (entry == null) {
                return null;
            }
            try (Reader reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                UnmodifiableConfig toml = new TomlParser().parse(reader);
                List<UnmodifiableConfig> mods = toml.get("mods");
                if (mods == null || mods.size() != 1) {
                    return null;
                }
                String id = mods.get(0).get("modId");
                String name = mods.get(0).get("displayName");
                if (id == null || name == null || !isComfys(id, name)) {
                    return null;
                }
                List<String> needs = new ArrayList<>();
                List<UnmodifiableConfig> dependencies = toml.get(List.of("dependencies", id));
                if (dependencies != null) {
                    for (UnmodifiableConfig need : dependencies) {
                        if (need.get("modId") instanceof String needId && "required".equalsIgnoreCase(need.getOrElse("type", "required"))) {
                            needs.add(needId);
                        }
                    }
                }
                return new Disabled(id, name, needs, file);
            }
        } catch (IOException | RuntimeException e) {
            ComfysHud.LOGGER.warn("Could not read the disabled mod {}", file, e);
            return null;
        }
    }
}
