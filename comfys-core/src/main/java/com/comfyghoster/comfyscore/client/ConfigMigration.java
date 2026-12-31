package com.comfyghoster.comfyscore.client;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import com.comfyghoster.comfyscore.ComfysCore;
import com.comfyghoster.comfyscore.CoreConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlFormat;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

// CONSERVAR LA CONFIG DEL JUGADOR. Las opciones de Core antes vivían en otros mods:
//  - limbBends, firstPersonAnimations y firstPersonYieldToPunchy en config/comfysmovements-client.toml
//  - firstPersonAnimations y firstPersonYieldToPunchy en config/comfyscombat-common.toml (con los dos mods, mandaba la de Combat)
// La PRIMERA vez que se arranca con Core (todavía no existe config/comfyscore-client.toml), se leen esos archivos viejos y se copian sus
// valores al archivo nuevo. Los viejos NO se tocan desde aquí (Movements y Combat ya no usan esas claves y NeoForge las quita solo al
// cargarlos). Si alguien borra comfyscore-client.toml, se vuelve a copiar desde lo que quede en los viejos (o se usan los de serie).
// Cómo: NeoForge carga los archivos de config DESPUÉS de construir todos los mods. Así que al construir Core (prepare) se leen los viejos
// (aún sin tocar), y cuando NeoForge carga el nuevo (onLoading) se ponen los valores y se guarda
public final class ConfigMigration {
    private static final String NEW_FILE = ComfysCore.MODID + "-client.toml";
    // Cada opción con el valor que tenía el jugador (en orden de lectura: el último archivo leído manda)
    private static final Map<ModConfigSpec.BooleanValue, Boolean> PENDING = new LinkedHashMap<>();
    private static final Map<ModConfigSpec.BooleanValue, String> FROM = new LinkedHashMap<>();

    private ConfigMigration() {
    }

    // Lo llama ComfysCoreClient antes de registrar la config
    public static void prepare() {
        Path dir = FMLPaths.CONFIGDIR.get();
        if (Files.exists(dir.resolve(NEW_FILE))) {
            return;
        }
        // Primero Movements y luego Combat: si están las dos, gana Combat (era la que valía cuando estaban los dos mods)
        read(dir.resolve("comfysmovements-client.toml"), CoreConfig.LIMB_BENDS, CoreConfig.FIRST_PERSON_ANIMATIONS,
                CoreConfig.FIRST_PERSON_YIELD_TO_PUNCHY);
        read(dir.resolve("comfyscombat-common.toml"), CoreConfig.FIRST_PERSON_ANIMATIONS, CoreConfig.FIRST_PERSON_YIELD_TO_PUNCHY);
    }

    private static void read(Path file, ModConfigSpec.BooleanValue... options) {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            UnmodifiableConfig old = TomlFormat.instance().createParser().parse(reader);
            for (ModConfigSpec.BooleanValue option : options) {
                // La clave es la misma en el archivo viejo y en el nuevo ("limbBends"...)
                Object value = old.get(option.getPath());
                if (value instanceof Boolean b) {
                    PENDING.put(option, b);
                    FROM.put(option, file.getFileName().toString());
                }
            }
        } catch (Exception e) {
            // Un archivo viejo roto no debe impedir arrancar: esas opciones se quedan con su valor de serie
            ComfysCore.LOGGER.warn("Could not read the old config file {} to copy its values into {}", file.getFileName(), NEW_FILE, e);
        }
    }

    // NeoForge acaba de cargar (o crear) un archivo de config: si es el de Core y hay valores viejos que copiar, se copian y se guarda
    public static void onLoading(ModConfigEvent.Loading event) {
        if (PENDING.isEmpty() || event.getConfig().getSpec() != CoreConfig.CLIENT_SPEC) {
            return;
        }
        PENDING.forEach((option, value) -> {
            option.set(value);
            ComfysCore.LOGGER.info("Copied {} = {} from {} into {}", String.join(".", option.getPath()), value, FROM.get(option), NEW_FILE);
        });
        PENDING.clear();
        FROM.clear();
        CoreConfig.CLIENT_SPEC.save();
    }
}
