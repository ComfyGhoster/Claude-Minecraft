package com.comfyghoster.comfysconnected;

import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;

import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

// LA FUENTE DE TEXTURAS: Minecraft la llama al montar el atlas de bloques (la gran imagen con todas las texturas de bloques). Mira todas las
// texturas de assets/<mod>/textures/block de todos los mods y packs; a las que tienen marco les añade sus 4 versiones sin él
// (comfysconnected:gen/<mod>/<textura>_<versión>). Las animadas (agua, lava, portales: tienen un .mcmeta) se saltan
public final class ConnectedSpriteSource implements SpriteSource {
    public static final ConnectedSpriteSource INSTANCE = new ConnectedSpriteSource();
    public static final MapCodec<ConnectedSpriteSource> CODEC = MapCodec.unit(INSTANCE);
    public static SpriteSourceType TYPE;

    // Las texturas que tienen marco (las que se pueden conectar) y su marco. Se rellena en cada recarga de recursos
    public static final Map<ResourceLocation, FrameAnalyzer.Frame> FRAMED = new ConcurrentHashMap<>();

    private ConnectedSpriteSource() {
    }

    public static ResourceLocation variantId(ResourceLocation sprite, int variant) {
        return ComfysConnected.id("gen/" + sprite.getNamespace() + "/" + sprite.getPath() + "_" + FrameAnalyzer.SUFFIXES[variant]);
    }

    @Override
    public void run(ResourceManager manager, SpriteSource.Output output) {
        FRAMED.clear();
        long start = System.nanoTime();
        Map<ResourceLocation, Resource> files = manager.listResources("textures/block", file -> file.getPath().endsWith(".png"));
        AtomicInteger looked = new AtomicInteger();
        // (en paralelo: con cientos de mods hay miles de texturas)
        files.entrySet().parallelStream().forEach(entry -> {
            ResourceLocation file = entry.getKey();
            if (manager.getResource(file.withSuffix(".mcmeta")).isPresent()) {
                return;
            }
            looked.incrementAndGet();
            try (InputStream in = entry.getValue().open(); NativeImage image = NativeImage.read(in)) {
                FrameAnalyzer.Frame frame = FrameAnalyzer.detect(image);
                if (frame == null) {
                    return;
                }
                ResourceLocation sprite = TEXTURE_ID_CONVERTER.fileToId(file);
                NativeImage[] variants = FrameAnalyzer.variants(image, frame);
                synchronized (output) {
                    for (int i = 0; i < variants.length; i++) {
                        output.add(variantId(sprite, i), new Generated(variantId(sprite, i), variants[i]));
                    }
                }
                FRAMED.put(sprite, frame);
            } catch (Exception e) {
                // (una textura que no se puede leer: simplemente no se conecta)
            }
        });
        // Los bordes del terreno: la franja de dientes y la manchita de esquina de cada bloque que invade (hierba, arena...)
        for (int i = 0; i < Terrain.SPREADERS.size(); i++) {
            ResourceLocation texture = Terrain.SPREADERS.get(i).texture();
            var resource = manager.getResource(TEXTURE_ID_CONVERTER.idToFile(texture));
            if (resource.isEmpty()) {
                continue;
            }
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                if (image.getWidth() != image.getHeight()) {
                    continue;
                }
                output.add(Terrain.edgeId(i, false), new Generated(Terrain.edgeId(i, false), Terrain.edge(image)));
                output.add(Terrain.edgeId(i, true), new Generated(Terrain.edgeId(i, true), Terrain.corner(image)));
            } catch (Exception e) {
                ComfysConnected.LOGGER.warn("Comfy's Connected: no se pudo leer {}", texture, e);
            }
        }
        ComfysConnected.LOGGER.info("Comfy's Connected: {} texturas de bloque miradas, {} con marco ({} ms)", looked.get(), FRAMED.size(),
                (System.nanoTime() - start) / 1_000_000);
        for (String name : new String[] { "glass", "light_blue_stained_glass", "bookshelf", "stone_bricks", "smooth_stone", "quartz_block_side",
                "oak_planks", "stone", "iron_ore", "glowstone" }) {
            ComfysConnected.LOGGER.info("Comfy's Connected: marco de {}: {}", name, FRAMED.get(ResourceLocation.withDefaultNamespace("block/" + name)));
        }
    }

    @Override
    public SpriteSourceType type() {
        return TYPE;
    }

    // Una textura fabricada aquí: se la da a Minecraft tal cual (si no la usa, se libera)
    private static final class Generated implements SpriteSource.SpriteSupplier {
        private final ResourceLocation id;
        private NativeImage image;

        Generated(ResourceLocation id, NativeImage image) {
            this.id = id;
            this.image = image;
        }

        @Override
        public SpriteContents apply(SpriteResourceLoader loader) {
            NativeImage owned = image;
            image = null;
            return new SpriteContents(id, new FrameSize(owned.getWidth(), owned.getHeight()), owned, ResourceMetadata.EMPTY);
        }

        @Override
        public void discard() {
            if (image != null) {
                image.close();
                image = null;
            }
        }
    }
}
