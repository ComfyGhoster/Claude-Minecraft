package com.comfyghoster.comfysatmosphere.fog;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.shaders.FogShape;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.Tags;

// LA NIEBLA DE COMFY'S ATMOSPHERE: sustituye a los mods de niebla (así no pelean entre sí). Hace tres cosas:
//  - DISTANCIA: según el bioma (más espesa en pantanos y bosques oscuros, casi nada en el desierto), la hora (bruma de mañana y de
//    atardecer) y la lluvia.
//  - COLOR: el color de la niebla se tiñe hacia el del bioma (verdoso en el pantano, cálido en el desierto, azulado en la nieve...),
//    sin perder la hora del día: de noche sigue oscura.
//  - SUAVIDAD: lo que se ve cambia poco a poco al cruzar de un bioma a otro (nunca de golpe).
// Solo toca la niebla del aire: bajo el agua, en lava o en nieve en polvo no hace nada. Con un paquete de shaders (Iris) tampoco
public final class AtmosphereFog {
    // Cómo es cada tipo de bioma: multiplicador de la distancia de niebla (1 = normal; menos = más espesa) y su tinte (null = ninguno)
    private record Look(float distance, float r, float g, float b, float tint) {
    }

    private static final Look NONE = new Look(1.0f, 1.0f, 1.0f, 1.0f, 0.0f);

    // Valores suavizados (se acercan a los del bioma poco a poco)
    private static float distance = 1.0f;
    private static float tintR = 1.0f;
    private static float tintG = 1.0f;
    private static float tintB = 1.0f;
    private static float tintAmount;
    // LA PERSONALIDAD DEL DESIERTO: lo metida que está la neblina de arena (0 = nada, 1 = tormenta de arena suave). Sube con el viento,
    // baja con la lluvia y entra y sale poco a poco al cruzar de bioma (como el resto). La usan la niebla (más espesa y color arena), el
    // cielo y las estelas y el polvo (WindParticles: granos de arena, estelas teñidas)
    private static float sandHaze;
    // El color de la arena en suspensión (ocre y dorado pálido)
    private static final float SAND_R = 0.93f;
    private static final float SAND_G = 0.78f;
    private static final float SAND_B = 0.55f;
    private static boolean started;
    private static long lastNanos;

    private AtmosphereFog() {
    }

    private static boolean active() {
        return Config.FOG.get() && !IrisCompat.shaderPackInUse();
    }

