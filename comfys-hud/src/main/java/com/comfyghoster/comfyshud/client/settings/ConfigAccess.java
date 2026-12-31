package com.comfyghoster.comfyshud.client.settings;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.electronwill.nightconfig.core.UnmodifiableConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.common.ModConfigSpec;

// Lee y cambia la configuración de CUALQUIER mod Comfy's desde fuera, con la API de NeoForge (la misma que usa su pantalla genérica): no
// hace falta que el otro mod sepa nada de esta pantalla. Solo los archivos de "cliente" (tu pantalla) y "común" (las reglas del juego);
// los de "servidor" van con cada mundo y no se tocan aquí
final class ConfigAccess {
    // Una opción: de qué mod y archivo es, su valor y su descripción (rango, comentario, si necesita reiniciar...)
    record Entry(String modId, ModConfig.Type type, ModConfigSpec spec, ModConfigSpec.ConfigValue<?> value, List<String> path) {
        String key() {
            return path.get(path.size() - 1);
        }

        String dotted() {
            return String.join(".", path);
        }

        ModConfigSpec.ValueSpec valueSpec() {
            return value.getSpec();
        }
    }

    // Los archivos cambiados (se guardan al cerrar la pantalla)
    private static final Set<ModConfigSpec> DIRTY = new LinkedHashSet<>();

    private ConfigAccess() {
    }

    // Los mods Comfy's instalados (por su id), en orden alfabético; Atmosphere siempre el PRIMERO (petición del usuario: es el que más se ajusta)
    static List<String> comfyMods() {
        List<String> ids = new ArrayList<>();
        ModList.get().getMods().forEach(info -> {
            if (info.getModId().startsWith("comfys")) {
                ids.add(info.getModId());
            }
        });
        ids.sort(java.util.Comparator.comparing((String id) -> !id.equals("comfysatmosphere")).thenComparing(java.util.Comparator.naturalOrder()));
        return ids;
    }

