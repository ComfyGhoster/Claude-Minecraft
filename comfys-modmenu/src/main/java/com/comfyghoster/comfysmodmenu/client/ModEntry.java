package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;

import net.neoforged.fml.ModList;
import net.neoforged.fml.i18n.MavenVersionTranslator;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforgespi.language.IModInfo;

// UN MOD DE LA LISTA: los cargados (sus datos salen de NeoForge) y los desactivados (archivos .jar.disabled de la carpeta de mods: sus datos
// se leen de su META-INF/neoforge.mods.toml, sin cargarlos)
public final class ModEntry {
    final String id;
    final String name;
    final String version;
    final String authors;
    final String license;
    final String description;
    final String url;
    final String logo;
    // Cargado ahora mismo (info != null) o desactivado (file = su archivo ahora mismo, con o sin ".disabled")
    final IModInfo info;
    Path file;
    final boolean library;
    final boolean comfy;
    final String searchKey;
    private Boolean hasConfig;

    private ModEntry(String id, String name, String version, String authors, String license, String description, String url, String logo,
            IModInfo info, Path file) {
        this.id = id;
        this.name = name == null || name.isBlank() ? id : name;
        this.version = version == null ? "" : version;
        this.authors = authors == null ? "" : authors;
        this.license = license == null ? "" : license;
        this.description = description == null ? "" : description.strip();
        this.url = url;
        this.logo = logo;
        this.info = info;
        this.file = file;
        this.comfy = id.startsWith("comfys");
        this.library = !comfy && looksLikeLibrary(id, this.name, this.description);
        this.searchKey = normalize(this.name + " " + id + " " + this.authors);
    }

    boolean loaded() {
        return info != null;
    }

    // ¿Tiene pantalla de ajustes? (se mira una vez)
    boolean hasConfig() {
        if (hasConfig == null) {
            // Su propia pantalla de ajustes o, si no tiene, archivos de config de NeoForge (se abren con la pantalla genérica de NeoForge)
            hasConfig = info != null && (IConfigScreenFactory.getForMod(info).isPresent() || hasConfigFiles(id)
                    || (id.startsWith("comfys") && net.neoforged.fml.ModList.get().isLoaded("comfyshud")));
        }
        return hasConfig;
    }

    // ¿Tiene archivos de ajustes de NeoForge (ModConfigSpec)? Muchos mods los tienen sin registrar una pantalla
    static boolean hasConfigFiles(String modId) {
        try {
            return net.neoforged.fml.config.ModConfigs.getModConfigs(modId).stream()
                    .anyMatch(c -> c.getSpec() instanceof net.neoforged.neoforge.common.ModConfigSpec);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ¿Es una librería? (no hay un dato oficial: se adivina por el nombre y la descripción)
    private static boolean looksLikeLibrary(String id, String name, String description) {
        String n = (id + " " + name).toLowerCase(Locale.ROOT);
        String d = description.toLowerCase(Locale.ROOT);
        return n.matches(".*(lib|api|core|library|config|kotlin|forgified|connector|framework|toolkit).*")
                || d.contains("library") || d.contains("librería") || d.contains(" api ") || d.startsWith("api ")
                || d.contains("dependency") || d.contains("required by");
    }

    static String normalize(String text) {
        return java.text.Normalizer.normalize(text.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    // ---- Los cargados

    static List<ModEntry> loadedMods() {
        List<ModEntry> list = new ArrayList<>();
        for (IModInfo mod : ModList.get().getMods()) {
            String authors = mod.getConfig().getConfigElement("authors").map(Object::toString).orElse("");
            String url = mod.getModURL().map(Object::toString)
                    .orElse(mod.getConfig().getConfigElement("displayURL").map(Object::toString).orElse(null));
            String license = mod.getOwningFile() != null ? mod.getOwningFile().getLicense() : "";
            list.add(new ModEntry(mod.getModId(), mod.getDisplayName(), MavenVersionTranslator.artifactVersionToString(mod.getVersion()), authors,
                    license, mod.getDescription(), url, mod.getLogoFile().orElse(null), mod, null));
        }
        list.sort(Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT)));
        return list;
    }

    // ---- Los desactivados (cada .jar.disabled de la carpeta de mods; si un archivo lleva varios mods, sale el primero)

    static List<ModEntry> disabledMods() {
        List<ModEntry> list = new ArrayList<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(ModToggle.modsDir(), "*.jar.disabled")) {
            for (Path file : files) {
                try {
                    list.add(fromDisabled(file));
                } catch (IOException | RuntimeException e) {
                    String name = file.getFileName().toString();
                    list.add(new ModEntry(name.toLowerCase(Locale.ROOT), name.substring(0, name.length() - ".jar.disabled".length()), "", "", "", "",
                            null, null, null, file));
                }
            }
        } catch (IOException | RuntimeException e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: no se pudo mirar la carpeta de mods", e);
        }
        list.sort(Comparator.comparing(e -> e.name.toLowerCase(Locale.ROOT)));
        return list;
    }

    private static final Pattern STRING = Pattern.compile("^\\s*([A-Za-z]+)\\s*=\\s*(\"\"\"|'''|\"|')(.*)$");

    private static ModEntry fromDisabled(Path file) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry entry = zip.getEntry("META-INF/neoforge.mods.toml");
            if (entry == null) {
                entry = zip.getEntry("META-INF/mods.toml");
            }
            if (entry == null) {
                // (un mod de Fabric con Connector, por ejemplo: solo el nombre del archivo)
                throw new IOException("sin mods.toml");
            }
            String toml;
            try (InputStream in = zip.getInputStream(entry)) {
                toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            // Lo de antes del primer [[mods]] es del archivo (la licencia); lo de después, del primer mod
            int modsAt = toml.indexOf("[[mods]]");
            String fileSection = modsAt >= 0 ? toml.substring(0, modsAt) : toml;
            String modSection = modsAt >= 0 ? toml.substring(modsAt) : toml;
            int next = modSection.indexOf("[[", 8);
            if (next > 0) {
                modSection = modSection.substring(0, next);
            }
            String id = value(modSection, "modId");
            String version = value(modSection, "version");
            if (version != null && version.contains("${")) {
                version = jarVersion(zip);
            }
            String fallback = file.getFileName().toString();
            return new ModEntry(id != null ? id : fallback.toLowerCase(Locale.ROOT), value(modSection, "displayName"), version,
                    value(modSection, "authors"), value(fileSection, "license"), value(modSection, "description"), value(modSection, "displayURL"),
                    value(modSection, "logoFile") != null ? value(modSection, "logoFile") : value(fileSection, "logoFile"), null, file);
        }
    }