    // El aspecto del bioma donde está la cámara. Se usan las etiquetas (sirven también para los biomas de otros mods)
    private static Look lookAt(Holder<Biome> biome) {
        if (biome.is(Tags.Biomes.IS_SWAMP)) {
            return new Look(0.6f, 0.62f, 0.7f, 0.5f, 0.55f);
        } else if (biome.is(Tags.Biomes.IS_SPOOKY)) {
            return new Look(0.65f, 0.58f, 0.6f, 0.62f, 0.5f);
        } else if (biome.is(Tags.Biomes.IS_JUNGLE)) {
            return new Look(0.75f, 0.62f, 0.8f, 0.66f, 0.4f);
        } else if (biome.is(Tags.Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BADLANDS)) {
            return new Look(1.3f, 0.96f, 0.82f, 0.62f, 0.55f);
        } else if (biome.is(Tags.Biomes.IS_SAVANNA)) {
            return new Look(1.15f, 0.96f, 0.86f, 0.62f, 0.4f);
        } else if (biome.is(Tags.Biomes.IS_SNOWY) || biome.is(Tags.Biomes.IS_ICY)) {
            return new Look(0.85f, 0.78f, 0.86f, 0.98f, 0.5f);
        } else if (biome.is(Tags.Biomes.IS_MOUNTAIN_PEAK) || biome.is(Tags.Biomes.IS_MOUNTAIN_SLOPE)) {
            return new Look(1.1f, 0.78f, 0.84f, 0.96f, 0.35f);
        } else if (biome.is(BiomeTags.IS_TAIGA)) {
            return new Look(0.8f, 0.7f, 0.8f, 0.86f, 0.35f);
        } else if (biome.is(Tags.Biomes.IS_FLORAL) || biome.is(Tags.Biomes.IS_MAGICAL)) {
            return new Look(0.85f, 0.96f, 0.8f, 0.92f, 0.4f);
        } else if (biome.is(Tags.Biomes.IS_MUSHROOM)) {
            return new Look(0.8f, 0.78f, 0.66f, 0.92f, 0.5f);
        } else if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(Tags.Biomes.IS_BEACH)) {
            return new Look(1.1f, 0.66f, 0.8f, 0.9f, 0.3f);
        } else if (biome.is(BiomeTags.IS_FOREST)) {
            return new Look(0.9f, 0.7f, 0.84f, 0.7f, 0.25f);
        }
        return NONE;
    }

    // Cada fotograma, antes de dibujar el mundo: se acercan los valores suavizados a los del bioma
    private static void update(ClientLevel level, BlockPos pos) {
        long now = System.nanoTime();
        float dt = started ? Math.min(0.25f, (now - lastNanos) / 1.0e9f) : 10.0f;
        started = true;
        lastNanos = now;
        Look look = lookAt(level.getBiome(pos));
        // Unos 3 segundos para casi completar el cambio (de golpe la primera vez)
        float k = 1.0f - (float) Math.exp(-dt / 1.2f);
        distance += (look.distance - distance) * k;
        tintR += (look.r - tintR) * k;
        tintG += (look.g - tintG) * k;
        tintB += (look.b - tintB) * k;
        tintAmount += (look.tint - tintAmount) * k;
        sandHaze += (sandTarget(level, pos) - sandHaze) * k;
    }

    // La neblina de arena que toca aquí: desierto entera, badlands algo más de la mitad, sabana un poco. Más con viento fuerte, casi
    // nada con lluvia. Solo con la opción biomePersonality
    private static float sandTarget(ClientLevel level, BlockPos pos) {
        if (!Config.BIOME_PERSONALITY.get()) {
            return 0.0f;
        }
        Holder<Biome> biome = level.getBiome(pos);
        float base;
        if (biome.is(Tags.Biomes.IS_DESERT)) {
            base = 1.0f;
        } else if (biome.is(BiomeTags.IS_BADLANDS)) {
            base = 0.55f;
        } else if (biome.is(Tags.Biomes.IS_SAVANNA)) {
            base = 0.3f;
        } else {
            return 0.0f;
        }
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float wind = com.comfyghoster.comfysatmosphere.wind.Wind.strength(level, net.minecraft.world.phys.Vec3.atCenterOf(pos), partial);
        float windy = Math.min(1.0f, Math.max(0.0f, (wind - 0.15f) / 0.9f));
        return base * (0.5f + 0.5f * windy) * (1.0f - 0.85f * level.getRainLevel(partial));
    }

    // Para las estelas y el polvo (y las pruebas): lo metida que está ahora la neblina de arena (0 si la niebla está apagada)
    public static float sandHaze() {
        return active() ? sandHaze : 0.0f;
    }

    // EL CIELO: su color (el de Minecraft para esta hora) se acerca al tinte del bioma, conservando lo claro u oscuro que es. Lo llama
    // ClientLevelMixin. Usa el mismo tinte suavizado que la niebla (los dos cambian juntos al cruzar de bioma)
    public static net.minecraft.world.phys.Vec3 tintSky(ClientLevel level, net.minecraft.world.phys.Vec3 sky) {
        return turquoiseSky(tintSkyBiome(level, sky));
    }

    // ESTILO TURQUESA (ColorStyle): de día y al aire libre, el cielo se vuelve turquesa intenso (conservando lo claro que es)
    private static net.minecraft.world.phys.Vec3 turquoiseSky(net.minecraft.world.phys.Vec3 sky) {
        float t = com.comfyghoster.comfysatmosphere.post.ColorStyle.turquoise(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (t <= 0.001f || IrisCompat.shaderPackInUse()) {
            return sky;
        }
        double lum = Math.max(sky.x, Math.max(sky.y, sky.z));
        double k = 0.72 * t;
        return new net.minecraft.world.phys.Vec3(sky.x + (0.16 * lum - sky.x) * k, sky.y + (0.74 * lum - sky.y) * k, sky.z + (0.86 * lum - sky.z) * k);
    }

    private static net.minecraft.world.phys.Vec3 tintSkyBiome(ClientLevel level, net.minecraft.world.phys.Vec3 sky) {
        if (!active() || !Config.SKY_BIOME_COLOR.get() || level.dimensionType().hasCeiling()) {
            return sky;
        }
        update(level, Minecraft.getInstance().gameRenderer.getMainCamera().getBlockPosition());
        float strength = Math.min(0.85f, Config.SKY_BIOME_COLOR_STRENGTH.get().floatValue() * tintAmount * 1.4f);
        if (strength <= 0.001f && sandHaze <= 0.001f) {
            return sky;
        }
        double luminance = Math.max(sky.x, Math.max(sky.y, sky.z));
        sky = new net.minecraft.world.phys.Vec3(sky.x + (tintR * luminance - sky.x) * strength, sky.y + (tintG * luminance - sky.y) * strength,
                sky.z + (tintB * luminance - sky.z) * strength);
        // Neblina de arena: el cielo entero se vela de color arena (pálido, como polvo en suspensión a contraluz)
        double sand = 0.45 * sandHaze;
        return new net.minecraft.world.phys.Vec3(sky.x + (SAND_R * luminance - sky.x) * sand, sky.y + (SAND_G * luminance - sky.y) * sand,
                sky.z + (SAND_B * luminance - sky.z) * sand);
    }

    // El color: del color que Minecraft ya calculó para esta hora, hacia el tinte del bioma (conservando lo claro u oscuro que es)
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        biomeFogColor(event);
        cloudFogColor(event);
        // Estilo turquesa: la niebla de la lejanía, del mismo turquesa claro que el horizonte
        if (event.getCamera().getFluidInCamera() == FogType.NONE && !IrisCompat.shaderPackInUse()) {
            float t = com.comfyghoster.comfysatmosphere.post.ColorStyle.turquoise((float) event.getPartialTick());
            if (t > 0.001f) {
                float r = event.getRed();
                float g = event.getGreen();
                float b = event.getBlue();
                float lum = Math.max(r, Math.max(g, b));
                float k = 0.6f * t;
                event.setRed(r + (0.42f * lum - r) * k);
                event.setGreen(g + (0.84f * lum - g) * k);
                event.setBlue(b + (0.9f * lum - b) * k);
            }
        }
        SHOWN[0] = event.getRed();
        SHOWN[1] = event.getGreen();
        SHOWN[2] = event.getBlue();
    }

    private static final float[] SHOWN = new float[3];
    // Hasta dónde se ve dentro de una nube, en bloques (2027-01-02: eran 5 y ahogaba)
    private static final float INSIDE_CLOUD_SIGHT = 14.0f;

    // El color de la niebla de este fotograma, tal como se ve (con el bioma y el estilo)
    public static float[] shownColor() {
        return SHOWN;
    }

    // Dentro de una nube, la niebla toma el color de la nube iluminada
    private static void cloudFogColor(ViewportEvent.ComputeFogColor event) {
        float cloud = com.comfyghoster.comfysatmosphere.clouds.Clouds.inside();
        if (cloud <= 0.001f || event.getCamera().getFluidInCamera() != FogType.NONE) {
            return;
        }
        float k = (float) Math.sqrt(cloud);
        event.setRed(event.getRed() + (com.comfyghoster.comfysatmosphere.clouds.Clouds.insideRed() - event.getRed()) * k);
        event.setGreen(event.getGreen() + (com.comfyghoster.comfysatmosphere.clouds.Clouds.insideGreen() - event.getGreen()) * k);
        event.setBlue(event.getBlue() + (com.comfyghoster.comfysatmosphere.clouds.Clouds.insideBlue() - event.getBlue()) * k);
    }

    private static void biomeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!active() || level == null || !Config.FOG_BIOME_COLOR.get() || level.dimensionType().hasCeiling()) {
            return;
        }
        update(level, event.getCamera().getBlockPosition());
        float strength = Math.min(0.9f, Config.FOG_BIOME_COLOR_STRENGTH.get().floatValue() * tintAmount * 1.25f);
        if (strength <= 0.001f && sandHaze <= 0.001f) {
            return;
        }
        float r = event.getRed();
        float g = event.getGreen();
        float b = event.getBlue();
        float luminance = Math.max(r, Math.max(g, b));
        // (el tinte, pero tan claro como la niebla de esta hora)
        float tr = tintR * luminance;
        float tg = tintG * luminance;
        float tb = tintB * luminance;
        event.setRed(r + (tr - r) * strength);
        event.setGreen(g + (tg - g) * strength);
        event.setBlue(b + (tb - b) * strength);
        // Neblina de arena: la niebla toma el color ocre y dorado pálido de la arena en el aire (algo más clara que la de esta hora,
        // como el polvo iluminado), sin dejar de oscurecerse de noche
        float sand = 0.75f * sandHaze;
        if (sand > 0.001f) {
            float lum = Math.max(event.getRed(), Math.max(event.getGreen(), event.getBlue())) * 1.05f;
            event.setRed(event.getRed() + (Math.min(1.0f, SAND_R * lum) - event.getRed()) * sand);
            event.setGreen(event.getGreen() + (Math.min(1.0f, SAND_G * lum) - event.getGreen()) * sand);
            event.setBlue(event.getBlue() + (Math.min(1.0f, SAND_B * lum) - event.getBlue()) * sand);
        }
    }

    // La distancia: solo la niebla del aire que se ve en el terreno (no la del cielo ni la de dentro del agua o la lava)
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        // CEGUERA y OSCURIDAD (el Warden, una poción): su niebla de pocos bloques es parte del juego y no se toca
        if (event.getCamera().getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS))) {
            return;
        }
        // DENTRO DE UNA NUBE: niebla espesa (se ve a unos INSIDE_CLOUD_SIGHT bloques), que entra y sale suave según lo metida que está la cámara
        float cloud = com.comfyghoster.comfysatmosphere.clouds.Clouds.inside();
        if (cloud > 0.001f && event.getType() == FogType.NONE) {
            float k = (float) Math.sqrt(cloud);
            float far = event.getFarPlaneDistance() + (INSIDE_CLOUD_SIGHT - event.getFarPlaneDistance()) * k;
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(event.getNearPlaneDistance() * (1.0f - k) - 2.0f * k);
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
            return;
        }
        ClientLevel level = mc.level;
        if (!active() || level == null || event.getType() != FogType.NONE || level.dimensionType().hasCeiling()) {
            return;
        }
        boolean sky = event.getMode() == FogRenderer.FogMode.FOG_SKY;
        if (!sky && event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        update(level, event.getCamera().getBlockPosition());
        float partial = (float) event.getPartialTick();
        // La distancia REAL hasta donde hay chunks: la menor entre la que da el evento y la efectiva (la del servidor puede ser menor que la
        // de tus opciones). Así la niebla nunca acaba más allá del borde de lo dibujado
        float far = Math.min(event.getFarPlaneDistance(), mc.options.getEffectiveRenderDistance() * 16.0f);
        // Bruma de mañana y de atardecer: con el sol cerca del horizonte, más espesa
        float angle = level.getTimeOfDay(partial);
        float sun = (float) Math.cos(angle * Math.PI * 2.0);
        float horizon = 1.0f - Math.min(1.0f, Math.abs(sun) * 2.2f);
        float mist = 1.0f - 0.4f * horizon * Config.FOG_MORNING_MIST.get().floatValue();
        // La lluvia y la tormenta la espesan
        float rain = 1.0f - 0.35f * level.getRainLevel(partial) - 0.2f * level.getThunderLevel(partial);
        float density = Config.FOG_DENSITY.get().floatValue();
        // Neblina de arena: hasta un 60 % más cerca (en el desierto con viento fuerte, una tormenta de arena suave)
        float sandFog = 1.0f - 0.6f * sandHaze;
        float factor = Math.max(0.15f, distance * mist * rain * sandFog / density);
        // Nunca más allá del 92 % de la distancia de renderizado: la niebla debe tapar del todo el borde cuadrado donde acaban los chunks
        // (antes podía llegar a 1,5 veces esa distancia y se veía el corte del mundo)
        // ... y siempre al menos un chunk (16 bloques) antes del borde: al final la niebla es opaca del todo y el corte queda tapado
        // (2026-12-25: antes acababa en far * factor y empezaba en un 12-50 % de eso: en un bosque al atardecer, de ~23 a ~69 bloques con 8
        // chunks, y todo lo que no estaba cerca se veía lavado y "borroso". Ahora acaba cerca del borde de lo dibujado y el bioma, la bruma
        // y la lluvia solo la acercan hasta un 45 %; lo lejano se ve nítido, con un velo de color suave)
        float thick = Math.min(1.0f, factor);
        float endMax = Math.min(far * 0.92f, far - 16.0f);
        float newFar = Math.max(24.0f, endMax * (0.55f + 0.45f * thick));
        // Cuanto más espesa, antes empieza (así hay más profundidad), pero lo cercano y lo de media distancia se ve bien
        float startFraction = Math.min(0.6f, 0.3f + 0.3f * thick);
        // ... y con arena empieza muy cerca y sube despacio: un velo fino incluso a pocos bloques, más espeso hacia el horizonte
        startFraction *= 1.0f - 0.75f * sandHaze;
        // Con DISTANT HORIZONS dibujando el terreno lejano, el borde de los chunks ya no se ve (detrás están sus LOD): la niebla se mide
        // sobre su distancia y la suya acaba igual (DistantHorizonsFog)
        float lod = DistantHorizonsFog.lodDistance();
        // (menos con la niebla de un jefe, el Wither por ejemplo: esa tiene que verse cerca)
        if (lod > far && !mc.gui.getBossOverlay().shouldCreateWorldFog()) {
            newFar = Math.max(24.0f, lod * 0.92f * (0.55f + 0.45f * thick));
            DistantHorizonsFog.apply(newFar * startFraction, newFar, lod);
        }
        event.setFarPlaneDistance(newFar);
        // El cielo acompaña: su niebla acaba a la misma distancia, así en el horizonte el cielo se funde con el mismo color que la niebla
        // del terreno y no queda una franja de otro color donde se adivine el borde
        event.setNearPlaneDistance(sky ? 0.0f : newFar * startFraction);
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }
}
