package com.comfyghoster.comfysatmosphere.shadow;

import java.io.IOException;
import java.io.Reader;
import java.util.Optional;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.GlHelp;
import com.comfyghoster.comfysatmosphere.water.Water;
import com.google.common.io.CharStreams;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

// El parche de los shaders del TERRENO de Sodium (los que dibujan todos los bloques). Dos partes:
// 1) Cuando Sodium lee el código de sus shaders (ShaderLoaderMixin), se le añaden los trozos de
//    assets/comfysatmosphere/shaders/sodium/: el vertex shader pasa la posición y la luz, y el fragment shader multiplica la luz por la sombra
//    (ca_light). Se buscan líneas concretas de su código: si no están (otra versión de Sodium), no se
//    toca nada y las sombras quedan apagadas (el juego sigue igual)
// 2) Cada vez que Sodium prepara su shader para dibujar (DefaultShaderInterfaceMixin), se le pasan el mapa de sombras y sus datos
public final class SodiumPatch {
    private static final String VERTEX = "blocks/block_layer_opaque.vsh";
    private static final String FRAGMENT = "blocks/block_layer_opaque.fsh";
    private static boolean vertexPatched;
    private static boolean fragmentPatched;
    private static boolean warned;
    // Dónde están los uniforms de las sombras en cada programa de Sodium (null = no los tiene)
    private static final Int2ObjectOpenHashMap<ShadowUniforms.Locations> PROGRAMS = new Int2ObjectOpenHashMap<>();

    private SodiumPatch() {
    }

    public static boolean ready() {
        return vertexPatched && fragmentPatched;
    }

    // Devuelve el código cambiado, o null para dejarlo como está
    public static String patch(ResourceLocation name, String source) {
        if (source == null || !"sodium".equals(name.getNamespace())) {
            return null;
        }
        // (Sodium vuelve a cargar sus shaders: lo apuntado de los programas de antes ya no vale)
        GlHelp.forgetLocations();
        PROGRAMS.clear();
        try {
            // Lo nuestro se mete antes de "void main()" y al final de main, sin tocar ninguna línea de Sodium salvo una: otros mods
            // (Shine, Firelight, Colored Light, Chunks Fade In) buscan líneas concretas de este mismo código para meter lo suyo, y así
            // las siguen encontrando
            if (VERTEX.equals(name.getPath())) {
                String out = insertBefore(source, "void main()", snippet("terrain_vertex_out") + snippet("wind_vertex") + snippet("water_swell") + snippet("water_vertex"));
                out = insertBeforeLast(out, "}", snippet("terrain_vertex_main"));
                // El viento: la posición se desplaza justo antes de proyectarla (si no se encuentra la línea, sin viento: lo demás sigue)
                if (out != null) {
                    String moved = insertBefore(out, "    gl_Position = u_ProjectionMatrix", "    position += ca_windOffset(position);\n    position.y += ca_waterSwell(position);");
                    if (moved != null) {
                        out = moved;
                    } else {
                        ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: could not find where to add the wind to the Sodium shader");
                    }
                }
                vertexPatched = out != null;
                if (out != null && !net.neoforged.fml.loading.FMLEnvironment.production) {
                    try {
                        java.nio.file.Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("debug-sodium-vertex.glsl"), out);
                    } catch (java.io.IOException ignored) {
                    }
                }
                if (out == null) {
                    warn("vertex shader");
                }
                return out;
            }
            if (FRAGMENT.equals(name.getPath())) {
                // Solo si el vertex shader también se cambió (el fragment shader lee lo que él le pasa: si no, no se podrían unir)
                if (!vertexPatched) {
                    fragmentPatched = false;
                    return null;
                }
                String out = insertBefore(source, "void main()", snippet("shadow_common") + snippet("terrain_fragment") + snippet("water_swell") + snippet("water"));
                // La luz con las sombras y, después, el agua (la espuma y las cáusticas usan esa misma luz)
                out = replace(out, "color *= v_Color;", "vec4 ca_lit = ca_light(v_Color);\n    color *= ca_lit;\n    color = ca_water(color, ca_lit);");
                fragmentPatched = out != null;
                if (out == null) {
                    warn("fragment shader");
                } else {
                    ComfysAtmosphere.LOGGER.info("Comfy's Atmosphere: shadows added to the Sodium terrain shaders");
                }
                return out;
            }
        } catch (IOException e) {
            ComfysAtmosphere.LOGGER.error("Comfy's Atmosphere: could not read the shader snippets", e);
        }
        return null;
    }

    private static String insertBefore(String source, String anchor, String text) {
        if (source == null) {
            return null;
        }
        int at = source.indexOf(anchor);
        return at < 0 ? null : source.substring(0, at) + text + "\n" + source.substring(at);
    }

    private static String insertBeforeLast(String source, String anchor, String text) {
        if (source == null) {
            return null;
        }
        int at = source.lastIndexOf(anchor);
        return at < 0 ? null : source.substring(0, at) + text + "\n" + source.substring(at);
    }

    private static String replace(String source, String target, String replacement) {
        if (source == null || !source.contains(target)) {
            return null;
        }
        return source.replace(target, replacement);
    }

    static String snippet(String name) throws IOException {
        // (el oleaje lo comparten estos shaders y swell_sides: está con los "include")
        ResourceLocation location = ComfysAtmosphere.id((name.equals("water_swell") ? "shaders/include/" : "shaders/sodium/") + name + ".glsl");
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            throw new IOException("missing " + location);
        }
        try (Reader reader = resource.get().openAsReader()) {
            return CharStreams.toString(reader);
        }
    }

    private static void warn(String what) {
        if (!warned) {
            warned = true;
            ComfysAtmosphere.LOGGER.warn("Comfy's Atmosphere: this Sodium version has a different {}; terrain shadows and water effects stay off", what);
        }
    }

    // Se llama justo después de que Sodium prepare su shader del terreno (ya está en uso): se le pasan los datos de las sombras. Sirve para
    // todos sus shaders (el de bloques sólidos, el de hojas, el del agua...), que tienen los mismos nombres
    public static void applyUniforms() {
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        if (!PROGRAMS.containsKey(program)) {
            PROGRAMS.put(program, ShadowUniforms.Locations.of(program));
        }
        ShadowUniforms.upload(PROGRAMS.get(program));
        Water.upload(program);
        com.comfyghoster.comfysatmosphere.glow.ColoredLight.upload(program);
        com.comfyghoster.comfysatmosphere.glow.DynamicLights.upload(program);
        com.comfyghoster.comfysatmosphere.clouds.CloudShadows.upload(program);
        com.comfyghoster.comfysatmosphere.wind.WindShader.upload(program);
    }
}
