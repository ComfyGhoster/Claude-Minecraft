package com.comfyghoster.comfysatmosphere;

import net.neoforged.neoforge.common.ModConfigSpec;

// Las opciones de Comfy's Atmosphere (todas del cliente: solo cambian lo que ves tú). Archivo: config/comfysatmosphere-client.toml.
// Se cambian desde la pantalla de ajustes de los mods Comfy's (Comfy's HUD, estilo Bedrock) o la de NeoForge: un grupo por tema.
//
// GRUPOS (2026-12-22; antes había "cinematic", "blur" y "depth" mezclados, ver ConfigMigration):
// - presets: el preset de gráficos (solo rendimiento)
// - color: el estilo visual y todo lo que cambia el color de la imagen (ajustes, color de cine, viñeta, exposición)
// - shadow: las sombras del sol y la luna, y la oclusión (esquinas oscuras, rebote de color, sombras de contacto)
// - light: las luces (rayos de sol, luz volumétrica, bloom, brillo de las fuentes de luz, luz de colores, luz de borde)
// - camera: lo que hace la "cámara" (desenfoque de movimiento y de profundidad)
// - smoothing: el suavizado de bordes
// - outline: el contorno del bloque que miras
// - water, fire, clouds, fog, sky, wind: cada efecto con lo suyo
//
// Los valores por defecto son los del preset MEDIO (el que tiene un jugador nuevo): si no, empezaría ya en "Personalizado"
public final class Config {
    // Presets de GRÁFICOS: cuánto se exige al ordenador (ver GraphicsPresets). CUSTOM = cada opción como la dejes tú
    public enum GraphicsPreset {
        PERFORMANCE, MEDIUM, HIGH, MAXIMUM, CUSTOM
    }

    // ESTILOS VISUALES: el "look" de color de la imagen (ver post.ColorStyle)
    public enum VisualStyle {
        NATURAL, WARM, COLD, VIVID, GLOOMY, FANTASY, RETRO, TURQUOISE, ILLUSTRATED
    }

    // OFF = nada (no cuesta nada); FXAA = una pasada, barata; SMAA = tres pasadas, bordes más limpios (ver post.AntiAliasing)
    public enum AntiAliasing {
        OFF, FXAA, SMAA
    }

    // El ESTILO DEL AGUA (es de gusto, no va en los presets):
    // - REALISTIC: las olas suaves, los reflejos nítidos y la marejada de siempre
    // - PIXEL: todo ajustado a la rejilla de las texturas (16 píxeles por bloque): olas que avanzan a saltos de píxel, luces en pocos
    //   tonos, brillos del sol y reflejos en manchas cuadradas, espuma en bloquecitos y la marejada en escalones de un píxel (water.glsl)
    public enum WaterStyle {
        REALISTIC, PIXEL
    }

    // El ESTILO DE LAS NUBES:
    // - CUBES: las nubes de cubitos 3D (clouds/Clouds + CloudMesher)
    // - PIXEL_ART: nubes dibujadas como pixel art en pantalla (formas redondas, borde claro hacia el sol)
    // - REALISTIC: nubes de volumen, suaves y algodonosas, como las de los shaders (se recorren con rayos; las más caras)
    // Las tres salen del MISMO mapa de nubes (CloudField): están en los mismos sitios y dan las mismas sombras
    public enum CloudStyle {
        CUBES, PIXEL_ART, REALISTIC
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    // ---- El preset de gráficos
    static {
        BUILDER.push("presets");
    }

    public static final ModConfigSpec.EnumValue<GraphicsPreset> GRAPHICS_PRESET = BUILDER
            .comment("Graphics preset: PERFORMANCE (for modest computers), MEDIUM, HIGH, MAXIMUM or CUSTOM. Choosing one sets the options",
                    "that cost the most (shadow distance and resolution, entity and moon shadows, bloom, sun rays, motion blur, water effects,",
                    "cloud detail, stars, smoke...). It never changes the visual style or the colors.",
                    "Changing any of those options by hand switches it to CUSTOM")
            .defineEnum("graphicsPreset", GraphicsPreset.MEDIUM);

    // La resolución 3D (ver post.Resolution). No va en los presets: es una decisión aparte del jugador
    public static final ModConfigSpec.IntValue RESOLUTION_SCALE = BUILDER
            .comment("3D resolution, in percent of the screen. Less than 100 = more FPS and a softer image; more than 100 = cleaner edges but",
                    "much heavier. The size of things never changes. Presets do not touch it. If RenderScale is installed, this stays off")
            .defineInRange("resolutionScale", 100, 25, 200);

    public static final ModConfigSpec.BooleanValue RESOLUTION_INTERFACE = BUILDER
            .comment("Off = only the world uses the 3D resolution and menus, inventory and HUD stay sharp. On = everything uses it")
            .define("resolutionInterface", false);

    // ---- El color de la imagen: el estilo, los ajustes del jugador, el color de cine, la viñeta y la exposición
    static {
        BUILDER.pop();
        BUILDER.push("color");
    }

    public static final ModConfigSpec.EnumValue<VisualStyle> VISUAL_STYLE = BUILDER
            .comment("Visual style (the color look of the image): NATURAL, WARM (golden light), COLD (crisp and bluish), VIVID (strong",
                    "colors), GLOOMY (dark and washed out, for scary nights), FANTASY (soft glow, teal shadows and golden light), RETRO",
                    "(faded, like an old photo), TURQUOISE (vivid turquoise sky, distant haze, warm golden greens) or ILLUSTRATED (soft,",
                    "harmonious colors like a drawing, with a neutral curve that keeps the colors). The adjustments below are applied on top",
                    "of any style")
            .defineEnum("visualStyle", VisualStyle.NATURAL);

