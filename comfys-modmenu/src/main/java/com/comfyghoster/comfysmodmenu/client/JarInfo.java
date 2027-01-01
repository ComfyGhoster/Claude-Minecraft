package com.comfyghoster.comfysmodmenu.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;

// LO QUE DICE DE SÍ MISMO UN .JAR que aún no está cargado (su META-INF/neoforge.mods.toml): qué mods lleva y qué otros mods necesita. También se
// miran los .jar que lleva dentro (muchos mods traen así sus librerías). Solo se lee: nunca se ejecuta nada del archivo
record JarInfo(Map<String, String> mods, Map<String, String> bundled, List<Need> needs) {
    // required = lo necesita; si no, es incompatible con él
    record Need(String modId, String range, boolean required) {
    }

    private static final int MAX_NESTED = 64 << 20;

    static JarInfo read(Path file) throws IOException {
        JarInfo info = new JarInfo(new HashMap<>(), new HashMap<>(), new ArrayList<>());
        try (InputStream in = Files.newInputStream(file)) {
            info.scan(in, 0);
        }
        return info;
    }

    // Solo los mods que declara el propio archivo, sin mirar los de dentro (rápido). Vacío si no es un mod o no se entiende
    static Map<String, String> declared(Path file) {
        JarInfo info = new JarInfo(new HashMap<>(), new HashMap<>(), new ArrayList<>());
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry toml = zip.getEntry("META-INF/neoforge.mods.toml");
            if (toml != null) {
                info.parse(new String(zip.getInputStream(toml).readNBytes(1 << 20), StandardCharsets.UTF_8), null, 0);
            }
        } catch (IOException e) {
            return Map.of();
        }
        return info.mods;
    }

    private void scan(InputStream in, int depth) throws IOException {
        ZipInputStream zip = new ZipInputStream(in);
        String toml = null;
        String version = null;
        for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
            String name = entry.getName();
            if (name.equals("META-INF/neoforge.mods.toml")) {
                toml = new String(zip.readNBytes(1 << 20), StandardCharsets.UTF_8);
            } else if (name.equals("META-INF/MANIFEST.MF")) {
                version = new Manifest(new ByteArrayInputStream(zip.readNBytes(1 << 20))).getMainAttributes().getValue("Implementation-Version");
            } else if (depth < 3 && name.startsWith("META-INF/") && name.endsWith(".jar")) {
                scan(new ByteArrayInputStream(zip.readNBytes(MAX_NESTED)), depth + 1);
            }
        }
        if (toml != null) {
            parse(toml, version, depth);
        }
    }

    private void parse(String toml, String jarVersion, int depth) throws IOException {
        try {
            UnmodifiableConfig config = new TomlParser().parse(new StringReader(toml));
            List<UnmodifiableConfig> list = config.get("mods");
            if (list == null) {
                return;
            }
            for (UnmodifiableConfig mod : list) {
                String id = mod.get("modId");
                String version = mod.get("version") instanceof String v && !v.contains("${") ? v : jarVersion;
                (depth == 0 ? mods : bundled).put(id, version == null ? "" : version);
                List<UnmodifiableConfig> dependencies = depth > 0 ? null : config.get(List.of("dependencies", id));
                if (dependencies == null) {
                    continue;
                }
                for (UnmodifiableConfig need : dependencies) {
                    String type = String.valueOf((Object) need.getOrElse("type", "required"));
                    boolean required = type.equalsIgnoreCase("required");
                    // (lo que solo hace falta en un servidor dedicado no cuenta aquí)
                    if ((required || type.equalsIgnoreCase("incompatible")) && need.get("modId") instanceof String needId
                            && !"SERVER".equalsIgnoreCase(String.valueOf((Object) need.getOrElse("side", "BOTH")))) {
                        needs.add(new Need(needId, String.valueOf((Object) need.getOrElse("versionRange", "")), required));
                    }
                }
            }
        } catch (RuntimeException e) {
            throw new IOException("unreadable neoforge.mods.toml", e);
        }
    }
}