    // Lee "clave = valor" de un trozo de TOML (comillas simples, dobles o triples, en una o varias líneas)
    private static String value(String toml, String key) {
        String[] lines = toml.split("\\r?\\n");
        for (int i = 0; i < lines.length; i++) {
            Matcher m = STRING.matcher(lines[i]);
            if (!m.matches() || !m.group(1).equals(key)) {
                continue;
            }
            String quote = m.group(2);
            String rest = m.group(3);
            if (quote.length() == 3) {
                StringBuilder out = new StringBuilder();
                String line = rest;
                int j = i;
                while (true) {
                    int end = line.indexOf(quote);
                    if (end >= 0) {
                        out.append(line, 0, end);
                        return out.toString().strip();
                    }
                    out.append(line).append('\n');
                    if (++j >= lines.length) {
                        return out.toString().strip();
                    }
                    line = lines[j];
                }
            }
            int end = rest.indexOf(quote);
            return end >= 0 ? rest.substring(0, end) : rest;
        }
        return null;
    }

    private static String jarVersion(ZipFile zip) {
        try {
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifest != null) {
                try (InputStream in = zip.getInputStream(manifest)) {
                    return new Manifest(in).getMainAttributes().getValue("Implementation-Version");
                }
            }
        } catch (IOException ignored) {
            // (sin versión)
        }
        return null;
    }

    // Abre el logo del mod (o null): de su archivo cargado o de dentro del .jar desactivado
    InputStream openLogo() throws IOException {
        if (logo == null || logo.isBlank()) {
            return null;
        }
        if (info != null) {
            if (info.getOwningFile() == null || info.getOwningFile().getFile() == null) {
                return null;
            }
            Path path = info.getOwningFile().getFile().findResource(logo.split("[/\\\\]"));
            return path != null && Files.exists(path) ? Files.newInputStream(path) : null;
        }
        ZipFile zip = new ZipFile(file.toFile());
        ZipEntry entry = zip.getEntry(logo.replace('\\', '/'));
        if (entry == null) {
            zip.close();
            return null;
        }
        byte[] bytes;
        try (InputStream in = zip.getInputStream(entry)) {
            bytes = in.readAllBytes();
        } finally {
            zip.close();
        }
        return new java.io.ByteArrayInputStream(bytes);
    }
}