    public static final ModConfigSpec.DoubleValue COLOR_TEMPERATURE = BUILDER
            .comment("Adjustment: colder (negative) or warmer (positive) colors")
            .defineInRange("colorTemperature", 0.0, -1.0, 1.0);

    public static final ModConfigSpec.DoubleValue SATURATION = BUILDER
            .comment("Adjustment: less (negative) or more (positive) colorful")
            .defineInRange("saturation", 0.0, -1.0, 1.0);

    public static final ModConfigSpec.DoubleValue CONTRAST = BUILDER
            .comment("Adjustment: softer (negative) or stronger (positive) contrast")
            .defineInRange("contrast", 0.0, -1.0, 1.0);

    public static final ModConfigSpec.DoubleValue BRIGHTNESS = BUILDER
            .comment("Adjustment: darker (negative) or brighter (positive) image")
            .defineInRange("brightness", 0.0, -1.0, 1.0);

    public static final ModConfigSpec.BooleanValue CINEMATIC_COLOR = BUILDER
            .comment("Movie-like colors: a bit more contrast and color, warm lights and slightly cool shadows")
            .define("cinematicColor", true);

    public static final ModConfigSpec.DoubleValue CINEMATIC_COLOR_STRENGTH = BUILDER
            .comment("How strong the movie-like colors are")
            .defineInRange("cinematicColorStrength", 0.6, 0.0, 1.0);

