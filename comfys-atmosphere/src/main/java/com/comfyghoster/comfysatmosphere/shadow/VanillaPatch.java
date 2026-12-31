package com.comfyghoster.comfysatmosphere.shadow;

import java.io.IOException;
import java.util.List;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.mojang.blaze3d.shaders.Program;

// El parche de los shaders de las ENTIDADES de Minecraft (mobs, jugadores, armaduras, objetos tirados, cofres, carteles...): que reciban
// las sombras. Solo se toca su VERTEX shader: la luz de cada vértice (lo que lee del mapa de luz) se multiplica por la sombra en ese
// vértice. Así no hace falta pasar nada nuevo al fragment shader, y nunca puede fallar al unirse con el fragment shader de otro mod.
// La expresión de la luz no se borra: queda envuelta, "(texelFetch(...) * ca_entityFactor(UV2))", para que otros mods que la busquen la
// sigan encontrando
public final class VanillaPatch {
    private static final String LIGHT = "texelFetch(Sampler2, UV2 / 16, 0)";
    private static int patched;

    private VanillaPatch() {
    }

    public static List<String> patch(Program.Type type, String name, List<String> source) {
        if (type != Program.Type.VERTEX) {
            return source;
        }
        String text = String.join("", source);
        if (!text.contains(LIGHT) || !text.contains("in vec3 Position;") || !text.contains("in vec3 Normal;") || !text.contains("void main()")
                || text.contains("ca_entityFactor")) {
            return source;
        }
        try {
            String code = SodiumPatch.snippet("shadow_common") + SodiumPatch.snippet("entity_vertex");
            int at = text.indexOf("void main()");
            String out = text.substring(0, at) + code + "\n" + text.substring(at);
            out = out.replace(LIGHT, "(" + LIGHT + " * ca_entityFactor(UV2))");
            patched++;
            ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: shadows added to shader {} ({} in total)", name, patched);
            return List.of(out);
        } catch (IOException e) {
            ComfysAtmosphere.LOGGER.error("Comfy's Atmosphere: could not read the shader snippets", e);
            return source;
        }
    }

    // Para las pruebas
    static int patched() {
        return patched;
    }
}