    // El nombre REAL del mod (el de su archivo, "Comfy's Combat"...): petición del usuario, todos deben verse como "Comfy's ...".
    // (Se puede seguir poniendo otro con "comfyshud.settings.mod.<id>" en los idiomas, pero ya no se usa)
    static String displayName(String modId) {
        String key = "comfyshud.settings.mod." + modId;
        if (I18n.exists(key)) {
            return I18n.get(key);
        }
        return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getDisplayName()).orElseGet(() -> nameFromId(modId));
    }

    // Un mod DESACTIVADO no está cargado y no se sabe su nombre: se forma con su id ("comfysscarymonsters" -> "Comfy's Scary Monsters")
    private static final Map<String, String> MULTI_WORD = Map.of(
            "scarymonsters", "Scary Monsters", "quietchat", "Quiet Chat", "firstperson", "First Person", "modmenu", "Mod Menu");

    private static String nameFromId(String modId) {
        if (!modId.startsWith("comfys") || modId.length() <= 6) {
            return modId;
        }
        String rest = modId.substring(6);
        String words = MULTI_WORD.getOrDefault(rest, Character.toUpperCase(rest.charAt(0)) + rest.substring(1));
        return "Comfy's " + words;
    }

    // Todas las opciones de un mod: primero las de tu pantalla (cliente), luego las del juego (común) y, dentro de un mundo, las del
    // servidor (las reglas de ese mundo: fuera de un mundo no están cargadas)
    static List<Entry> entriesOf(String modId) {
        List<Entry> result = new ArrayList<>();
        for (ModConfig.Type type : new ModConfig.Type[] { ModConfig.Type.CLIENT, ModConfig.Type.COMMON, ModConfig.Type.SERVER }) {
            for (ModConfig config : ModConfigs.getConfigSet(type)) {
                if (config.getModId().equals(modId) && config.getSpec() instanceof ModConfigSpec spec && spec.isLoaded()) {
                    collect(modId, type, spec, spec.getValues(), result);
                }
            }
        }
        return result;
    }

    private static void collect(String modId, ModConfig.Type type, ModConfigSpec spec, UnmodifiableConfig values, List<Entry> out) {
        for (Map.Entry<String, Object> e : values.valueMap().entrySet()) {
            if (e.getValue() instanceof ModConfigSpec.ConfigValue<?> value) {
                out.add(new Entry(modId, type, spec, value, value.getPath()));
            } else if (e.getValue() instanceof UnmodifiableConfig sub) {
                collect(modId, type, spec, sub, out);
            }
        }
    }

    // Una opción concreta (por su ruta del archivo, p. ej. "jumpAnimations" o "animations.fists"); null si ese mod no está o no la tiene
    static Entry find(String modId, String dottedPath) {
        if (!ModList.get().isLoaded(modId)) {
            return null;
        }
        for (Entry entry : entriesOf(modId)) {
            if (entry.dotted().equals(dottedPath)) {
                return entry;
            }
        }
        return null;
    }

    // ¿Se puede cambiar ahora? Los archivos de cliente y común son siempre de tu ordenador, así que sí. Los del servidor, solo en tu propio
    // mundo (un jugador o LAN abierto por ti: el servidor es tu ordenador y guarda su archivo); en el servidor de otra persona las reglas
    // las pone su archivo y aquí solo se ven
    static boolean editable(Entry entry) {
        if (entry.type() == ModConfig.Type.SERVER) {
            return net.minecraft.client.Minecraft.getInstance().getSingleplayerServer() != null;
        }
        return entry.type() == ModConfig.Type.CLIENT || entry.type() == ModConfig.Type.COMMON;
    }

    @SuppressWarnings("unchecked")
    static <T> void set(Entry entry, T newValue) {
        ((ModConfigSpec.ConfigValue<T>) entry.value()).set(newValue);
        DIRTY.add(entry.spec());
    }

    static Object get(Entry entry) {
        return entry.value().getRaw();
    }

    static boolean isDefault(Entry entry) {
        Object now = get(entry);
        Object def = entry.value().getDefault();
        return now == null ? def == null : now.equals(def);
    }

    static void reset(Entry entry) {
        set(entry, entry.value().getDefault());
    }

    // Guarda los archivos cambiados (y NeoForge avisa al mod de que su configuración se ha recargado)
    static void saveAll() {
        for (ModConfigSpec spec : DIRTY) {
            try {
                spec.save();
            } catch (RuntimeException e) {
                com.comfyghoster.comfyshud.ComfysHud.LOGGER.warn("Could not save a Comfy's config", e);
            }
        }
        DIRTY.clear();
    }

    // El nombre de una opción: el texto traducido si el mod lo tiene; si no, la clave puesta bonita ("jumpFlipChance" -> "Jump flip chance")
    static Component label(Entry entry) {
        String key = entry.valueSpec().getTranslationKey();
        if (key == null) {
            key = entry.modId() + ".configuration." + entry.key();
        }
        if (I18n.exists(key)) {
            return Component.translatable(key);
        }
        return Component.literal(humanize(entry.key()));
    }

    // Su explicación: la traducida si existe; si no, el comentario del archivo (suele estar en inglés)
    static String description(Entry entry) {
        String key = entry.valueSpec().getTranslationKey();
        if (key == null) {
            key = entry.modId() + ".configuration." + entry.key();
        }
        if (I18n.exists(key + ".tooltip")) {
            return I18n.get(key + ".tooltip");
        }
        String comment = entry.valueSpec().getComment();
        return comment == null ? "" : comment.trim();
    }

    static String humanize(String key) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (i == 0) {
                out.append(Character.toUpperCase(c));
            } else if (Character.isUpperCase(c) && !Character.isUpperCase(key.charAt(i - 1))) {
                out.append(' ').append(Character.toLowerCase(c));
            } else if (c == '_') {
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