    public static final ModConfigSpec.DoubleValue VIGNETTE = BUILDER
            .comment("Vignette: how much darker the edges of the screen are (0 = none)")
            .defineInRange("vignette", 0.3, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue AUTO_EXPOSURE = BUILDER
            .comment("Auto exposure: the eye adapts slowly, a bit brighter in dark places and a bit darker looking at bright skies")
            .define("autoExposure", true);

    public static final ModConfigSpec.DoubleValue AUTO_EXPOSURE_STRENGTH = BUILDER
            .comment("How much the auto exposure changes the image")
            .defineInRange("autoExposureStrength", 0.6, 0.0, 1.0);

    // ---- Las sombras y la oclusión
    static {
        BUILDER.pop();
        BUILDER.push("shadow");
    }

    public static final ModConfigSpec.BooleanValue SHADOWS = BUILDER
            .comment("Sun (and moon) shadows on the terrain")
            .define("shadows", true);

    public static final ModConfigSpec.BooleanValue ENTITY_SHADOWS = BUILDER
            .comment("You, mobs, dropped items, chests and signs cast shadows too (redrawn every frame, 24 blocks around you)")
            .define("entityShadows", true);

    // La distancia y la resolución van por separado (una pesa en el procesador, la otra en la gráfica); los presets las ponen juntas
    public static final ModConfigSpec.IntValue SHADOW_DISTANCE = BUILDER
            .comment("How far terrain shadows reach, in blocks. Farther = more processor work while you move (Performance 48, Medium 64,",
                    "High 96, Maximum 160)")
            .defineInRange("shadowDistance", 64, 32, 160);

    public static final ModConfigSpec.IntValue SHADOW_RESOLUTION = BUILDER
            .comment("Size of the shadow map in pixels: sharper shadows, more video memory and more graphics work each time they are redrawn",
                    "(Performance 1024, Medium 2048, High 3072, Maximum 4096). Rounded to a multiple of 256")
            .defineInRange("shadowResolution", 2048, 512, 4096);

    public static final ModConfigSpec.IntValue ENTITY_SHADOW_COUNT = BUILDER
            .comment("Entity shadows: at most this many (the closest ones). Each one draws that creature again every frame")
            .defineInRange("entityShadowCount", 32, 4, 96);

    public static final ModConfigSpec.DoubleValue SHADOW_STRENGTH = BUILDER
            .comment("How dark the shade is (0 = no shadows, 1 = darkest)")
            .defineInRange("shadowStrength", 0.8, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue PIXELATED_SHADOWS = BUILDER
            .comment("Pixel-art shadows that follow the pixels of the block textures")
            .define("pixelatedShadows", true);

    public static final ModConfigSpec.BooleanValue MOON_SHADOWS = BUILDER
            .comment("Soft shadows from the moon at night")
            .define("moonShadows", true);

    public static final ModConfigSpec.DoubleValue LIGHT_COLOR = BUILDER
            .comment("How warm the sunlight and how cool the shade look (0 = vanilla colors)")
            .defineInRange("lightColor", 0.6, 0.0, 1.0);

    // La oclusión, el rebote y las sombras de contacto (post_depth_ao.fsh, a media resolución)
    public static final ModConfigSpec.BooleanValue AMBIENT_OCCLUSION = BUILDER
            .comment("Ambient occlusion: corners, joints and the feet of things get darker, like in real light")
            .define("ambientOcclusion", true);

    public static final ModConfigSpec.DoubleValue AMBIENT_OCCLUSION_STRENGTH = BUILDER
            .comment("How dark the ambient occlusion is")
            .defineInRange("ambientOcclusionStrength", 0.7, 0.0, 1.5);

    public static final ModConfigSpec.DoubleValue COLOR_BOUNCE = BUILDER
            .comment("Color bounce: shaded corners take a little of the color around them, like bounced light (0 = none)")
            .defineInRange("colorBounce", 0.5, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue CONTACT_SHADOWS = BUILDER
            .comment("Contact shadows: fine sun shadows on small things (grass, edges, feet) that the shadow map is too coarse for")
            .define("contactShadows", false);

    public static final ModConfigSpec.DoubleValue CONTACT_SHADOWS_STRENGTH = BUILDER
            .comment("How dark the contact shadows are")
            .defineInRange("contactShadowsStrength", 0.8, 0.0, 1.5);

    // ---- Las luces
    static {
        BUILDER.pop();
        BUILDER.push("light");
    }

    public static final ModConfigSpec.BooleanValue SUN_RAYS = BUILDER
            .comment("Sun rays: beams of light that shine through trees, mountains and clouds when you look towards the sun")
            .define("sunRays", true);

    public static final ModConfigSpec.DoubleValue SUN_RAYS_STRENGTH = BUILDER
            .comment("How bright the sun rays are")
            .defineInRange("sunRaysStrength", 0.5, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue VOLUMETRIC_LIGHT = BUILDER
            .comment("Volumetric light: beams of sunlight in the air, cut by the shadows of trees and mountains (needs the sun shadows)")
            .define("volumetricLight", false);

    public static final ModConfigSpec.DoubleValue VOLUMETRIC_LIGHT_STRENGTH = BUILDER
            .comment("How bright the light in the air is")
            .defineInRange("volumetricLightStrength", 0.5, 0.0, 1.5);

    public static final ModConfigSpec.IntValue VOLUMETRIC_STEPS = BUILDER
            .comment("Quality of the volumetric light: steps along each ray (more = smoother but heavier; 20 or more also doubles the resolution)")
            .defineInRange("volumetricSteps", 8, 6, 32);

    public static final ModConfigSpec.BooleanValue BLOOM = BUILDER
            .comment("Bloom: a soft glow around very bright things (the sky around the sun, snow in the sun...)")
            .define("bloom", true);

    public static final ModConfigSpec.DoubleValue BLOOM_STRENGTH = BUILDER
            .comment("How strong the bloom glow is")
            .defineInRange("bloomStrength", 0.5, 0.0, 1.5);

    // EL BRILLO DE LAS FUENTES DE LUZ (ver glow/Glow)
    public static final ModConfigSpec.BooleanValue LIGHT_GLOW = BUILDER
            .comment("Light sources glow: torches, lanterns, glowstone, sculk... get a soft halo (only their bright pixels)")
            .define("lightGlow", true);

    public static final ModConfigSpec.DoubleValue LIGHT_GLOW_STRENGTH = BUILDER
            .comment("How strong the glow of light sources is")
            .defineInRange("lightGlowStrength", 1.0, 0.1, 3.0);

    public static final ModConfigSpec.IntValue LIGHT_GLOW_DISTANCE = BUILDER
            .comment("Up to how many blocks away light sources glow (Performance 24, Medium 48, High 64, Maximum 96)")
            .defineInRange("lightGlowDistance", 48, 16, 96);

    // LUZ DE COLORES (glow/ColoredLight): la luz de cada bloque, del color de lo que la da
    public static final ModConfigSpec.BooleanValue COLORED_LIGHT = BUILDER
            .comment("Colored light: torches, lanterns and other light blocks light the world with their own color (orange torch, blue soul",
                    "torch, red redstone torch, cyan sea lantern...)")
            .define("coloredLight", true);

    public static final ModConfigSpec.DoubleValue COLORED_LIGHT_STRENGTH = BUILDER
            .comment("How strongly the light takes the color of its source")
            .defineInRange("coloredLightStrength", 0.8, 0.1, 1.0);

    // LUCES DINÁMICAS (glow/DynamicLights, 2026-12-22): lo que da luz y se mueve ilumina el terreno, sin rehacer trozos de mundo
    public static final ModConfigSpec.BooleanValue DYNAMIC_LIGHTS = BUILDER
            .comment("Dynamic lights: a torch or lantern in the hand (yours, other players', mobs'), a dropped torch, a burning mob... light up",
                    "the world around them with the color of their light. Walls block it like real light, and it moves smoothly (no chunk",
                    "rebuilds). Off with an Iris shader pack")
            .define("dynamicLights", true);

    public static final ModConfigSpec.BooleanValue DYNAMIC_LIGHTS_ENTITIES = BUILDER
            .comment("Dynamic lights also from creatures and things that glow or burn by themselves: burning mobs, blazes, magma cubes, glow",
                    "squids, fireballs, spectral arrows")
            .define("dynamicLightsEntities", true);

    // LA LUZ DE BORDE (ver post_composite.fsh): el contorno de lo cercano se tiñe del fondo claro que tiene detrás
    public static final ModConfigSpec.BooleanValue RIM_LIGHT = BUILDER
            .comment("Rim light: the outline of nearby things (trees, mobs, players...) takes the color of the bright background behind them",
                    "(a sunset sky, a fire, a torch). It gets softer by itself at night and in dark places")
            .define("rimLight", true);

    public static final ModConfigSpec.DoubleValue RIM_LIGHT_STRENGTH = BUILDER
            .comment("How strong the rim light is")
            .defineInRange("rimLightStrength", 1.4, 0.1, 3.0);

    // ---- La cámara: desenfoque de movimiento y de profundidad
    static {
        BUILDER.pop();
        BUILDER.push("camera");
    }

    public static final ModConfigSpec.BooleanValue MOTION_BLUR = BUILDER
            .comment("Motion blur: the world blurs a little in the direction you turn or move (your hand stays sharp)")
            .define("motionBlur", true);

    public static final ModConfigSpec.DoubleValue MOTION_BLUR_STRENGTH = BUILDER
            .comment("How strong the motion blur is")
            .defineInRange("motionBlurStrength", 0.5, 0.05, 1.0);

    // (el nombre DEPTH_OF_FIELD lo usa también Comfy's First Person en sus pruebas, por reflexión: no cambiarlo)
    public static final ModConfigSpec.BooleanValue DEPTH_OF_FIELD = BUILDER
            .comment("Depth of field: what you look at is sharp; what is much nearer or farther gets blurry, like a camera lens")
            .define("depthOfField", false);

    public static final ModConfigSpec.DoubleValue DEPTH_OF_FIELD_STRENGTH = BUILDER
            .comment("How quickly things blur away from the focus")
            .defineInRange("depthOfFieldStrength", 0.5, 0.05, 2.0);

    public static final ModConfigSpec.IntValue DEPTH_OF_FIELD_BLUR = BUILDER
            .comment("The strongest blur, in pixels")
            .defineInRange("depthOfFieldBlur", 8, 2, 16);

    // El ENFOQUE: automático (lo que hay en la mira, medido con rayos como el ojo; mirando lejos, todo nítido) o el clásico (la profundidad
    // del centro de la imagen, en la gráfica)
    public static final ModConfigSpec.BooleanValue DEPTH_OF_FIELD_AUTO = BUILDER
            .comment("Autofocus: focus on what is under the crosshair (blocks and creatures), and on the horizon when nothing is in the way, so",
                    "looking far keeps everything sharp. Off = classic focus on the depth of the center of the image")
            .define("depthOfFieldAuto", true);

    public static final ModConfigSpec.DoubleValue DEPTH_OF_FIELD_ADAPT = BUILDER
            .comment("How fast the focus adapts when you look at something else (1 = like an eye, about a third of a second)")
            .defineInRange("depthOfFieldAdapt", 1.0, 0.2, 4.0);

    // ---- Suavizado de bordes (antialiasing): la ÚLTIMA pasada sobre la imagen del mundo, antes de la interfaz (ver post.AntiAliasing)
    static {
        BUILDER.pop();
        BUILDER.push("smoothing");
    }

    public static final ModConfigSpec.EnumValue<AntiAliasing> ANTIALIASING = BUILDER
            .comment("Edge smoothing (antialiasing): softens the jagged stair steps on the edges of things (tree and block silhouettes,",
                    "block corners) without blurring the pixel art inside the textures. OFF, FXAA (cheap) or SMAA (cleaner edges)")
            .defineEnum("antialiasing", AntiAliasing.FXAA);

    public static final ModConfigSpec.DoubleValue SHARPEN = BUILDER
            .comment("Sharpening after the smoothing (0 = none): keeps the pixel textures crisp. Adaptive: it sharpens less where there is",
                    "already strong contrast, so it adds no halos")
            .defineInRange("sharpen", 0.3, 0.0, 1.0);

    // ---- El contorno del bloque que miras (post/BlockOutline)
    static {
        BUILDER.pop();
        BUILDER.push("outline");
    }

    public static final ModConfigSpec.BooleanValue BLOCK_OUTLINE = BUILDER
            .comment("Colored outline for the block you look at (instead of the black one)")
            .define("blockOutline", false);

    public static final ModConfigSpec.ConfigValue<String> BLOCK_OUTLINE_COLOR = BUILDER
            .comment("Color of the block outline, as #RRGGBB")
            .define("blockOutlineColor", "#FFFFFF");

    public static final ModConfigSpec.DoubleValue BLOCK_OUTLINE_ALPHA = BUILDER
            .comment("How opaque the block outline is")
            .defineInRange("blockOutlineAlpha", 0.6, 0.1, 1.0);

    public static final ModConfigSpec.BooleanValue BLOCK_OUTLINE_PULSE = BUILDER
            .comment("The block outline pulses softly")
            .define("blockOutlinePulse", true);

    // ---- El agua
    static {
        BUILDER.pop();
        BUILDER.push("water");
    }

    public static final ModConfigSpec.BooleanValue SHORE_FOAM = BUILDER
            .comment("Foam on the shores: a line of white foam where the water touches land, blocks or mobs, and small waves reaching it")
            .define("shoreFoam", true);

    public static final ModConfigSpec.DoubleValue SHORE_FOAM_STRENGTH = BUILDER
            .comment("How white and thick the shore foam is")
            .defineInRange("shoreFoamStrength", 0.8, 0.0, 1.0);

    // OLAS DE CHOQUE: las de la costa (ver water/ShoreWaves.java): una simulación de agua en píxeles, solo visual
    public static final ModConfigSpec.BooleanValue SHORE_WAVES = BUILDER
            .comment("Waves on the coast: a simulation of water made of pixels (tiny cubes) with physics. Waves come from the open sea, rise,",
                    "break and run up the beach, crash against rocks and flow back. Only on sea coasts and beaches (not rivers or lakes). Only visual: no water is placed")
            .define("shoreWaves", true);

    public static final ModConfigSpec.IntValue SHORE_WAVES_DISTANCE = BUILDER
            .comment("How far from you (in blocks) the waves are simulated")
            .defineInRange("shoreWavesDistance", 24, 8, 48);

    public static final ModConfigSpec.IntValue SHORE_WAVE_PIXELS = BUILDER
            .comment("Amount of water: how many water pixels can be moving at once (more = fuller, more solid waves; costs more)")
            .defineInRange("shoreWavePixels", 800, 100, 4000);

    public static final ModConfigSpec.DoubleValue SHORE_WAVE_STRENGTH = BUILDER
            .comment("Swell strength: how big the waves are (they are also bigger with wind and storms)")
            .defineInRange("shoreWaveStrength", 1.0, 0.25, 2.0);

    public static final ModConfigSpec.BooleanValue SHORE_WAVE_BLOCKS = BUILDER
            .comment("The coast waves come in as blocks of water, tall offshore and smaller until they vanish at the shore. Only visual: no water is placed")
            .define("shoreWaveBlocks", true);

    public static final ModConfigSpec.BooleanValue SHORE_WAVE_PUSH = BUILDER
            .comment("The water blocks of the coast waves push you, boats, items and animals the way they go, and lift them as they pass")
            .define("shoreWavePush", true);

    public static final ModConfigSpec.DoubleValue WATER_CURRENT = BUILDER
            .comment("Real water current: rivers carry you along their course and the sea moves with the wind (0 = none). On servers it only moves you and your boat")
            .defineInRange("waterCurrent", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.DoubleValue SHORE_WAVE_FOAM = BUILDER
            .comment("Foam of the coast waves: the white blanket they leave on the water and the sand when they break (0 = none)")
            .defineInRange("shoreWaveFoam", 1.0, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue SHALLOW_WATER = BUILDER
            .comment("Clear shallow water: lighter and more see-through where it is not deep")
            .define("shallowWater", true);

    public static final ModConfigSpec.BooleanValue CAUSTICS = BUILDER
            .comment("Caustics: the dancing net of sunlight on the bottom of shallow water, and on everything around you while underwater")
            .define("caustics", true);

    public static final ModConfigSpec.DoubleValue CAUSTICS_STRENGTH = BUILDER
            .comment("How bright the caustics are")
            .defineInRange("causticsStrength", 0.7, 0.0, 1.5);

    // Estilo del agua (water.glsl y water_vertex.glsl: ca_Refl.z / ca_WavesAtlas.z = 1 con PIXEL). Es de gusto: no va en los presets
    public static final ModConfigSpec.EnumValue<WaterStyle> WATER_STYLE = BUILDER
            .comment("Water style: REALISTIC (smooth waves and sharp reflections) or PIXEL (everything on the 16-per-block pixel grid of the",
                    "textures: waves that move in pixel steps, glints and reflections in square patches with few tones, blocky foam)")
            .defineEnum("waterStyle", WaterStyle.PIXEL);

    // No gastar en lo que no se ve (Culling.java)
    public static final ModConfigSpec.BooleanValue SMART_CULLING = BUILDER
            .comment("Skip the work for what cannot be seen: shadows that fall outside the screen, the sky when it is covered (caves, houses) and water",
                    "reflections too faint to notice. The image stays the same, with more FPS")
            .define("smartCulling", true);

    // OLAS DE AGUA: las de toda la superficie (water.glsl: ca_waves; water/WaterWaves.java) y la marejada que sube y baja el agua (water_vertex.glsl)
    public static final ModConfigSpec.BooleanValue SURFACE_WAVES = BUILDER
            .comment("Waves on the water surface: pixel-art ripples with light and shade, sun glints, whitecaps in strong wind and raindrop rings")
            .define("surfaceWaves", true);

    public static final ModConfigSpec.DoubleValue SURFACE_WAVES_STRENGTH = BUILDER
            .comment("How strong the surface waves look")
            .defineInRange("surfaceWavesStrength", 1.0, 0.0, 1.5);

    public static final ModConfigSpec.BooleanValue WATER_SWELL = BUILDER
            .comment("Swell: the sea rises and falls in real waves, almost flat in calm weather and high in storms")
            .define("waterSwell", true);

    public static final ModConfigSpec.DoubleValue WATER_SWELL_HEIGHT = BUILDER
            .comment("How high the sea waves rise (1 = more than a block in a thunderstorm). Swimmers, mobs, items and boats ride them")
            .defineInRange("waterSwellHeight", 1.0, 0.0, 2.0);

    // Reflejos en el agua (water.glsl: ca_reflection), siguiendo el rayo reflejado por la pantalla
    public static final ModConfigSpec.BooleanValue WATER_REFLECTIONS = BUILDER
            .comment("Reflections on the water: trees, shores, mobs and the sky mirrored on the surface, rippled by the waves")
            .define("waterReflections", true);

    public static final ModConfigSpec.DoubleValue WATER_REFLECTIONS_STRENGTH = BUILDER
            .comment("How strong the water reflections are")
            .defineInRange("waterReflectionsStrength", 0.8, 0.0, 1.0);

    public static final ModConfigSpec.IntValue WATER_REFLECTION_STEPS = BUILDER
            .comment("Reflection quality: how many steps each reflected ray takes (more = reaches farther and is more exact, but costs more)")
            .defineInRange("waterReflectionSteps", 12, 6, 24);

    public static final ModConfigSpec.BooleanValue UNDERWATER_WAVES = BUILDER
            .comment("Underwater, the view ripples gently, as if you were looking through moving water")
            .define("underwaterWaves", true);

    // Rayos de luz e iluminación dramática bajo el agua (solo en los presets Alto y Máximo)
    public static final ModConfigSpec.BooleanValue UNDERWATER_RAYS = BUILDER
            .comment("Underwater light shafts from the sun and dramatic lighting (dark edges, brighter towards the light)")
            .define("underwaterRays", false);

    // ---- El fuego
    static {
        BUILDER.pop();
        BUILDER.push("fire");
    }

    public static final ModConfigSpec.BooleanValue BURN_MARKS = BUILDER
            .comment("Burn marks: the ground and walls get charred where fire burns, and stay marked for a few minutes after it goes out")
            .define("burnMarks", true);

    public static final ModConfigSpec.BooleanValue GLOWING_EMBERS = BUILDER
            .comment("Glowing embers: burning logs and planks glow with pulsing cracks, and burnt ground keeps glowing for a while")
            .define("glowingEmbers", true);

    public static final ModConfigSpec.BooleanValue FIRE_SMOKE = BUILDER
            .comment("Smoke columns: big puffs of smoke rise from fires and drift with the wind")
            .define("fireSmoke", true);

    public static final ModConfigSpec.DoubleValue FIRE_SMOKE_AMOUNT = BUILDER
            .comment("How much smoke the fires make")
            .defineInRange("fireSmokeAmount", 1.0, 0.1, 2.0);

    // ---- LAS NUBES (ver clouds/): sustituyen a las nubes de Minecraft, en uno de los tres estilos
    static {
        BUILDER.pop();
        BUILDER.push("clouds");
    }

    // (antes "voxelClouds": ya no son solo de vóxeles, ver cloudStyle)
    public static final ModConfigSpec.BooleanValue CUSTOM_CLOUDS = BUILDER
            .comment("Atmosphere clouds (in the style chosen below) with volume, cumulus towers and real light, instead of Minecraft's clouds",
                    "(the video option 'Clouds: Off' still turns them off)")
            .define("customClouds", true);

    public static final ModConfigSpec.EnumValue<CloudStyle> CLOUD_STYLE = BUILDER
            .comment("Cloud style: CUBES (3D blocks), PIXEL_ART (clouds drawn like pixel art) or REALISTIC (soft volumetric clouds, like",
                    "shader packs; the most costly)")
            .defineEnum("cloudStyle", CloudStyle.CUBES);

    public static final ModConfigSpec.IntValue CLOUD_HEIGHT = BUILDER
            .comment("Height of the base of the clouds")
            .defineInRange("cloudHeight", 192, 96, 400);

    public static final ModConfigSpec.DoubleValue CLOUD_AMOUNT = BUILDER
            .comment("How much of the sky is covered (0 = almost clear, 1 = almost covered). Rain and storms add more")
            .defineInRange("cloudAmount", 0.38, 0.0, 1.0);

    public static final ModConfigSpec.IntValue CLOUD_DISTANCE = BUILDER
            .comment("How far clouds are drawn, in blocks (farther ones use bigger cubes, so they cost little)")
            .defineInRange("cloudDistance", 1280, 384, 3072);

    // Las sombras de las nubes sobre el terreno (clouds/CloudShadows)
    public static final ModConfigSpec.BooleanValue CLOUD_SHADOWS = BUILDER
            .comment("Cloud shadows: the ground gets darker under the clouds, and the patches move with them")
            .define("cloudShadows", true);

    public static final ModConfigSpec.DoubleValue CLOUD_SHADOW_STRENGTH = BUILDER
            .comment("How dark the cloud shadows are (1 = the sunlight is almost fully blocked under thick clouds)")
            .defineInRange("cloudShadowStrength", 0.7, 0.1, 1.0);

    public static final ModConfigSpec.BooleanValue CLOUD_SHADOWS_ENTITIES = BUILDER
            .comment("Cloud shadows on the player and on mobs: under a cloud they get darker like the ground (also your hand in first person)")
            .define("cloudShadowsEntities", true);

    // Sombras de nubes detalladas: mapa más fino (bloques de 4) y penumbra con 4 muestras (clouds/CloudShadows)
    public static final ModConfigSpec.BooleanValue CLOUD_SHADOW_DETAIL = BUILDER
            .comment("Detailed cloud shadows: a finer map that follows the exact block shapes of the clouds, with soft edges that grow with",
                    "the height of the cloud (a bit more costly; on in the High and Maximum presets)")
            .define("cloudShadowDetail", false);

    public static final ModConfigSpec.BooleanValue CLOUD_VARIETY = BUILDER
            .comment("Clouds made of blocks of different sizes and shapes (small cubes, big blocks and long bars) for a more natural look")
            .define("cloudVariety", true);

    // Nubes finas: cubitos de 2 bloques en las nubes más cercanas (clouds/Clouds)
    public static final ModConfigSpec.BooleanValue CLOUD_FINE_DETAIL = BUILDER
            .comment("Fine clouds: the closest clouds are built from smaller cubes (2 blocks) so their bumpy tops and frayed edges show more",
                    "detail (costs more; on in the High and Maximum presets)")
            .define("cloudFineDetail", false);

    // Calidad de las nubes realistas (clouds/CloudStyles: pasos de cada rayo)
    public static final ModConfigSpec.IntValue CLOUD_REALISTIC_STEPS = BUILDER
            .comment("Realistic clouds quality: steps of each ray through the clouds (more = smoother and more detailed, but costs more)")
            .defineInRange("cloudRealisticSteps", 32, 12, 64);

    public static final ModConfigSpec.DoubleValue CLOUD_WIND_SPEED = BUILDER
            .comment("How fast the clouds drift with the wind (1 = the original speed)")
            .defineInRange("cloudWindSpeed", 2.5, 0.0, 8.0);

    public static final ModConfigSpec.BooleanValue CLOUD_DAILY_VARIETY = BUILDER
            .comment("Each day has its own sky: mostly clear or with a few clouds, cloudy only now and then (it changes slowly)")
            .define("cloudDailyVariety", true);

    // Los eventos de nubes (ver clouds/CloudEvents.java): círculo despejado, cielo despejado y camino despejado hacia el sol
    public static final ModConfigSpec.BooleanValue CLOUD_EVENTS = BUILDER
            .comment("Cloud events: now and then, with good weather, the sky does something special: a round hole of clear sky above you, an",
                    "almost cloudless sky, or a straight clear path in the clouds towards the sun and the moon. They can also be started with",
                    "/atmosphere clouds event")
            .define("cloudEvents", true);

    public static final ModConfigSpec.DoubleValue CLOUD_EVENT_CHANCE = BUILDER
            .comment("How likely a cloud event is on each game day (0.15 = about one every 7 days)")
            .defineInRange("cloudEventChance", 0.15, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue CLOUD_INSIDE_FOG = BUILDER
            .comment("Thick fog inside the clouds: when the camera is inside a cloud you only see nearby blocks, and the cubes of the cloud",
                    "are not drawn from inside")
            .define("cloudInsideFog", true);

    // ---- LA NIEBLA (ver fog/AtmosphereFog)
    static {
        BUILDER.pop();
        BUILDER.push("fog");
    }

    public static final ModConfigSpec.BooleanValue FOG = BUILDER
            .comment("Atmosphere fog: distance and color by biome, morning and evening mist, thicker in rain (replaces fog mods)")
            .define("fog", true);

    public static final ModConfigSpec.DoubleValue FOG_DENSITY = BUILDER
            .comment("How thick the fog is (1 = normal, higher = thicker)")
            .defineInRange("fogDensity", 1.0, 0.4, 3.0);

    public static final ModConfigSpec.BooleanValue FOG_BIOME_COLOR = BUILDER
            .comment("The fog takes the color of the biome (greenish in swamps, warm in deserts, bluish in snow...)")
            .define("fogBiomeColor", true);

    public static final ModConfigSpec.DoubleValue FOG_BIOME_COLOR_STRENGTH = BUILDER
            .comment("How much the biome color tints the fog")
            .defineInRange("fogBiomeColorStrength", 1.0, 0.0, 1.0);

    public static final ModConfigSpec.BooleanValue SKY_BIOME_COLOR = BUILDER
            .comment("The sky takes the color of the biome too (greenish in swamps, warm in deserts, bluish in snow...)")
            .define("skyBiomeColor", true);

    public static final ModConfigSpec.DoubleValue SKY_BIOME_COLOR_STRENGTH = BUILDER
            .comment("How much the biome color tints the sky")
            .defineInRange("skyBiomeColorStrength", 0.6, 0.0, 1.0);

    // La personalidad de los biomas (ver fog/AtmosphereFog.sandHaze y wind/WindParticles): de momento, el desierto
    public static final ModConfigSpec.BooleanValue BIOME_PERSONALITY = BUILDER
            .comment("Biome personality: deserts get a sand-colored haze like a soft sandstorm (thicker with strong wind) and the wind carries",
                    "sand and dust; badlands and savannas get a lighter version. Needs the Atmosphere fog")
            .define("biomePersonality", true);

    public static final ModConfigSpec.DoubleValue FOG_MORNING_MIST = BUILDER
            .comment("Extra mist at sunrise and sunset (0 = none)")
            .defineInRange("fogMorningMist", 1.0, 0.0, 2.0);

    // ---- EL CIELO (ver sky/)
    static {
        BUILDER.pop();
        BUILDER.push("sky");
    }

    public static final ModConfigSpec.BooleanValue NIGHT_SKY = BUILDER
            .comment("Night sky: the Milky Way, colored nebulae, thousands of twinkling stars and distant galaxies, instead of the vanilla stars")
            .define("nightSky", true);

    public static final ModConfigSpec.DoubleValue NIGHT_SKY_BRIGHTNESS = BUILDER
            .comment("How bright the night sky is")
            .defineInRange("nightSkyBrightness", 1.0, 0.2, 2.5);

    public static final ModConfigSpec.IntValue NIGHT_SKY_STARS = BUILDER
            .comment("How many stars there are (Performance 3500, the other presets 7000)")
            .defineInRange("nightSkyStars", 7000, 1000, 15000);

    public static final ModConfigSpec.BooleanValue AURORAS = BUILDER
            .comment("Auroras: some nights (more often in cold biomes), moving curtains, arcs or pulsing patches of light in several colors")
            .define("auroras", true);

    public static final ModConfigSpec.BooleanValue SHOOTING_STARS = BUILDER
            .comment("Shooting stars every now and then on clear nights")
            .define("shootingStars", true);

    public static final ModConfigSpec.BooleanValue SKY_EVENTS = BUILDER
            .comment("Rare sky events on some nights: meteor showers with big comets, intense auroras, planet alignments (the same for every",
                    "player of the world)")
            .define("skyEvents", true);

    public static final ModConfigSpec.BooleanValue FANTASY_SKY = BUILDER
            .comment("Fantasy sky: big pixel planets in the sky (gas giants with rings, rocky and icy worlds), some closer than others, that",
                    "rise and set with the sky; faint during the day")
            .define("fantasySky", true);

    // Lo rápido que giran sobre sí mismos la luna-cubo y los planetas (y sus lunas pequeñas). 0 = quietos
    public static final ModConfigSpec.DoubleValue CELESTIAL_SPIN_SPEED = BUILDER
            .comment("How fast the cube moon and the planets spin on themselves (and their little moons orbit). 0 = they do not spin")
            .defineInRange("celestialSpinSpeed", 0.35, 0.0, 3.0);

    public static final ModConfigSpec.BooleanValue CUBE_MOON = BUILDER
            .comment("Cube moon: the moon is a slowly turning pixel cube with craters and seas, lit following the moon phase, that changes color",
                    "with lunar events (red on a blood moon). Off = the vanilla moon")
            .define("cubeMoon", true);

    public static final ModConfigSpec.BooleanValue CUBE_SUN = BUILDER
            .comment("Cube sun: the sun is a slowly turning, glowing pixel cube of plasma with a warm halo (like the cube moon). Off = the",
                    "vanilla sun")
            .define("cubeSun", true);

    public static final ModConfigSpec.BooleanValue BLOOD_MOON = BUILDER
            .comment("Blood moon: some nights the moon turns red and the sky and fog take a dark red color")
            .define("bloodMoon", true);

    public static final ModConfigSpec.DoubleValue BLOOD_MOON_STRENGTH = BUILDER
            .comment("How strong the red of the blood moon is")
            .defineInRange("bloodMoonStrength", 1.0, 0.2, 1.0);

    // La luna zombie la decide Comfy's Scary Monsters (es un evento de juego); aquí solo cómo se ve
    public static final ModConfigSpec.BooleanValue ZOMBIE_MOON_VISUALS = BUILDER
            .comment("Zombie moon look (needs Comfy's Scary Monsters, which decides the zombie moon nights): a big sickly green moon with",
                    "a green halo, a dull grey-green sky and fog, faint stars")
            .define("zombieMoonVisuals", true);

    public static final ModConfigSpec.DoubleValue ZOMBIE_MOON_STRENGTH = BUILDER
            .comment("How strong the green of the zombie moon is")
            .defineInRange("zombieMoonStrength", 1.0, 0.2, 1.0);

    // ---- EL VIENTO (ver wind/Wind.java, wind/WindShader.java y shaders/sodium/wind_vertex.glsl)
    static {
        BUILDER.pop();
        BUILDER.push("wind");
    }

    public static final ModConfigSpec.BooleanValue WIND_SWAY = BUILDER
            .comment("Moving vegetation: grass, flowers, crops and tree leaves sway with the wind, and plants bend when you walk through them.",
                    "Off = no plant or leaf moves at all (also turns off the touch reaction). Wind events keep working")
            .define("windSway", true);

    public static final ModConfigSpec.DoubleValue WIND_SWAY_STRENGTH = BUILDER
            .comment("How much the vegetation moves with the wind")
            .defineInRange("windSwayStrength", 1.0, 0.1, 2.0);

    public static final ModConfigSpec.BooleanValue PLANT_INTERACTION = BUILDER
            .comment("Plants bend away when players, mobs or items pass through them, and spring back with a bounce (needs moving vegetation)")
            .define("plantInteraction", true);

    // El viento que empuja cosas (wind/WindField)
    public static final ModConfigSpec.BooleanValue WIND_PUSHES = BUILDER
            .comment("The wind moves more than plants: hair, capes, cloaks, banners, smoke, ash and petals, and in a gale your character leans into it.",
                    "No wind indoors, underground or behind a wall. It stops while the game is paused")
            .define("windPushes", true);

    public static final ModConfigSpec.DoubleValue WIND_PUSH_STRENGTH = BUILDER
            .comment("How hard the wind pushes hair, cloth, smoke and the rest")
            .defineInRange("windPushStrength", 1.0, 0.1, 2.0);

    public static final ModConfigSpec.BooleanValue WIND_EVENTS = BUILDER
            .comment("Wind events: gales, warm breezes and small whirlwinds, with flying leaves, petals and dust.",
                    "Independent from moving vegetation")
            .define("windEvents", true);

    public static final ModConfigSpec.BooleanValue WIND_SOUNDS = BUILDER
            .comment("Ambient wind sound, louder with stronger wind, outdoors only")
            .define("windSounds", true);

    // Las estelas de viento y el polvo (ver wind/WindParticles.java). La cantidad la pone el preajuste de gráficos
    public static final ModConfigSpec.BooleanValue WIND_STREAKS = BUILDER
            .comment("Wind streaks: thin, soft white trails that fly through the air in the direction of the wind (some make a small loop).",
                    "More with strong wind and storms; never indoors, underground or underwater")
            .define("windStreaks", true);

    public static final ModConfigSpec.DoubleValue WIND_STREAKS_AMOUNT = BUILDER
            .comment("How many wind streaks there can be at once")
            .defineInRange("windStreaksAmount", 1.0, 0.1, 2.0);

    public static final ModConfigSpec.BooleanValue WIND_DUST = BUILDER
            .comment("Floating dust: tiny, faint motes drifting with the wind. More in dry biomes, and they shine when you look towards the sun")
            .define("windDust", true);

    public static final ModConfigSpec.DoubleValue WIND_DUST_AMOUNT = BUILDER
            .comment("How much dust floats in the air")
            .defineInRange("windDustAmount", 1.0, 0.1, 2.0);

    static {
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }
}
