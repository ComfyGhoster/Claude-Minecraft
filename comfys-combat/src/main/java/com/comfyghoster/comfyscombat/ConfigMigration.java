package com.comfyghoster.comfyscombat;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlFormat;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

// CONSERVAR LA CONFIG DEL JUGADOR. Hasta ahora todas las opciones estaban en UN archivo, config/comfyscombat-common.toml. Ahora hay dos:
// comfyscombat-client.toml (lo visual) y comfyscombat-server.toml (lo del juego). La PRIMERA vez que falta cada archivo nuevo, se copian
// a él los valores que el jugador tenía en el viejo:
// - al construir el mod (prepare) se lee el archivo viejo. NeoForge todavía no ha cargado ninguna config (lo hace después de construir
//   todos los mods), y como Combat ya no registra una config "common", NeoForge nunca toca ni "corrige" el archivo viejo: se queda tal cual
//   (Comfy's Core también lee de él sus opciones de primera persona)
// - cuando NeoForge carga (o crea) el archivo nuevo (onLoading), se le ponen esos valores y se guarda. El de servidor se carga al abrir un
//   mundo (o al arrancar el servidor dedicado); hasta entonces los valores esperan en memoria. En un servidor ajeno no se toca nada: allí
//   manda la config que envía el servidor (esa no tiene archivo)
// Si se borra un archivo nuevo, se vuelve a copiar del viejo. Las opciones que no están en el archivo viejo (o con un valor no válido) se
// quedan con su valor de serie
public final class ConfigMigration {
    private static final String OLD_FILE = ComfysCombat.MODID + "-common.toml";
    private static final String CLIENT_FILE = ComfysCombat.MODID + "-client.toml";
    private static final String SERVER_FILE = ComfysCombat.MODID + "-server.toml";
    // Opciones que se renombraron al separar los archivos (nombre nuevo -> nombre en el archivo viejo). Los "V2"/"V3" se pusieron en su día
    // para forzar valores nuevos; ahora vuelven a su nombre limpio
    private static final Map<String, String> OLD_NAMES = Map.of(
            "swordGuardBlocks", "swordGuardBlocksV2",
            "hitStop", "hitStopV2",
            "cameraShake", "cameraShakeV2",
            "mobTangleChance", "mobTangleChanceV2",
            "mobTangleSeconds", "mobTangleSecondsV3");

    private static final Map<ModConfigSpec.ConfigValue<Object>, Object> CLIENT_VALUES = new LinkedHashMap<>();
    private static final Map<ModConfigSpec.ConfigValue<Object>, Object> SERVER_VALUES = new LinkedHashMap<>();

    private ConfigMigration() {
    }

    // Lo llama ComfysCombat al construir el mod (en el cliente, client = true)
    static void prepare(boolean client) {
        Path dir = FMLPaths.CONFIGDIR.get();
        Path oldFile = dir.resolve(OLD_FILE);
        boolean needClient = client && !Files.exists(dir.resolve(CLIENT_FILE));
        boolean needServer = !Files.exists(dir.resolve(SERVER_FILE));
        if ((!needClient && !needServer) || !Files.isRegularFile(oldFile)) {
            return;
        }
        UnmodifiableConfig old;
        try (Reader reader = Files.newBufferedReader(oldFile)) {
            old = TomlFormat.instance().createParser().parse(reader);
        } catch (Exception e) {
            // Un archivo viejo roto no debe impedir arrancar: se usan los valores de serie
            ComfysCombat.LOGGER.warn("Could not read the old config file {}; the new config files will use the default values", OLD_FILE, e);
            return;
        }
        if (needClient) {
            collect(old, Config.CLIENT_SPEC, CLIENT_VALUES);
        }
        if (needServer) {
            collect(old, Config.SERVER_SPEC, SERVER_VALUES);
        }
    }

    // Para cada opción del archivo nuevo, el valor que tenía en el viejo (si lo tenía y es válido)
    @SuppressWarnings("unchecked")
    private static void collect(UnmodifiableConfig old, ModConfigSpec spec, Map<ModConfigSpec.ConfigValue<Object>, Object> into) {
        for (Object entry : spec.getValues().valueMap().values()) {
            if (!(entry instanceof ModConfigSpec.ConfigValue<?> value)) {
                continue;
            }
            List<String> path = value.getPath();
            String key = path.get(path.size() - 1);
            Object raw = old.get(OLD_NAMES.getOrDefault(key, key));
            Object converted = convert(raw, value.getDefault());
            if (converted != null && value.getSpec().test(converted)) {
                into.put((ModConfigSpec.ConfigValue<Object>) value, converted);
            }
        }
    }

    // El lector de TOML da los números como Integer, Long o Double según cómo estén escritos, y los enums como texto
    private static Object convert(Object raw, Object def) {
        if (raw == null) {
            return null;
        }
        if (def instanceof Double && raw instanceof Number number) {
            return number.doubleValue();
        }
        if (def instanceof Integer && raw instanceof Number number) {
            return number.intValue();
        }
        if (def instanceof Enum<?> e && raw instanceof String name) {
            for (Object constant : e.getDeclaringClass().getEnumConstants()) {
                if (((Enum<?>) constant).name().equalsIgnoreCase(name)) {
                    return constant;
                }
            }
            return null;
        }
        return def != null && def.getClass().isInstance(raw) ? raw : null;
    }

    // NeoForge acaba de cargar (o crear) un archivo de config: si es uno de los nuevos y hay valores viejos que copiar, se copian y se guarda
    static void onLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == Config.CLIENT_SPEC) {
            apply(CLIENT_VALUES, Config.CLIENT_SPEC, CLIENT_FILE);
        } else if (event.getConfig().getSpec() == Config.SERVER_SPEC && event.getConfig().getFullPath() != null) {
            // (sin archivo = la config que manda un servidor ajeno: esa no se toca)
            apply(SERVER_VALUES, Config.SERVER_SPEC, SERVER_FILE);
        }
    }

    private static void apply(Map<ModConfigSpec.ConfigValue<Object>, Object> values, ModConfigSpec spec, String file) {
        if (values.isEmpty()) {
            return;
        }
        values.forEach(ModConfigSpec.ConfigValue::set);
        ComfysCombat.LOGGER.info("Copied {} option values from the old {} into {}", values.size(), OLD_FILE, file);
        values.clear();
        spec.save();
    }
}
