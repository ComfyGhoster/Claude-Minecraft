package com.comfyghoster.comfysatmosphere.shadow;

import java.nio.FloatBuffer;

import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

import com.comfyghoster.comfysatmosphere.Config;
import com.mojang.blaze3d.platform.GlStateManager;

// Los "uniforms" de las sombras: los valores que se le pasan desde Java a un shader parcheado (el del terreno de Sodium o los de las
// entidades de Minecraft) justo cuando se va a usar. Se buscan por su nombre en cada programa (Locations)
public final class ShadowUniforms {
    // La unidad de textura del mapa de sombras del terreno (Sodium usa la 0 y la 1, Minecraft de la 0 a la 2)
    private static final int UNIT = 5;
    // Margen de profundidad del terreno: unas centésimas de bloque (la profundidad del mapa va de 0 a 1 en 2 x 192 bloques)
    private static final float BIAS = 0.06f / (2.0f * ShadowMap.DEPTH);
    // ... y el del mapa de las entidades (más: las entidades no son cubos y se harían sombra a sí mismas)
    private static final float ENTITY_BIAS = 0.1f / 128.0f;

    // Dónde está cada uniform en un programa (-1 = no lo tiene)
    public static final class Locations {
        final int shadow;
        final int shadowMap;
        final int entityMap;
        final int shadowMatrix;
        final int entityMatrix;
        final int offset;
        final int lightDir;
        final int entityShadow;
        final int litTint;
        final int shadeTint;

        private Locations(int program) {
            shadow = GL20.glGetUniformLocation(program, "ca_Shadow");
            shadowMap = GL20.glGetUniformLocation(program, "ca_ShadowMap");
            entityMap = GL20.glGetUniformLocation(program, "ca_EntityMap");
            shadowMatrix = GL20.glGetUniformLocation(program, "ca_ShadowMatrix");
            entityMatrix = GL20.glGetUniformLocation(program, "ca_EntityMatrix");
            offset = GL20.glGetUniformLocation(program, "ca_ShadowOffset");
            lightDir = GL20.glGetUniformLocation(program, "ca_LightDir");
            entityShadow = GL20.glGetUniformLocation(program, "ca_EntityShadow");
            litTint = GL20.glGetUniformLocation(program, "ca_LitTint");
            shadeTint = GL20.glGetUniformLocation(program, "ca_ShadeTint");
        }

        // null si el programa no es de los parcheados
        public static Locations of(int program) {
            if (program == 0 || GL20.glGetUniformLocation(program, "ca_Shadow") < 0) {
                return null;
            }
            return new Locations(program);
        }
    }

    // Solo para pruebas (DevTests): pinta las entidades con lo que dicen los mapas (ver ca_debug)
    public static boolean debug;

    private ShadowUniforms() {
    }

    // Con el programa ya en uso. Fuera del mundo o mientras se dibuja un mapa de sombras, las sombras quedan apagadas (x = 0)
    public static void upload(Locations at) {
        if (at == null) {
            return;
        }
        // Cada sampler, siempre en su propia unidad (aunque las sombras estén apagadas): si dos samplers de distinto tipo apuntan a la
        // misma unidad (por defecto todos a la 0, la de la textura de los bloques), algunas tarjetas no dibujan nada
        GL20.glUniform1i(at.shadowMap, UNIT);
        GL20.glUniform1i(at.entityMap, EntityShadows.UNIT);
        if (!ShadowMap.ready || !ShadowMap.inLevel || EntityShadows.isRendering()) {
            GL20.glUniform4f(at.shadow, 0.0f, 0.0f, 0.0f, 0.0f);
            return;
        }
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GlStateManager._bindTexture(ShadowMap.texture());
        boolean entities = EntityShadows.ready && at.entityMap >= 0;
        if (entities) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + EntityShadows.UNIT);
            GlStateManager._bindTexture(EntityShadows.texture());
        }
        GlStateManager._activeTexture(active);

        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer matrix = stack.mallocFloat(16);
            ShadowMap.matrix.get(matrix);
            GL20.glUniformMatrix4fv(at.shadowMatrix, false, matrix);
            if (entities) {
                EntityShadows.matrix.get(matrix);
                GL20.glUniformMatrix4fv(at.entityMatrix, false, matrix);
            }
        }
        GL20.glUniform3f(at.offset, (float) (ShadowMap.cameraX - ShadowMap.originX), (float) (ShadowMap.cameraY - ShadowMap.originY),
                (float) (ShadowMap.cameraZ - ShadowMap.originZ));
        GL20.glUniform3f(at.lightDir, ShadowMap.drawnDir.x, ShadowMap.drawnDir.y, ShadowMap.drawnDir.z);
        // Si la sombra es 0 (de noche sin sombras de luna) se manda un poquito para que sigan los colores de la luz
        GL20.glUniform4f(at.shadow, Math.max(Sun.strength, 1.0e-4f), ShadowMap.radius, Config.PIXELATED_SHADOWS.get() ? 1.0f : 0.0f, BIAS);
        GL20.glUniform4f(at.entityShadow, entities ? 1.0f : 0.0f, EntityShadows.RADIUS, ENTITY_BIAS, debug ? 1.0f : 0.0f);
        GL20.glUniform3f(at.litTint, Sun.litTint.x, Sun.litTint.y, Sun.litTint.z);
        GL20.glUniform3f(at.shadeTint, Sun.shadeTint.x, Sun.shadeTint.y, Sun.shadeTint.z);
    }
}
