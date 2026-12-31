package com.comfyghoster.comfystales.client;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Face;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

// LAS CARAS DE MINECRAFT (Steve, Alex, Ari...): a quien elige una se le cambia la CABEZA de su skin por la de ese personaje. Se monta una
// skin nueva al vuelo: la suya, con las 16 filas de arriba (la cabeza y su segunda capa) copiadas de la textura del propio juego, así que
// también valen los paquetes de recursos y no hay ninguna imagen de Mojang en el mod. AbstractClientPlayerMixin la da como "la skin" del
// jugador: así sale igual en todas partes (el mundo, los demás jugadores, los retratos, las orejas, el pelo de la skin, el tono del cuerpo...)
public final class FaceSkins {
    private record Key(PlayerSkin skin, int preset, int tone) {
    }

    private static final class Entry {
        PlayerSkin skin;
        ResourceLocation location;
        boolean complete;
        long retryAt;
    }

    private static final long RETRY_MS = 1000L;
    private static final Map<Key, Entry> CACHE = new HashMap<>();
    private static int counter;
    // Mientras se pregunta por la skin de verdad (raw)
    private static boolean raw;

    private FaceSkins() {
    }

    // La skin con la que se dibuja a este jugador (la llama el mixin, con la suya de verdad)
    public static PlayerSkin of(AbstractClientPlayer player, PlayerSkin skin) {
        if (raw) {
            return skin;
        }
        int preset = ClientFaces.of(player).preset();
        if (preset == 0) {
            return skin;
        }
        Appearance look = ClientAppearance.of(player);
        return with(skin, preset, look == null ? -1 : look.skinRgb());
    }

    // Su skin de verdad, sin la cara elegida
    static PlayerSkin raw(AbstractClientPlayer player) {
        raw = true;
        try {
            return player.getSkin();
        } finally {
            raw = false;
        }
    }

    // La textura del juego de esa cara (1 = la primera de Face.MINECRAFT), con el modelo de brazos de su skin
    private static ResourceLocation source(int preset, PlayerSkin.Model model) {
        return ResourceLocation.withDefaultNamespace("textures/entity/player/" + (model == PlayerSkin.Model.SLIM ? "slim/" : "wide/")
                + Face.MINECRAFT[preset - 1] + ".png");
    }

