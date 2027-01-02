package com.comfyghoster.comfysatmosphere;

import com.comfyghoster.comfysatmosphere.blur.MotionBlur;
import com.comfyghoster.comfysatmosphere.fire.BurnMarks;
import com.comfyghoster.comfysatmosphere.fire.FireSmoke;
import com.comfyghoster.comfysatmosphere.fire.FireTracker;
import com.comfyghoster.comfysatmosphere.post.CinematicLight;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.comfyghoster.comfysatmosphere.water.Underwater;
import com.comfyghoster.comfysatmosphere.water.Water;

import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

// Los momentos del juego en los que entra Comfy's Atmosphere
final class AtmosphereEvents {
    private AtmosphereEvents() {
    }

    static void init() {
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, GameClock::onFrame);
        // Justo después de dibujar el cielo y antes del terreno: se pone al día el mapa de sombras (si hace falta)
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, event -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                Culling.beginFrame(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera().getPosition());
                ShadowMap.setInLevel(true);
                Water.beginFrame();
                com.comfyghoster.comfysatmosphere.post.OpaqueDepth.beginFrame();
                ShadowMap.frame(event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
                // Las luces dinámicas (la antorcha en la mano...): su luz, calculada antes de que se dibuje el terreno que la lee
                com.comfyghoster.comfysatmosphere.glow.DynamicLights.frame(event.getCamera().getPosition(),
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
                // Ya están todos los bloques (y aún no las entidades ni el agua): encima, las marcas de quemado y las brasas
                BurnMarks.render(event.getModelViewMatrix(), event.getCamera());
                Culling.askSky();
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
                // Los lados de los bloques de agua del oleaje (estilo pixel)
                com.comfyghoster.comfysatmosphere.water.SwellSides.render(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera(), event.getFrustum(),
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                // Las olas que suben a la orilla (encima de la arena, antes que el humo y las estelas)
                com.comfyghoster.comfysatmosphere.water.ShoreWaves.render(event.getModelViewMatrix(), event.getCamera(),
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
                // El color y la distancia de la niebla del agua (para la niebla submarina propia)
                Underwater.captureFog();
                // Y la del aire, para que los efectos de pantalla no pinten encima de ella
                com.comfyghoster.comfysatmosphere.fog.FogOnScreen.capture();
                // Las nubes de vóxeles (donde Minecraft dibuja las suyas): ya están el terreno y el agua, que las tapan donde toca
                com.comfyghoster.comfysatmosphere.clouds.Clouds.render(event.getModelViewMatrix(), event.getProjectionMatrix(),
                        event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
                // El brillo de las fuentes de luz, en su imagen aparte (luego lo difumina el bloom de la luz cinemática)
                com.comfyghoster.comfysatmosphere.glow.Glow.render(event.getModelViewMatrix(), event.getProjectionMatrix(), event.getCamera());
                // Después del agua y de las partículas: el humo de los incendios (transparente, de lo más lejano a lo más cercano)
                FireSmoke.render(event.getModelViewMatrix(), event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
                // Y las estelas de viento y el polvo (también transparentes)
                com.comfyghoster.comfysatmosphere.wind.WindParticles.render(event.getModelViewMatrix(), event.getCamera(),
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                // Ya están los bloques sólidos, las entidades y los cofres, y lo siguiente es el agua: se copia la profundidad de la escena
                // para saber, en cada punto del agua, cuánta agua hay hasta el fondo (la espuma de las orillas)
                Water.copySceneDepth(event.getProjectionMatrix(), event.getModelViewMatrix());
            }
        });
        // Al terminar el mundo: lo que se dibuja después (la mano en primera persona, la interfaz) ya no es el mundo, sin sombras. Y el
        // desenfoque de movimiento, antes de la mano (para que se vea nítida). Con prioridad mínima: se ejecuta el ÚLTIMO, después de
        // lo que otros mods ponen en ese mismo momento (el brillo y los contornos de luz de Shine), para emborronarlo también
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLevelStageEvent.class, event -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                ShadowMap.setInLevel(false);
                // Oclusión ambiental y sombras de contacto (antes de la luz cinemática: el bloom y el color van encima)
                com.comfyghoster.comfysatmosphere.post.DepthEffects.scene(event.getProjectionMatrix(), event.getModelViewMatrix(),
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
                // Bajo el agua: niebla, ondas y rayos de sol. DESPUÉS de la oclusión: así la niebla tapa sus sombras en lo lejano,
                // en vez de dibujarse por encima de ella
                Underwater.apply(event.getProjectionMatrix());
                // La luz cinemática (rayos de sol, bloom, color de cine) y después el desenfoque de movimiento
                CinematicLight.apply(event.getProjectionMatrix(), event.getModelViewMatrix(), event.getCamera(),
                        event.getPartialTick().getGameTimeDeltaPartialTick(false));
                // El desenfoque de profundidad (después del color, antes del de movimiento)
                com.comfyghoster.comfysatmosphere.post.DepthEffects.focus(event.getProjectionMatrix());
                MotionBlur.apply(event.getProjectionMatrix(), event.getModelViewMatrix(), event.getCamera().getPosition());
                // El suavizado de bordes (antialiasing), lo ÚLTIMO sobre la imagen del mundo: después de todo lo anterior (también del
                // color final y del desenfoque de movimiento) y antes de la mano y de la interfaz, que no se suavizan
                com.comfyghoster.comfysatmosphere.post.AntiAliasing.apply(event.getProjectionMatrix());
            }
        });
        // Llega un trozo de mundo del servidor: sus secciones (y los bordes de las de al lado) hay que rehacerlas, y se buscan sus fuegos
        NeoForge.EVENT_BUS.addListener(ChunkEvent.Load.class, event -> {
            if (event.getLevel().isClientSide()) {
                ShadowCasters.onChunkLoaded(event.getChunk().getPos());
                if (event.getChunk() instanceof LevelChunk chunk) {
                    FireTracker.onChunkLoaded(chunk);
                    com.comfyghoster.comfysatmosphere.glow.GlowTracker.onChunkLoaded(chunk);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(ChunkEvent.Unload.class, event -> {
            if (event.getLevel().isClientSide()) {
                FireTracker.onChunkUnloaded(event.getChunk().getPos());
                com.comfyghoster.comfysatmosphere.glow.GlowTracker.onChunkUnloaded(event.getChunk().getPos());
            }
        });
        // Los comandos del cliente: /atmosphere clouds event ...
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysatmosphere.clouds.CloudEventCommands::register);
        // El contorno de color del bloque que miras
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysatmosphere.post.BlockOutline::onHighlight);
        // La niebla propia (distancia y color por bioma)
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysatmosphere.fog.AtmosphereFog::onFogColor);
        NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfysatmosphere.fog.AtmosphereFog::onRenderFog);
        // Una vez por tick: las caras quemadas que hay que dibujar y el humo de los incendios
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
            GraphicsPresets.tick();
            // El cielo nocturno se calcula (una vez, en su hilo) al entrar en un mundo
            com.comfyghoster.comfysatmosphere.sky.NightSky.tick();
            BurnMarks.tick();
            FireSmoke.tick();
            // El viento: la máscara de plantas, los que las empujan, partículas y sonido
            com.comfyghoster.comfysatmosphere.wind.WindField.tick();
            com.comfyghoster.comfysatmosphere.wind.WindShader.tick();
            com.comfyghoster.comfysatmosphere.wind.WindEffects.tick();
            com.comfyghoster.comfysatmosphere.wind.WindParticles.tick();
            com.comfyghoster.comfysatmosphere.water.ShoreWaves.tick();
            // Los eventos de nubes (su final y los que salen al azar)
            com.comfyghoster.comfysatmosphere.clouds.CloudEvents.tick();
        });
        // Al salir del mundo (o cambiar de dimensión) se liberan las mallas y se olvidan los fuegos
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
            if (event.getLevel().isClientSide()) {
                ShadowCasters.clear();
                Culling.reset();
                com.comfyghoster.comfysatmosphere.clouds.Clouds.clear();
                MotionBlur.reset();
                com.comfyghoster.comfysatmosphere.post.DepthEffects.reset();
                FireTracker.clear();
                com.comfyghoster.comfysatmosphere.glow.GlowTracker.clear();
                com.comfyghoster.comfysatmosphere.glow.Glow.clear();
                com.comfyghoster.comfysatmosphere.glow.DynamicLights.clear();
                BurnMarks.clear();
                FireSmoke.clear();
                com.comfyghoster.comfysatmosphere.wind.WindShader.clear();
                com.comfyghoster.comfysatmosphere.wind.WindEffects.clear();
                com.comfyghoster.comfysatmosphere.wind.WindParticles.clear();
                com.comfyghoster.comfysatmosphere.water.ShoreWaves.clear();
                com.comfyghoster.comfysatmosphere.clouds.CloudEvents.clear();
            }
        });
    }
}
