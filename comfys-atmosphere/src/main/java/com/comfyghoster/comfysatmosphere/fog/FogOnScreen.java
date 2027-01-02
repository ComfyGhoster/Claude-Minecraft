package com.comfyghoster.comfysatmosphere.fog;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

// LA NIEBLA, PARA LOS EFECTOS DE PANTALLA (2026-12-29). La oclusión, las sombras de contacto, la luz de borde, los contornos y el enfoque
// se dibujan cuando el mundo YA tiene la niebla puesta. Si no la tienen en cuenta, pintan motas oscuras y bordes blancos ENCIMA de ella y
// el fondo se ve sucio y borroso. Aquí se apunta dónde empieza y dónde acaba la niebla de este fotograma, y cada shader la usa
// (caFogClear, en atmosphere_common.glsl) para apagar su efecto en lo que la niebla tapa
public final class FogOnScreen {
    private static final float NO_FOG = 1.0e6f;
    private static float start = NO_FOG;
    private static float end = NO_FOG * 2.0f;
    // (solo pruebas: true = como antes del arreglo, para comparar)
    public static boolean ignoreForTests;

    private FogOnScreen() {
    }

    // Mientras se dibuja el mundo: al terminar, Minecraft ya ha quitado la niebla
    public static void capture() {
        start = RenderSystem.getShaderFogStart();
        end = RenderSystem.getShaderFogEnd();
        if (!(end > start) || end > NO_FOG) {
            start = NO_FOG;
            end = NO_FOG * 2.0f;
        }
    }

    // CEGUERA y OSCURIDAD: cuánto se ve de lo que dibujamos sin niebla (nubes, estelas de viento, humo). 1 = normal, 0 = nada. Al pasarse el
    // efecto, su niebla se aleja y esto vuelve poco a poco. Se llama después de capture()
    public static float sight(Camera camera) {
        if (!(camera.getEntity() instanceof LivingEntity living) || !living.hasEffect(MobEffects.BLINDNESS) && !living.hasEffect(MobEffects.DARKNESS)) {
            return 1.0f;
        }
        // (la niebla de Ceguera acaba a 5 bloques y la de Oscuridad a 15)
        float far = Math.max(32.0f, Minecraft.getInstance().gameRenderer.getRenderDistance());
        float k = Mth.clamp((end - 16.0f) / (far - 16.0f), 0.0f, 1.0f);
        return k * k;
    }

    // Lo que dibujamos nosotros sin niebla (estelas y polvo del viento, humo): cuánto se ve en un punto (x, y, z desde la cámara). 1 = del todo,
    // 0 = la niebla lo tapa. La misma curva que la niebla de los bloques en Minecraft
    public static float clear(float x, float y, float z) {
        float k = Mth.clamp((Mth.sqrt(x * x + y * y + z * z) - start) / (end - start), 0.0f, 1.0f);
        return 1.0f - k * k * (3.0f - 2.0f * k);
    }

    // x: inicio, y: fin, z y w: 1/P00 y 1/P11 de la cámara (para la distancia real también en las esquinas de la pantalla)
    public static void send(ShaderInstance shader, Matrix4f projection) {
        shader.safeGetUniform("FogRange").set(ignoreForTests ? NO_FOG : start, ignoreForTests ? NO_FOG * 2.0f : end,
                1.0f / projection.m00(), 1.0f / projection.m11());
    }

    public static String stats() {
        return "niebla de " + start + " a " + end;
    }
}
