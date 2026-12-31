package com.comfyghoster.comfysanimations.client;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlFormat;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

// CONSERVAR LA CONFIG DEL JUGADOR. Las opciones del "cuerpo vivo" (pasos procedurales, manos que tocan, equilibrio, cojera, sigilo,
// comer, escaleras...) antes eran de Comfy's Movements, en config/comfysmovements-client.toml. Ahora son de Animations.
// La PRIMERA vez que arranca esta versión (el archivo de Animations todavía no tiene esas claves) se copian los valores que el jugador
// tenía en el de Movements. Si ese archivo ya no las tiene (porque la versión nueva de Movements arrancó antes y NeoForge lo corrigió),
// se buscan en la copia que NeoForge deja al corregirlo (comfysmovements-client-N.toml.bak, la más reciente que las tenga).
// El archivo de Movements NO se toca desde aquí.
// Cómo: NeoForge carga los archivos de config DESPUÉS de construir todos los mods. Así que al construir Animations (prepare) se leen los
// viejos (aún sin corregir) y, cuando NeoForge carga el de Animations (onLoading), se ponen los valores y se guarda
public final class BodyConfigMigration {
    private static final String NEW_FILE = ComfysAnimations.MODID + "-client.toml";
    private static final String OLD_NAME = "comfysmovements-client";
    // Las opciones que se mudaron (la clave es la misma en el archivo viejo y en el nuevo)
    private static final List<ModConfigSpec.BooleanValue> MOVED = List.of(Config.PROCEDURAL_WALK, Config.WALK_BODY_DROP, Config.HAND_REACH,
            Config.CONTAINER_HANDS, Config.LOOK_REACH, Config.SUN_SHADE, Config.EDGE_BALANCE, Config.HUNGER_LIMP, Config.LADDER_BODY_LOCK,
            Config.STEALTH_CROUCH, Config.EAT_ANIMATION, Config.LADDER_ANIMATION);

    private static final Map<ModConfigSpec.BooleanValue, Boolean> PENDING = new LinkedHashMap<>();
    private static String from;
    // El interruptor viejo de la carrera (cartoonRun) estaba apagado: ahora es el estilo realista
    private static boolean realisticRun;

    private BodyConfigMigration() {
    }

    // Lo llama ComfysAnimations antes de registrar la config
    public static void prepare() {
        Path dir = FMLPaths.CONFIGDIR.get();
        UnmodifiableConfig current = parse(dir.resolve(NEW_FILE));
        realisticRun = current != null && !current.contains(Config.RUN_STYLE.getPath()) && Boolean.FALSE.equals(current.get("cartoonRun"));
        if (alreadyMoved(dir.resolve(NEW_FILE))) {
            return;
        }
        // Primero el archivo de Movements; si no tiene las claves, sus copias .bak de la más nueva a la más vieja
        List<Path> candidates = new ArrayList<>();
        candidates.add(dir.resolve(OLD_NAME + ".toml"));
        candidates.addAll(backups(dir));
        for (Path file : candidates) {
            if (read(file)) {
                from = file.getFileName().toString();
                return;
            }
        }
    }

    // ¿El archivo de Animations ya tiene las opciones mudadas? (con una basta: se escriben todas juntas)
    private static boolean alreadyMoved(Path file) {
        UnmodifiableConfig config = parse(file);
        return config != null && config.contains(MOVED.get(0).getPath());
    }

    // Las copias que NeoForge deja al corregir el archivo de Movements, de la más nueva a la más vieja
    private static List<Path> backups(Path dir) {
        List<Path> found = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, OLD_NAME + "-*.toml.bak")) {
            stream.forEach(found::add);
        } catch (IOException e) {
            return found;
        }
        found.sort(Comparator.comparingLong(BodyConfigMigration::modified).reversed());
        return found;
    }

    private static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    // Lee los valores de un archivo viejo; true si tenía al menos una de las opciones
    private static boolean read(Path file) {
        UnmodifiableConfig old = parse(file);
        if (old == null) {
            return false;
        }
        for (ModConfigSpec.BooleanValue option : MOVED) {
            if (old.get(option.getPath()) instanceof Boolean value) {
                PENDING.put(option, value);
            }
        }
        return !PENDING.isEmpty();
    }

    private static UnmodifiableConfig parse(Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            return TomlFormat.instance().createParser().parse(reader);
        } catch (Exception e) {
            // Un archivo roto no debe impedir arrancar: esas opciones se quedan con su valor de serie
            ComfysAnimations.LOGGER.warn("Could not read the config file {} while moving the body options into {}", file.getFileName(),
                    NEW_FILE, e);
            return null;
        }
    }

    // NeoForge acaba de cargar (o crear) un archivo de config: si es el de Animations y hay valores viejos que copiar, se copian y se guarda
    public static void onLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() != Config.SPEC) {
            return;
        }
        if (realisticRun) {
            realisticRun = false;
            Config.RUN_STYLE.set(Config.RunStyle.REALISTIC);
            Config.SPEC.save();
        }
        if (PENDING.isEmpty()) {
            return;
        }
        PENDING.forEach((option, value) -> option.set(value));
        ComfysAnimations.LOGGER.info("Copied {} body options ({}) from {} into {}", PENDING.size(),
                String.join(", ", PENDING.keySet().stream().map(o -> String.join(".", o.getPath()) + "=" + PENDING.get(o)).toList()), from,
                NEW_FILE);
        PENDING.clear();
        Config.SPEC.save();
    }
}
