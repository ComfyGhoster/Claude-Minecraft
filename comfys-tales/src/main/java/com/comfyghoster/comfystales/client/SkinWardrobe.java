package com.comfyghoster.comfystales.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Look;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

// TUS SKINS GUARDADAS: una carpeta (comfystales/skins, dentro de la del juego) con un PNG por skin, y al lado aspecto.json con la que llevas y tus ajustes.
// Vale para todos los mundos y servidores. El nombre de cada una es el de su archivo
final class SkinWardrobe {
    static final class Skin {
        final String name;
        final byte[] png;
        boolean slim;
        ResourceLocation texture;

        Skin(String name, byte[] png, boolean slim) {
            this.name = name;
            this.png = png;
            this.slim = slim;
        }
    }

    private static final List<Skin> SKINS = new ArrayList<>();
    private static JsonObject settings;

    private SkinWardrobe() {
    }

    private static Path root() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("comfystales");
    }

    static Path folder() {
        return root().resolve("skins");
    }

    private static JsonObject settings() {
        if (settings == null) {
            settings = new JsonObject();
            Path file = root().resolve("aspecto.json");
            if (Files.exists(file)) {
                try {
                    settings = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                } catch (IOException | RuntimeException e) {
                    ComfysTales.LOGGER.warn("Could not read {}", file, e);
                }
            }
        }
        return settings;
    }

    private static void save() {
        try {
            Files.createDirectories(root());
            Files.writeString(root().resolve("aspecto.json"), new GsonBuilder().setPrettyPrinting().create().toJson(settings()));
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not save the look", e);
        }
    }

    // ---- Las skins
    static List<Skin> skins() {
        return SKINS;
    }

    // Vuelve a mirar la carpeta (las que se hayan metido a mano también salen)
    static void reload() {
        release();
        if (!Files.isDirectory(folder())) {
            return;
        }
        try (var files = Files.list(folder())) {
            for (Path file : files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")).sorted().limit(200).toList()) {
                try {
                    String name = nameOf(file);
                    byte[] png = SkinFiles.read(file);
                    SKINS.add(new Skin(name, png, slimOf(name, SkinFiles.looksSlim(Files.readAllBytes(file)))));
                } catch (SkinFiles.BadSkin | IOException e) {
                    ComfysTales.LOGGER.info("{} is not a skin; skipping it", file.getFileName());
                }
            }
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not list the skins", e);
        }
    }

    static void release() {
        for (Skin skin : SKINS) {
            if (skin.texture != null) {
                Minecraft.getInstance().getTextureManager().release(skin.texture);
            }
        }
        SKINS.clear();
    }

    @Nullable
    static ResourceLocation texture(Skin skin) {
        if (skin.texture == null) {
            skin.texture = ClientLooks.register(skin.png);
        }
        return skin.texture;
    }

    private static String nameOf(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.length() - 4);
    }

    private static boolean slimOf(String name, boolean guess) {
        JsonObject slim = settings().getAsJsonObject("brazos_finos");
        return slim != null && slim.has(name) ? slim.get(name).getAsBoolean() : guess;
    }

    static void setSlim(Skin skin, boolean slim) {
        skin.slim = slim;
        if (!settings().has("brazos_finos")) {
            settings().add("brazos_finos", new JsonObject());
        }
        settings().getAsJsonObject("brazos_finos").addProperty(skin.name, slim);
        save();
    }

    // Guarda una nueva (si ya hay otra con ese nombre y es distinta, "nombre 2"...). Devuelve con qué nombre ha quedado
    static String add(String wanted, byte[] png, boolean slim) throws IOException {
        String clean = wanted.replaceAll("[^\\p{L}\\p{N} _.-]", "").strip();
        clean = clean.isEmpty() || clean.startsWith(".") ? "skin" : clean.substring(0, Math.min(32, clean.length())).strip();
        Files.createDirectories(folder());
        String name = clean;
        for (int i = 2; Files.exists(folder().resolve(name + ".png")); i++) {
            if (java.util.Arrays.equals(Files.readAllBytes(folder().resolve(name + ".png")), png)) {
                return name;
            }
            name = clean + " " + i;
        }
        Files.write(folder().resolve(name + ".png"), png);
        reload();
        String added = name;
        SKINS.stream().filter(s -> s.name.equals(added)).findFirst().ifPresent(s -> setSlim(s, slim));
        return name;
    }

    // Quita una de la carpeta (es la copia que guardó el mod: el archivo de donde vino no se toca)
    static void remove(Skin skin) {
        try {
            Files.deleteIfExists(folder().resolve(skin.name + ".png"));
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not delete the skin {}", skin.name, e);
        }
        reload();
    }

    // ---- El aspecto que llevas
    static String wornName() {
        return settings().has("skin") ? settings().get("skin").getAsString() : "";
    }

    static boolean clothes() {
        return settings().has("ropa_de_la_skin") && settings().get("ropa_de_la_skin").getAsBoolean();
    }

    static int hidden() {
        return settings().has("armadura_oculta") ? settings().get("armadura_oculta").getAsInt() : 0;
    }

    static void wear(String name, boolean clothes, int hidden) {
        settings().addProperty("skin", name);
        settings().addProperty("ropa_de_la_skin", clothes);
        settings().addProperty("armadura_oculta", hidden);
        save();
    }

    // Lo guardado, listo para ponérselo (al entrar a un mundo)
    static Look current() {
        String name = wornName();
        Path file = folder().resolve(name + ".png");
        if (!name.isEmpty() && Files.exists(file)) {
            try {
                return new Look(SkinFiles.read(file), slimOf(name, SkinFiles.looksSlim(Files.readAllBytes(file))), clothes(), hidden());
            } catch (SkinFiles.BadSkin | IOException e) {
                ComfysTales.LOGGER.warn("The chosen skin {} could not be read; using the account's", name);
            }
        }
        return new Look(new byte[0], false, clothes(), hidden());
    }
}
