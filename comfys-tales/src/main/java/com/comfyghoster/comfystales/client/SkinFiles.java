package com.comfyghoster.comfystales.client;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import com.comfyghoster.comfystales.Look;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.SkullBlockEntity;

// LAS IMÁGENES DE SKIN: leerlas de un archivo, dejarlas todas en 64x64 (las antiguas de 64x32 y las de más resolución también valen), saber si son de brazos
// finos y traer la de un jugador por su nombre (de los servidores de Minecraft, como hacen las cabezas de jugador)
final class SkinFiles {
    // Un archivo más grande que esto no es una skin
    private static final long MAX_FILE = 4L * 1024 * 1024;

    private SkinFiles() {
    }

    static final class BadSkin extends Exception {
        BadSkin(String key) {
            super(key);
        }
    }

    // De un archivo a los bytes de una skin lista. BadSkin lleva la clave del texto que explica qué pasa
    static byte[] read(Path file) throws BadSkin {
        try {
            if (Files.size(file) > MAX_FILE) {
                throw new BadSkin("not_skin");
            }
            return convert(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new BadSkin("not_image");
        }
    }

    static byte[] convert(byte[] data) throws BadSkin {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(data))) {
            int w = image.getWidth();
            int h = image.getHeight();
            if (w < 64 || w % 64 != 0 || w > 2048 || h != w && h * 2 != w) {
                throw new BadSkin("not_skin");
            }
            int step = w / 64;
            try (NativeImage out = new NativeImage(64, 64, true)) {
                for (int y = 0; y < h / step; y++) {
                    for (int x = 0; x < 64; x++) {
                        out.setPixelRGBA(x, y, image.getPixelRGBA(x * step + step / 2, y * step + step / 2));
                    }
                }
                if (h * 2 == w) {
                    oldLimbs(out);
                }
                solidBase(out);
                byte[] png = out.asByteArray();
                if (!Look.isSkinPng(png)) {
                    throw new BadSkin("too_big");
                }
                return png;
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new BadSkin("not_image");
        }
    }

    // Las skins antiguas (64x32) solo traen un brazo y una pierna: los otros dos son los mismos en espejo
    private static void oldLimbs(NativeImage image) {
        int[][] copies = { { 4, 16, 16, 32, 4, 4 }, { 8, 16, 16, 32, 4, 4 }, { 0, 20, 24, 32, 4, 12 }, { 4, 20, 16, 32, 4, 12 }, { 8, 20, 8, 32, 4, 12 },
                { 12, 20, 16, 32, 4, 12 }, { 44, 16, -8, 32, 4, 4 }, { 48, 16, -8, 32, 4, 4 }, { 40, 20, 0, 32, 4, 12 }, { 44, 20, -8, 32, 4, 12 },
                { 48, 20, -16, 32, 4, 12 }, { 52, 20, -8, 32, 4, 12 } };
        for (int[] c : copies) {
            for (int y = 0; y < c[5]; y++) {
                for (int x = 0; x < c[4]; x++) {
                    image.setPixelRGBA(c[0] + c[2] + c[4] - 1 - x, c[1] + c[3] + y, image.getPixelRGBA(c[0] + x, c[1] + y));
                }
            }
        }
    }

    // La capa de dentro no puede tener transparencias (como hace Minecraft: si no, se vería a través del cuerpo)
    static void solidBase(NativeImage image) {
        int[][] base = { { 0, 0, 32, 16 }, { 0, 16, 64, 32 }, { 16, 48, 48, 64 } };
        for (int[] b : base) {
            for (int y = b[1]; y < b[3]; y++) {
                for (int x = b[0]; x < b[2]; x++) {
                    image.setPixelRGBA(x, y, image.getPixelRGBA(x, y) | 0xFF000000);
                }
            }
        }
    }

    // ¿Brazos finos? En esas skins la última columna del brazo (que no se usa) está vacía
    static boolean looksSlim(byte[] original) {
        try (NativeImage image = NativeImage.read(new ByteArrayInputStream(original))) {
            int step = Math.max(1, image.getWidth() / 64);
            if (image.getHeight() != image.getWidth()) {
                return false;
            }
            for (int y = 20; y < 32; y++) {
                if ((image.getPixelRGBA(54 * step, y * step) >>> 24) != 0) {
                    return false;
                }
            }
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }

    // La skin de un jugador por su nombre
    record Found(String name, byte[] skin, boolean slim) {
    }

    static CompletableFuture<Found> ofPlayer(String name) {
        return SkullBlockEntity.fetchGameProfile(name).thenCompose(profile -> {
            if (profile.isEmpty()) {
                return CompletableFuture.failedFuture(new BadSkin("no_player"));
            }
            return Minecraft.getInstance().getSkinManager().getOrLoad(profile.get()).thenApplyAsync(skin -> {
                try {
                    return new Found(profile.get().getName(), convert(download(skin.textureUrl())), skin.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM);
                } catch (BadSkin e) {
                    throw new java.util.concurrent.CompletionException(e);
                }
            }, Util.ioPool());
        });
    }

    // (solo del sitio donde Minecraft guarda las skins)
    private static byte[] download(String url) throws BadSkin {
        if (url == null) {
            throw new BadSkin("no_player");
        }
        try {
            URI uri = URI.create(url.replaceFirst("^http:", "https:"));
            if (!"textures.minecraft.net".equals(uri.getHost())) {
                throw new BadSkin("no_player");
            }
            HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            try (var in = connection.getInputStream()) {
                return in.readNBytes((int) MAX_FILE);
            } finally {
                connection.disconnect();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new BadSkin("no_internet");
        }
    }
}