    // Esta skin con la cabeza de esa cara. tone: el tono de piel elegido a mano, que toma también la cara (-1 = el de la cara, sin tocar)
    static PlayerSkin with(PlayerSkin skin, int preset, int tone) {
        if (preset <= 0 || preset > Face.MINECRAFT.length) {
            return skin;
        }
        Key key = new Key(skin, preset, tone);
        Entry entry = CACHE.get(key);
        long now = System.currentTimeMillis();
        if (entry != null && (entry.complete || now < entry.retryAt)) {
            return entry.skin;
        }
        // (las texturas solo se pueden crear en el hilo de dibujo)
        if (!RenderSystem.isOnRenderThread()) {
            return entry != null ? entry.skin : skin;
        }
        if (entry == null) {
            entry = new Entry();
            CACHE.put(key, entry);
        }
        entry.retryAt = now + RETRY_MS;
        ResourceLocation source = source(preset, skin.model());
        ResourceLocation texture = skin.texture();
        try (NativeImage head = read(source); NativeImage own = download(skin.texture())) {
            if (head != null) {
                // (si su skin aún no está cargada, mientras tanto entera la de esa cara)
                NativeImage image = compose(own != null ? own : head, head);
                if (tone >= 0) {
                    recolor(image, tone);
                }
                if (entry.location == null) {
                    entry.location = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "face_skin/" + (counter++));
                }
                // (registrar otra vez el mismo nombre suelta la anterior)
                Minecraft.getInstance().getTextureManager().register(entry.location, new DynamicTexture(image));
                texture = entry.location;
                entry.complete = own != null;
            }
        } catch (RuntimeException e) {
            ComfysTales.LOGGER.warn("No se pudo preparar la cara {}", source, e);
            entry.complete = true;
        }
        entry.skin = new PlayerSkin(texture, skin.textureUrl(), skin.capeTexture(), skin.elytraTexture(), skin.model(), skin.secure());
        return entry.skin;
    }

    // ¿Es una cara de Minecraft (elegida, o porque esa es su skin)? Se sabe cómo es su pelo: ver NakedSkins.hairMask
    static boolean isMinecraft(ResourceLocation texture) {
        return texture.getNamespace().equals(ComfysTales.MODID) ? texture.getPath().startsWith("face_skin/")
                : texture.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) && texture.getPath().startsWith("textures/entity/player/");
    }

    // Suelta las montadas (al salir del mundo, al cerrar la creación de personaje y al recargar los recursos). Vuelven a hacerse solas
    static void clear() {
        for (Entry entry : CACHE.values()) {
            if (entry.location != null) {
                Minecraft.getInstance().getTextureManager().release(entry.location);
            }
        }
        CACHE.clear();
    }

    // ================================================================ las imágenes
    private static NativeImage read(ResourceLocation location) {
        var resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream in = resource.get().open()) {
            NativeImage image = NativeImage.read(in);
            if (image.getWidth() < 64 || image.getWidth() != image.getHeight()) {
                image.close();
                return null;
            }
            return image;
        } catch (java.io.IOException e) {
            ComfysTales.LOGGER.warn("No se pudo leer {}", location, e);
            return null;
        }
    }

    // La skin de un jugador, de la memoria de vídeo (null si aún no está cargada)
    private static NativeImage download(ResourceLocation location) {
        RenderSystem.bindTexture(Minecraft.getInstance().getTextureManager().getTexture(location).getId());
        int width = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (width < 64 || width != height) {
            return null;
        }
        NativeImage image = new NativeImage(width, height, false);
        image.downloadTexture(0, false);
        return image;
    }

    // (si una de las dos tiene más detalle, el resultado también)
    private static NativeImage compose(NativeImage body, NativeImage head) {
        int size = Math.max(body.getWidth(), head.getWidth());
        NativeImage image = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            NativeImage from = y < size / 4 ? head : body;
            for (int x = 0; x < size; x++) {
                image.setPixelRGBA(x, y, from.getPixelRGBA(x * from.getWidth() / size, y * from.getWidth() / size));
            }
        }
        return image;
    }

    // La piel de la cabeza, al tono elegido: los píxeles que son la piel de esa cara (y sus labios y mejillas), pero no el pelo, los ojos ni los
    // adornos. Cada uno conserva lo que se diferenciaba del tono (más claro, más oscuro, más rojo), sin exagerarlo al pasar de una piel oscura a
    // una clara
    private static void recolor(NativeImage image, int rgb) {
        Integer sampled = NakedSkins.toneIn(image);
        if (sampled == null) {
            return;
        }
        int[] from = { sampled >> 16 & 0xFF, sampled >> 8 & 0xFF, sampled & 0xFF };
        int[] to = { rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF };
        float sum = Math.max(1, from[0] + from[1] + from[2]);
        float contrast = Math.max(0.35f, Math.min(1.0f, sum / Math.max(1, to[0] + to[1] + to[2])));
        int scale = image.getWidth() / 64;
        // Los colores de su pelo: los de lo alto de la cabeza
        int[] hair = new int[64];
        for (int i = 0; i < 64; i++) {
            hair[i] = image.getPixelRGBA((8 + i % 8) * scale + scale / 2, i / 8 * scale + scale / 2);
        }
        int[] c = new int[3];
        for (int y = 0; y < image.getHeight() / 4; y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int p = image.getPixelRGBA(x, y);
                if ((p >>> 24) == 0) {
                    continue;
                }
                c[0] = p & 0xFF;
                c[1] = p >> 8 & 0xFF;
                c[2] = p >> 16 & 0xFF;
                // (en la cara: los ojos, en la quinta fila; los labios, en medio de la séptima)
                int fx = x / scale - 8;
                int fy = y / scale - 8;
                boolean front = fx >= 0 && fx < 8 && fy >= 0;
                if (front && fy == 4 && (fx == 1 || fx == 2 || fx == 5 || fx == 6)) {
                    continue;
                }
                if (!(front && fy == 6 && (fx == 3 || fx == 4)) && !skin(c, from, sum, hair)) {
                    continue;
                }
                int out = p & 0xFF000000;
                for (int i = 0; i < 3; i++) {
                    float ratio = 1.0f + (Math.max(0.4f, c[i] / (float) Math.max(1, from[i])) - 1.0f) * contrast;
                    out |= clamp(to[i] * Math.min(1.15f, ratio)) << (i * 8);
                }
                image.setPixelRGBA(x, y, out);
            }
        }
    }

    // ¿Es piel? Del mismo color que el tono de esa cara, más clara o más oscura, y no del color de su pelo (salvo que sea casi el tono)
    private static boolean skin(int[] c, int[] tone, float sum, int[] hair) {
        float k = (c[0] + c[1] + c[2]) / sum;
        if (k < 0.5f || k > 1.4f
                || Math.abs(c[0] - k * tone[0]) + Math.abs(c[1] - k * tone[1]) + Math.abs(c[2] - k * tone[2]) > Math.max(16.0f, sum * 0.13f)) {
            return false;
        }
        int distance = Math.abs(c[0] - tone[0]) + Math.abs(c[1] - tone[1]) + Math.abs(c[2] - tone[2]);
        if (distance < 40) {
            return true;
        }
        for (int h : hair) {
            if (Math.abs(c[0] - (h & 0xFF)) + Math.abs(c[1] - (h >> 8 & 0xFF)) + Math.abs(c[2] - (h >> 16 & 0xFF)) < 40) {
                return false;
            }
        }
        return true;
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}
