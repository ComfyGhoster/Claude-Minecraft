package com.comfyghoster.comfysatmosphere;

import java.util.function.Consumer;

import org.slf4j.Logger;

import com.comfyghoster.comfysatmosphere.blur.MotionBlur;
import com.comfyghoster.comfysatmosphere.post.CinematicLight;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.comfyghoster.comfysatmosphere.water.Underwater;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;

import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Comfy's Atmosphere: efectos de "shader" ligeros SIN shaderpack (sin Iris), pensados para gráficas integradas: sombras del sol y la
// luna (terreno y entidades), agua (espuma, cáusticas, olas, reflejos), nubes en tres estilos con sus sombras, cielo nocturno, niebla,
// viento en las plantas, fuego, y luz y color de cine (rayos, luz volumétrica, bloom, brillo, luz de colores, estilos visuales, oclusión,
// contornos, desenfoques y suavizado de bordes). Solo del cliente; necesita Sodium (los efectos del terreno van dentro de sus shaders).
// Con un shaderpack de Iris puesto, se aparta (IrisCompat).
// Las SOMBRAS (ver shadow/): cada cierto tiempo se dibujan los bloques de alrededor vistos desde el sol en un "mapa de sombras" (ShadowMap,
// con las mallas de ShadowCasters), y al dibujar el terreno los shaders de Sodium (parcheados por SodiumPatch) miran en ese mapa si algo
// tapa el sol en cada píxel. El mapa se reutiliza mientras el sol, tú y los bloques no cambien: por eso cuesta poco.
// Las pruebas automáticas (DevTests) viven en src/dev/java: solo existen con runClient, no van en el jar publicado
@Mod(value = ComfysAtmosphere.MODID, dist = Dist.CLIENT)
public class ComfysAtmosphere {
    public static final String MODID = "comfysatmosphere";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysAtmosphere(IEventBus modEventBus, ModContainer container) {
        // (antes de que NeoForge lea el archivo: pasa la configuración vieja al formato nuevo sin perder nada)
        ConfigMigration.run();
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // El botón "Config" de la lista de mods abre la pantalla de ajustes de NeoForge con estas opciones
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(ComfysAtmosphere::registerShaders);
        modEventBus.addListener(ComfysAtmosphere::registerReload);
        // Al recargar los modelos, la máscara de plantas que se mecen se rehace
        modEventBus.addListener(net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted.class,
                e -> com.comfyghoster.comfysatmosphere.wind.WindShader.markDirty());
        AtmosphereEvents.init();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    // Los shaders propios (assets/comfysatmosphere/shaders/core; lo común de varios, en shaders/include)
    private static void registerShaders(RegisterShadersEvent event) {
        register(event, "shadow_caster", DefaultVertexFormat.POSITION_TEX, shader -> ShadowMap.casterShader = shader);
        register(event, "motion_blur", DefaultVertexFormat.POSITION, shader -> MotionBlur.shader = shader);
        // Los de la luz cinemática (rayos de sol, bloom, color de cine)
        register(event, "post_bloom_extract", DefaultVertexFormat.POSITION, shader -> CinematicLight.extract = shader);
        register(event, "post_bloom_down", DefaultVertexFormat.POSITION, shader -> CinematicLight.down = shader);
        register(event, "post_bloom_up", DefaultVertexFormat.POSITION, shader -> CinematicLight.up = shader);
        register(event, "post_rays", DefaultVertexFormat.POSITION, shader -> CinematicLight.rays = shader);
        register(event, "post_composite", DefaultVertexFormat.POSITION, shader -> CinematicLight.composite = shader);
        register(event, "post_exposure", DefaultVertexFormat.POSITION, shader -> CinematicLight.exposure = shader);
        register(event, "post_volumetric", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.shadow.VolumetricLight.shader = shader);
        // El de bajo el agua (la imagen ondula)
        register(event, "post_underwater", DefaultVertexFormat.POSITION, shader -> Underwater.shader = shader);
        // El de las nubes de vóxeles
        register(event, "clouds", DefaultVertexFormat.POSITION_COLOR_NORMAL, shader -> com.comfyghoster.comfysatmosphere.clouds.Clouds.shader = shader);
        // Los de los otros estilos de nubes: pixel art, realistas (de volumen) y la mezcla de las realistas
        register(event, "clouds_pixel", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.clouds.CloudStyles.pixel = shader);
        register(event, "clouds_volume", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.clouds.CloudStyles.volume = shader);
        register(event, "clouds_composite", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.clouds.CloudStyles.composite = shader);
        // El de la primera pasada de las nubes (solo profundidad: sin cálculos de luz)
        register(event, "clouds_depth", DefaultVertexFormat.POSITION_COLOR_NORMAL, shader -> com.comfyghoster.comfysatmosphere.clouds.Clouds.depthShader = shader);
        // El del brillo de las fuentes de luz
        register(event, "glow", DefaultVertexFormat.POSITION_TEX_COLOR, shader -> com.comfyghoster.comfysatmosphere.glow.Glow.shader = shader);
        // Los del cielo nocturno: el fondo (la Vía Láctea y las nebulosas) y las estrellas
        register(event, "night_sky", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.sky.NightSky.skyShader = shader);
        register(event, "night_stars", DefaultVertexFormat.POSITION_TEX_COLOR, shader -> com.comfyghoster.comfysatmosphere.sky.NightSky.starShader = shader);
        // Los de las auroras y los planetas (y cometas, halos) del cielo
        register(event, "aurora", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.sky.SkyExtras.auroraShader = shader);
        register(event, "planet", DefaultVertexFormat.POSITION_TEX, shader -> com.comfyghoster.comfysatmosphere.sky.SkyExtras.planetShader = shader);
        register(event, "planet_cube", DefaultVertexFormat.POSITION_COLOR_NORMAL, shader -> com.comfyghoster.comfysatmosphere.sky.SkyExtras.cubeShader = shader);
        // Los de la profundidad: oclusión, sombras de contacto y contornos; y el desenfoque de profundidad (enfoque + desenfoque)
        register(event, "post_depth", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.DepthEffects.depth = shader);
        // Su parte cara (oclusión, rebote y sombras de contacto), a media resolución
        register(event, "post_depth_ao", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.DepthEffects.depthAo = shader);
        // La máscara de entidades (qué píxeles son personajes y mobs), para su contorno grueso y suave
        register(event, "post_entity_mask", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.EntityMask.shader = shader);
        register(event, "post_focus", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.DepthEffects.focusShader = shader);
        register(event, "post_dof", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.DepthEffects.dof = shader);
        // El que alisa los efectos calculados a menor resolución, y el que pasa el mundo al tamaño de la pantalla (la resolución 3D)
        register(event, "post_smooth", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.Post.smooth = shader);
        register(event, "post_upscale", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.Resolution.shader = shader);
        // El suavizado de bordes (antialiasing): FXAA (una pasada) y SMAA (bordes, pesos y mezcla)
        register(event, "post_fxaa", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.AntiAliasing.fxaa = shader);
        register(event, "post_smaa_edges", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.AntiAliasing.smaaEdges = shader);
        register(event, "post_smaa_weights", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.AntiAliasing.smaaWeights = shader);
        register(event, "post_smaa_blend", DefaultVertexFormat.POSITION, shader -> com.comfyghoster.comfysatmosphere.post.AntiAliasing.smaaBlend = shader);
    }

    // Cada uno por separado: si uno falla (una tarjeta que no puede con él), se apaga solo su efecto y los demás siguen
    private static void register(RegisterShadersEvent event, String name, VertexFormat format, Consumer<ShaderInstance> field) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), id(name), format), field);
        } catch (Exception e) {
            field.accept(null);
            LOGGER.error("Comfy's Atmosphere: could not load the shader {} (its effect stays off)", name, e);
        }
    }

    // Al recargar los recursos (F3 + T, cambiar de pack de texturas) cambian los modelos de los bloques: se rehacen las mallas
    private static void registerReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            ShadowCasters.clear();
            com.comfyghoster.comfysatmosphere.clouds.Clouds.clear();
            com.comfyghoster.comfysatmosphere.glow.Glow.clear();
        });
    }
}
