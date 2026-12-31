package com.comfyghoster.comfysreload.reload;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

// QUÉ SPRITE DE QUÉ ATLAS sale de cada archivo de textura. Los atlas (bloques, partículas, interfaz, cuadros...) se describen en
// assets/<espacio>/atlases/<nombre>.json con "fuentes":
// - "directory": toda una carpeta (p.ej. textures/block → sprites "block/...", o textures/gui/sprites → sprites sin prefijo)
// - "single": un archivo suelto
// - otras ("paletted_permutations" de los adornos de armadura, "unstitch", las de mods...): GENERAN sprites a partir de texturas, así
//   que si cambia una de esas texturas no basta con cambiar un sprite: se guarda el texto de esas fuentes para saber si la mencionan
final class AtlasIndex {
    private record Directory(String atlas, String source, String prefix) {
    }

    private record Single(String atlas, ResourceLocation file, ResourceLocation sprite) {
    }

    record Usage(TextureAtlas atlas, TextureAtlasSprite sprite) {
    }

    private final List<Directory> directories = new ArrayList<>();
    private final List<Single> singles = new ArrayList<>();
    private final StringBuilder generators = new StringBuilder();
    private final Map<ResourceLocation, AbstractTexture> textures;

    AtlasIndex(ResourceManager manager, Map<ResourceLocation, AbstractTexture> textures) throws Exception {
        this.textures = textures;
        for (Map.Entry<ResourceLocation, List<Resource>> entry : manager.listResourceStacks("atlases", loc -> loc.getPath().endsWith(".json")).entrySet()) {
            String atlas = entry.getKey().getNamespace() + ":" + entry.getKey().getPath().substring("atlases/".length(),
                    entry.getKey().getPath().length() - ".json".length());
            for (Resource resource : entry.getValue()) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    if (!json.has("sources")) {
                        continue;
                    }
                    for (JsonElement element : json.getAsJsonArray("sources")) {
                        readSource(atlas, element.getAsJsonObject());
                    }
                }
            }
        }
    }

    private void readSource(String atlas, JsonObject source) {
        String type = source.has("type") ? source.get("type").getAsString() : "";
        if (type.startsWith("minecraft:")) {
            type = type.substring("minecraft:".length());
        }
        switch (type) {
            case "directory" -> directories.add(new Directory(atlas, source.get("source").getAsString(), source.get("prefix").getAsString()));
            case "single" -> {
                ResourceLocation file = ResourceLocation.parse(source.get("resource").getAsString());
                ResourceLocation sprite = source.has("sprite") ? ResourceLocation.parse(source.get("sprite").getAsString()) : file;
                singles.add(new Single(atlas, file, sprite));
            }
            default -> generators.append(source).append('\n');
        }
    }

    // La textura (espacio:textures/X.png) se usa para GENERAR otros sprites (adornos de armadura, recortes...)
    boolean usedByGenerator(ResourceLocation texture) {
        String id = textureId(texture);
        if (id == null) {
            return false;
        }
        String text = generators.toString();
        return text.contains("\"" + id + "\"") || text.contains("\"" + texture.getNamespace() + ":" + id + "\"")
                || text.contains(texture.getPath());
    }

    // ¿Alguna fuente de atlas incluye esta textura? (aunque luego no se encuentre el sprite: p.ej. lo quitó un filtro)
    boolean coveredByAtlas(ResourceLocation texture) {
        String id = textureId(texture);
        if (id == null) {
            return false;
        }
        for (Directory dir : directories) {
            if (id.startsWith(dir.source() + "/")) {
                return true;
            }
        }
        for (Single single : singles) {
            if (single.file().getNamespace().equals(texture.getNamespace()) && single.file().getPath().equals(id)) {
                return true;
            }
        }
        return false;
    }

    // Los sprites ya cargados que salen de esta textura
    List<Usage> usages(ResourceLocation texture) {
        List<Usage> out = new ArrayList<>();
        String id = textureId(texture);
        if (id == null) {
            return out;
        }
        for (Directory dir : directories) {
            if (id.startsWith(dir.source() + "/")) {
                ResourceLocation sprite = ResourceLocation.fromNamespaceAndPath(texture.getNamespace(),
                        dir.prefix() + id.substring(dir.source().length() + 1));
                find(dir.atlas(), sprite, out);
            }
        }
        for (Single single : singles) {
            if (single.file().getNamespace().equals(texture.getNamespace()) && single.file().getPath().equals(id)) {
                find(single.atlas(), single.sprite(), out);
            }
        }
        return out;
    }

    // Se busca primero el atlas "de su nombre" (atlases/blocks.json → textures/atlas/blocks.png); si no existe con ese nombre (atlas
    // de mods registrados de otra forma), en todos los atlas cargados
    private void find(String atlasName, ResourceLocation sprite, List<Usage> out) {
        ResourceLocation atlasJson = ResourceLocation.parse(atlasName);
        AbstractTexture named = textures.get(atlasJson.withPath("textures/atlas/" + atlasJson.getPath() + ".png"));
        if (named instanceof TextureAtlas atlas) {
            add(atlas, sprite, out);
            return;
        }
        for (AbstractTexture texture : textures.values()) {
            if (texture instanceof TextureAtlas atlas) {
                add(atlas, sprite, out);
            }
        }
    }

    private static void add(TextureAtlas atlas, ResourceLocation sprite, List<Usage> out) {
        TextureAtlasSprite found = atlas.getTextures().get(sprite);
        if (found != null) {
            for (Usage usage : out) {
                if (usage.sprite() == found) {
                    return;
                }
            }
            out.add(new Usage(atlas, found));
        }
    }

    // espacio:textures/block/stone.png → "block/stone"
    private static String textureId(ResourceLocation texture) {
        String path = texture.getPath();
        if (!path.startsWith("textures/") || !path.endsWith(".png")) {
            return null;
        }
        return path.substring("textures/".length(), path.length() - ".png".length());
    }
}
