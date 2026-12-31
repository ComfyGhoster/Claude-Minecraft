package com.comfyghoster.comfysreload.reload;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.comfyghoster.comfysreload.mixin.SpriteContentsAccessor;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

// CAMBIAR LA TEXTURA DE UN SPRITE DENTRO DE SU ATLAS, sin rehacer el atlas. El atlas es una imagen enorme en la gráfica con todos
// los sprites colocados; si la textura nueva mide lo mismo y tiene los mismos fotogramas, cabe exactamente en el mismo hueco: se
// pinta encima y todo lo que ya usaba ese hueco (modelos horneados, terreno de Sodium, Continuity, EMF...) sigue siendo válido.
// Se hace en dos pasos: prepare() carga y comprueba la imagen nueva (sin tocar nada del juego: si algo no cuadra, se descarta) y
// apply() la pone en su sitio y la sube a la gráfica
final class TextureSwap {
    final TextureAtlas atlas;
    final TextureAtlasSprite sprite;
    final ResourceLocation file;
    private SpriteContents fresh;

    private TextureSwap(TextureAtlas atlas, TextureAtlasSprite sprite, ResourceLocation file) {
        this.atlas = atlas;
        this.sprite = sprite;
        this.file = file;
    }

    // Carga la textura nueva (como lo hace Minecraft: con su .mcmeta y pasando por los mixins de otros mods, p.ej. Sodium rellena el
    // color de los píxeles transparentes) y comprueba que encaja. Puede ejecutarse en otro hilo
    static TextureSwap prepare(TextureAtlas atlas, TextureAtlasSprite sprite, ResourceLocation file, Resource resource) throws NeedsFull {
        SpriteContents old = sprite.contents();
        // Sprites de clases especiales (de mods): no se sabe cómo se cargan
        if (old.getClass() != SpriteContents.class) {
            throw new NeedsFull("comfysreload.full.special_texture", file);
        }
        TextureSwap swap = new TextureSwap(atlas, sprite, file);
        SpriteContents fresh = SpriteResourceLoader.create(SpriteLoader.DEFAULT_METADATA_SECTIONS).loadSprite(old.name(), resource);
        if (fresh == null) {
            throw new NeedsFull("comfysreload.full.error", file);
        }
        swap.fresh = fresh;
        try {
            NativeImage oldImage = old.getOriginalImage();
            NativeImage newImage = fresh.getOriginalImage();
            // Mismo tamaño (de la imagen entera y de cada fotograma)
            if (oldImage.getWidth() != newImage.getWidth() || oldImage.getHeight() != newImage.getHeight() || old.width() != fresh.width()
                    || old.height() != fresh.height()) {
                throw new NeedsFull("comfysreload.full.size", file);
            }
            // Misma animación (fotogramas, tiempos, interpolación)
            if (!sameAnimation(old, fresh, newImage.getWidth(), newImage.getHeight())) {
                throw new NeedsFull("comfysreload.full.animation", file);
            }
            // Misma transparencia: los objetos "planos" en 3D se hornean con la silueta de su textura (los bordes del objeto en la
            // mano), así que en los de item/ la silueta tiene que ser idéntica; en los demás, el mismo "tipo" (opaco / con huecos /
            // semitransparente), que es lo que usan Minecraft y Sodium para elegir cómo se dibuja cada cara
            boolean item = old.name().getPath().startsWith("item/");
            if (!sameTransparency(oldImage, newImage, item)) {
                throw new NeedsFull("comfysreload.full.transparency", file);
            }
            // Los mipmaps (versiones más pequeñas para ver de lejos), al mismo nivel que el atlas
            int mipLevel = old.byMipLevel.length - 1;
            if (mipLevel > 0) {
                fresh.increaseMipLevel(mipLevel);
            }
            if (fresh.byMipLevel.length != old.byMipLevel.length) {
                throw new NeedsFull("comfysreload.full.size", file);
            }
        } catch (NeedsFull | RuntimeException e) {
            swap.discard();
            throw e;
        }
        return swap;
    }

    // Pone la imagen nueva en el sprite (cerrando la vieja) y la sube a su hueco del atlas. Hilo de dibujo
    void apply() {
        SpriteContents old = sprite.contents();
        Map<NativeImage, Boolean> toClose = new IdentityHashMap<>();
        for (NativeImage image : old.byMipLevel) {
            toClose.put(image, Boolean.TRUE);
        }
        toClose.put(old.getOriginalImage(), Boolean.TRUE);
        old.byMipLevel = fresh.byMipLevel;
        ((SpriteContentsAccessor) old).comfysreload$setOriginalImage(fresh.byMipLevel[0]);
        // (las imágenes ahora son del sprite viejo: el nuevo se olvida sin cerrarlo)
        fresh = null;
        for (NativeImage image : toClose.keySet()) {
            image.close();
        }
        // Las animadas siguen animándose solas: en cada tic suben el fotograma que toca desde byMipLevel, que ya es el nuevo
        atlas.bind();
        sprite.uploadFirstFrame();
    }

    void discard() {
        if (fresh != null) {
            fresh.close();
            fresh = null;
        }
    }

    private static boolean sameAnimation(SpriteContents old, SpriteContents fresh, int width, int height) {
        AnimationMetadataSection a = old.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
        AnimationMetadataSection b = fresh.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
        if (a.getDefaultFrameTime() != b.getDefaultFrameTime() || a.isInterpolatedFrames() != b.isInterpolatedFrames()
                || !Objects.equals(a.calculateFrameSize(width, height), b.calculateFrameSize(width, height))) {
            return false;
        }
        return frames(a).equals(frames(b));
    }

    private static List<Long> frames(AnimationMetadataSection section) {
        List<Long> list = new ArrayList<>();
        section.forEachFrame((index, time) -> list.add(((long) index << 32) | (time & 0xFFFFFFFFL)));
        return list;
    }

    private static boolean sameTransparency(NativeImage a, NativeImage b, boolean exactMask) {
        boolean aHoles = false;
        boolean aTranslucent = false;
        boolean bHoles = false;
        boolean bTranslucent = false;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                int alphaA = (a.getPixelRGBA(x, y) >>> 24) & 0xFF;
                int alphaB = (b.getPixelRGBA(x, y) >>> 24) & 0xFF;
                if (exactMask && (alphaA == 0) != (alphaB == 0)) {
                    return false;
                }
                aHoles |= alphaA == 0;
                bHoles |= alphaB == 0;
                aTranslucent |= alphaA > 0 && alphaA < 255;
                bTranslucent |= alphaB > 0 && alphaB < 255;
            }
        }
        return aHoles == bHoles && aTranslucent == bTranslucent;
    }
}
