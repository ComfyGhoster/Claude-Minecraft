package com.comfyghoster.comfysatmosphere.sky;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.GpuCost;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;

import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;

// LO QUE SE DIBUJA AL ACABAR EL CIELO (LevelRendererSkyMixin, al final de renderSky), encima del sol, la luna y las estrellas:
//  - AURORAS (en el espacio del mundo: no giran con las estrellas): alguna noche, más en biomas fríos; tres tipos y cuatro paletas,
//    elegidos por el número de la noche (todos los jugadores ven la misma). Se mueven, ondulan y laten
//  - CIELO FANTASIOSO (opción fantasySky): planetas pixelados a gran escala que salen y se ponen con el cielo, cada uno con su órbita
//    lenta propia; los cercanos enormes (bandas, cráteres, anillos, atmósfera), los lejanos pequeños y tenues. De día, tenues
//  - ESTRELLAS FUGACES de vez en cuando y, en la LLUVIA DE METEOROS (SkyEvents), muchas desde el mismo punto y cometas grandes
//  - LUNA DE SANGRE (LunarEvents): la luna se tiñe de rojo con un halo rojo grande
// Con lluvia o tormenta todo se apaga (las nubes lo tapan); con luna llena las auroras se ven algo menos
public final class SkyExtras {
    public static ShaderInstance auroraShader;
    public static ShaderInstance planetShader;
    public static ShaderInstance cubeShader;
    private static final float RADIUS = 100.0f;

    // Un planeta: dirección en el cielo, radio (bloques a 100 de distancia), tipo (0 gaseoso, 1 rocoso, 2 helado), anillos, pixeles por
    // radio, opacidad, colores, velocidad de su órbita propia y su semilla
    private record Planet(float x, float y, float z, float radius, int type, boolean ring, float pixels, float alpha, float[] a, float[] b,
            float[] atmo, float speed, float seed) {
    }


    // EL CATÁLOGO del cielo fantasioso: cada noche se eligen de aquí unos cuantos (3 a 7), cada uno a una distancia (tamaño, brillo) y en un
    // sitio del cielo distintos. Aquí el radio es el "normal" (a distancia media) y la dirección no se usa. Tipos del shader: 0 gaseoso,
    // 1 rocoso, 2 helado, 3 con continentes. moons = cuántas lunitas le giran alrededor
    private record Kind(float radius, int type, boolean ring, float pixels, float[] a, float[] b, float[] atmo, float speed, int moons) {
    }

    private static final Kind[] CATALOG = {
            // Gigantes gaseosos de bandas: dorado, violeta, turquesa, rosado
            new Kind(12.0f, 0, true, 12, rgb(0.95f, 0.74f, 0.47f), rgb(0.68f, 0.4f, 0.27f), rgb(1.0f, 0.78f, 0.5f), 0.25f, 2),
            new Kind(10.0f, 0, false, 11, rgb(0.66f, 0.5f, 0.9f), rgb(0.36f, 0.24f, 0.6f), rgb(0.8f, 0.6f, 1.0f), 0.3f, 1),
            new Kind(9.0f, 0, true, 10, rgb(0.45f, 0.9f, 0.85f), rgb(0.2f, 0.5f, 0.6f), rgb(0.5f, 1.0f, 0.95f), 0.35f, 0),
            new Kind(11.0f, 0, false, 11, rgb(0.98f, 0.6f, 0.72f), rgb(0.7f, 0.32f, 0.45f), rgb(1.0f, 0.7f, 0.8f), 0.28f, 3),
            // Rocosos: gris lunar, rojo marciano, desierto de arena
            new Kind(4.0f, 1, false, 6, rgb(0.62f, 0.56f, 0.52f), rgb(0.34f, 0.3f, 0.28f), rgb(0.8f, 0.75f, 0.7f), 0.8f, 0),
            new Kind(5.0f, 1, false, 6, rgb(0.85f, 0.4f, 0.3f), rgb(0.55f, 0.22f, 0.18f), rgb(1.0f, 0.5f, 0.4f), 0.7f, 1),
            new Kind(5.5f, 1, false, 7, rgb(0.95f, 0.82f, 0.55f), rgb(0.75f, 0.55f, 0.3f), rgb(1.0f, 0.9f, 0.6f), 0.6f, 0),
            // Volcánico: roca casi negra con el resplandor naranja de la lava en la atmósfera
            new Kind(5.0f, 1, false, 7, rgb(0.25f, 0.12f, 0.1f), rgb(0.95f, 0.35f, 0.08f), rgb(1.0f, 0.45f, 0.1f), 0.5f, 0),
            // Helados: azul hielo y blanco con casquetes; cristalino violeta con anillo inclinado
            new Kind(6.0f, 2, true, 8, rgb(0.62f, 0.86f, 1.0f), rgb(0.38f, 0.58f, 0.86f), rgb(0.6f, 0.9f, 1.0f), 0.5f, 1),
            new Kind(5.0f, 2, false, 7, rgb(0.92f, 0.95f, 1.0f), rgb(0.7f, 0.78f, 0.9f), rgb(0.9f, 0.95f, 1.0f), 0.55f, 0),
            new Kind(5.5f, 2, true, 8, rgb(0.78f, 0.55f, 1.0f), rgb(0.45f, 0.3f, 0.8f), rgb(0.9f, 0.7f, 1.0f), 0.45f, 2),
            // Con continentes (tierra y mar) y oceánico (casi todo mar)
            new Kind(7.0f, 3, false, 9, rgb(0.36f, 0.66f, 0.3f), rgb(0.14f, 0.34f, 0.72f), rgb(0.55f, 0.8f, 1.0f), 0.45f, 1),
            new Kind(6.5f, 3, false, 9, rgb(0.2f, 0.5f, 0.75f), rgb(0.08f, 0.25f, 0.6f), rgb(0.5f, 0.8f, 1.0f), 0.5f, 0),
            // Selvático (verde oscuro) y binario: dos planetas juntos (el segundo se pinta al lado)
            new Kind(6.0f, 3, false, 8, rgb(0.2f, 0.5f, 0.2f), rgb(0.1f, 0.3f, 0.35f), rgb(0.5f, 0.9f, 0.6f), 0.5f, 0),
            new Kind(4.5f, 1, false, 6, rgb(0.8f, 0.7f, 0.95f), rgb(0.5f, 0.4f, 0.7f), rgb(0.85f, 0.75f, 1.0f), 0.9f, -1) };

    // Los planetas de esta noche (se eligen una vez por noche: iguales para todos, porque salen del número de la noche)
    private static long tonightIndex = Long.MIN_VALUE;
    private static Planet[] tonight = new Planet[0];
    private static int[] tonightMoons = new int[0];

    private static void chooseTonight(long night) {
        if (night == tonightIndex) {
            return;
        }
        tonightIndex = night;
        int count = 3 + (int) (LunarEvents.hash(night, 0x9A1) * 5.0);
        java.util.List<Planet> list = new java.util.ArrayList<>();
        java.util.List<Integer> moons = new java.util.ArrayList<>();
        boolean[] used = new boolean[CATALOG.length];
        for (int i = 0; i < count; i++) {
            int k = (int) (LunarEvents.hash(night, 0x9B0 + i) * CATALOG.length) % CATALOG.length;
            while (used[k]) {
                k = (k + 1) % CATALOG.length;
            }
            used[k] = true;
            Kind c = CATALOG[k];
            // Su sitio en el cielo (por encima del horizonte casi siempre) y su DISTANCIA de esta noche: de 0,35 (lejos, pequeño y tenue)
            // a 1,7 (cerca, enorme)
            double yaw = LunarEvents.hash(night, 0x9C0 + i) * Math.PI * 2.0;
            double up = 0.15 + 0.8 * LunarEvents.hash(night, 0x9D0 + i);
            float dist = (float) (0.35 + 1.35 * Math.pow(LunarEvents.hash(night, 0x9E0 + i), 1.6));
            float x = (float) (Math.cos(yaw) * Math.sqrt(1.0 - up * up));
            float z = (float) (Math.sin(yaw) * Math.sqrt(1.0 - up * up));
            float seed = (float) (LunarEvents.hash(night, 0x9F0 + i) * 10.0);
            float alpha = Math.min(1.0f, 0.45f + 0.45f * dist);
            list.add(new Planet(x, (float) -up, z, c.radius() * dist, c.type(), c.ring(), Math.max(4.0f, c.pixels() * (0.6f + 0.5f * dist)),
                    alpha, c.a(), c.b(), c.atmo(), c.speed(), seed));
            moons.add(c.moons());
        }
        // Del más pequeño al más grande: los cercanos se dibujan los últimos y tapan a los lejanos
        Integer[] order = new Integer[list.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        java.util.Arrays.sort(order, (p, q) -> Float.compare(list.get(p).radius(), list.get(q).radius()));
        tonight = new Planet[order.length];
        tonightMoons = new int[order.length];
        for (int i = 0; i < order.length; i++) {
            tonight[i] = list.get(order[i]);
            tonightMoons[i] = moons.get(order[i]);
        }
    }

    private static final float[][] AURORA_LOW = { rgb(0.2f, 1.0f, 0.45f), rgb(0.2f, 0.9f, 1.0f), rgb(0.3f, 1.0f, 0.4f), rgb(1.0f, 0.35f, 0.6f) };
    private static final float[][] AURORA_HIGH = { rgb(0.6f, 0.25f, 1.0f), rgb(1.0f, 0.35f, 0.7f), rgb(0.2f, 0.75f, 1.0f), rgb(0.5f, 0.3f, 1.0f) };

    // Las estelas que cruzan el cielo ahora mismo (en el espacio del mundo)
    static final class Streak {
        Vector3f dir;
        Vector3f vel;
        float age;
        float life;
        float size;
    }

    static final List<Streak> STREAKS = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static long lastNanos;
    // Fase de giro de la luna y los planetas (segundos "de giro", ya multiplicados por la velocidad de los ajustes)
    private static float spin;

    private SkyExtras() {
    }

    private static float[] rgb(float r, float g, float b) {
        return new float[] { r, g, b };
    }

    // ¿Se puede dibujar ahora lo nuestro del cielo? Lo miran render y moonActive / sunActive: si render no va a dibujar la luna y el sol, no
    // se le quitan los suyos a Minecraft (antes, con la cámara dentro del agua, no salían ni unos ni otros)
    private static boolean canDraw(ClientLevel level, Camera camera) {
        if (level == null || !Config.NIGHT_SKY.get() || IrisCompat.shaderPackInUse() || planetShader == null
                || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL || camera.getFluidInCamera() != FogType.NONE) {
            return false;
        }
        return !(camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
    }

    private static boolean canDrawNow() {
        Minecraft mc = Minecraft.getInstance();
        return canDraw(mc.level, mc.gameRenderer.getMainCamera());
    }

    public static void render(Matrix4f frustum, Matrix4f projection, float partial, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!canDraw(level, camera)) {
            return;
        }
        long nanos = System.nanoTime();
        float dt = lastNanos == 0L ? 0.0f : Math.min(0.1f, (nanos - lastNanos) / 1.0e9f);
        lastNanos = nanos;
        // El giro de la luna y los planetas: una fase que se acumula (al cambiar la velocidad en los ajustes, no salta)
        spin += dt * Config.CELESTIAL_SPIN_SPEED.get().floatValue();

        // (sin cielo a la vista, nada que pintar)
        if (!com.comfyghoster.comfysatmosphere.Culling.skyVisible()) {
            return;
        }
        float night = LunarEvents.nightAmount(level, partial);
        float rain = level.getRainLevel(partial);
        float clear = (1.0f - rain) * (1.0f - 0.5f * level.getThunderLevel(partial));
        float time = (Util.getMillis() % 3_600_000L) / 1000.0f;
        // (luna de sangre o zombie: sin auroras)
        float blood = LunarEvents.eventAmount(level, partial);
        SkyEvents.Event event = SkyEvents.current(level);
        long nightIndex = LunarEvents.nightIndex(level);

        GpuCost.begin(GpuCost.SKY_EXTRAS);
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();

        // ---- Auroras
        if (Config.AURORAS.get() && auroraShader != null && night > 0.01f && clear > 0.01f && blood < 0.99f) {
            float temperature = level.getBiome(camera.getBlockPosition()).value().getBaseTemperature();
            float cold = temperature <= 0.15f ? 1.0f : temperature <= 0.6f ? 0.45f : 0.15f;
            boolean intense = event == SkyEvents.Event.INTENSE_AURORA;
            boolean tonight = intense || LunarEvents.hash(nightIndex, 0xA0A) < 0.22 + 0.65 * cold;
            if (tonight) {
                float strength = (float) (0.55 + 0.6 * LunarEvents.hash(nightIndex, 0xA0B)) * (intense ? 1.9f : 0.6f + 0.6f * cold);
                strength *= night * clear * clear * (1.0f - 0.35f * level.getMoonBrightness()) * (1.0f - blood);
                strength *= 0.75f + 0.25f * (float) Math.sin(time * 0.05);
                int type = (int) (LunarEvents.hash(nightIndex, 0xA0C) * 3.0);
                int palette = (int) (LunarEvents.hash(nightIndex, 0xA0D) * AURORA_LOW.length);
                RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
                auroraShader.setDefaultUniforms(VertexFormat.Mode.QUADS, frustum, projection, mc.getWindow());
                auroraShader.safeGetUniform("Aurora").set(strength, type, time, (float) LunarEvents.hash(nightIndex, 0xA0E));
                float[] lo = AURORA_LOW[palette];
                float[] hi = AURORA_HIGH[palette];
                auroraShader.safeGetUniform("ColorLow").set(lo[0], lo[1], lo[2]);
                auroraShader.safeGetUniform("ColorHigh").set(hi[0], hi[1], hi[2]);
                NightSky.drawCube(auroraShader);
            }
        }

        // ---- El cielo que gira (como el sol y la luna)
        float tod = level.getTimeOfDay(partial);
        Matrix4f skyView = new Matrix4f(frustum).rotate(Axis.YP.rotationDegrees(-90.0f)).rotate(Axis.XP.rotationDegrees(tod * 360.0f));
        float upY = (float) Math.cos(tod * Math.PI * 2.0);
        float upZ = (float) -Math.sin(tod * Math.PI * 2.0);

        // ---- La LUNA-CUBO (sustituye a la de Minecraft: LevelRendererSkyMixin deja de dibujarla), con su fase, su color y su halo según
        // el evento lunar de la noche
        if (moonActive()) {
            drawMoon(level, skyView, projection, upY, upZ, rain, time, partial);
        } else if (blood > 0.001f) {
            // (sin luna-cubo: al menos el halo del evento alrededor de la luna de Minecraft: rojo o, en luna zombie, verde)
            float[] halo = LunarEvents.moonHalo(level);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            drawQuad(skyView, projection, upY, upZ, new Vector3f(0.0f, -1.0f, 0.0f), 0.0f, 70.0f, 70.0f, 1.0f, 1.0f, 4, false, 8,
                    blood * 0.75f * (1.0f - 0.5f * rain), rgb(1, 1, 1), rgb(1, 1, 1), halo, new Vector3f(0, 0, 1), 0.0f);
        }

        // ---- El SOL-CUBO (sustituye al de Minecraft, como la luna)
        if (sunActive()) {
            drawSun(skyView, projection, upY, upZ, rain);
        }

        // ---- Cielo fantasioso: los planetas-cubo
        if (Config.FANTASY_SKY.get() && cubeShader != null) {
            drawPlanets(level, skyView, projection, upY, upZ, night, rain, event, time, partial);
        }
        // (las estelas y los cometas son cuadrados de una cara: sin descartar caras)
        RenderSystem.disableCull();

        // ---- Cometas grandes (lluvia de meteoros), lentos, con su cola
        boolean shower = event == SkyEvents.Event.METEOR_SHOWER;
        if (shower && night > 0.01f && clear > 0.01f) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            for (int i = 0; i < 2; i++) {
                double h1 = LunarEvents.hash(nightIndex, 0xC0 + i);
                double h2 = LunarEvents.hash(nightIndex, 0xD0 + i);
                Vector3f dir = new Vector3f((float) (h1 - 0.5) * 1.6f, 0.4f + (float) h2, (float) (h2 - 0.5) * 1.4f + (i == 0 ? 0.5f : -0.5f))
                        .normalize();
                dir.rotateX((float) (time * 0.0015));
                float spin = (float) (LunarEvents.hash(nightIndex, 0xE0 + i) * Math.PI * 2.0);
                drawComet(skyView, projection, upY, upZ, dir, spin, 2.2f - i * 0.6f, night * clear * 0.95f, rgb(0.55f, 0.85f, 1.0f));
            }
        }

        // ---- Estrellas fugaces (y la lluvia de meteoros)
        float rate = 0.0f;
        if (night > 0.5f && clear > 0.3f) {
            if (Config.SHOOTING_STARS.get()) {
                rate += 1.0f / 16.0f;
            }
            if (shower) {
                rate += 1.8f;
            }
        }
        if (dt > 0.0f && RANDOM.nextFloat() < rate * dt) {
            spawn(shower, nightIndex);
        }
        if (!STREAKS.isEmpty()) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            Iterator<Streak> it = STREAKS.iterator();
            while (it.hasNext()) {
                Streak s = it.next();
                s.age += dt;
                if (s.age >= s.life) {
                    it.remove();
                    continue;
                }
                float progress = s.age / s.life;
                Vector3f now = new Vector3f(s.dir).add(new Vector3f(s.vel).mul(progress * 0.3f)).normalize();
                float fade = (float) Math.sin(Math.PI * progress) * clear;
                // (en el espacio del mundo: sin el giro del cielo; el "arriba" es Y)
                Vector3f back = new Vector3f(s.vel).negate();
                drawOriented(frustum, projection, 1.0f, 0.0f, now, back, s.size, fade, rgb(0.8f, 0.9f, 1.0f));
            }
        }

        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        GpuCost.end(GpuCost.SKY_EXTRAS);
    }

    // LOS PLANETAS-CUBO: cada uno es un cubo de 6 caras (como un bloque gigante) que gira despacio sobre sí mismo, con su halo de
    // atmósfera detrás y, si tiene, un anillo plano inclinado (la mitad de detrás antes del cubo y la de delante después). Sin
    // profundidad (el cielo no la usa): las caras de detrás se descartan (culling) y los planetas se dibujan del pequeño al grande
    private static void drawPlanets(ClientLevel level, Matrix4f skyView, Matrix4f projection, float upY, float upZ, float night, float rain,
            SkyEvents.Event event, float time, float partial) {
        float opacity = (0.3f + 0.7f * night) * (1.0f - 0.85f * rain);
        if (opacity <= 0.01f) {
            return;
        }
        float align = event == SkyEvents.Event.PLANET_ALIGNMENT ? night : 0.0f;
        double days = (level.getDayTime() + partial) / 24000.0;
        // Los de esta noche. Se cambian a mediodía (cuando cambia el número de la noche): alrededor de ese momento se apagan y se encienden
        // poco a poco, para que nunca salten
        chooseTonight(LunarEvents.nightIndex(level));
        double phase = Math.floorMod(level.getDayTime() - 6000L, 24000L) + partial;
        opacity *= (float) (Math.min(1.0, phase / 1500.0) * Math.min(1.0, (24000.0 - phase) / 1500.0));
        if (opacity <= 0.01f) {
            return;
        }
        Planet[] planets = tonight;
        for (int i = 0; i < planets.length; i++) {
            Planet p = planets[i];
            Vector3f dir = new Vector3f(p.x, p.y, p.z).normalize();
            // Su órbita propia: gira despacio alrededor de un eje suyo
            Vector3f axis = new Vector3f((float) Math.sin(p.seed), 1.0f, (float) Math.cos(p.seed * 1.7)).normalize();
            dir.rotateAxis((float) (days * p.speed * 0.35 + p.seed), axis.x, axis.y, axis.z).normalize();
            if (align > 0.001f) {
                float a = -1.1f + i * 0.42f;
                Vector3f line = new Vector3f(0.42f, (float) Math.cos(a), (float) Math.sin(a)).normalize();
                dir.lerp(line, align).normalize();
            }
            Vector3f center = new Vector3f(dir).mul(RADIUS);
            float half = p.radius * 0.8f;
            // Su giro sobre sí mismo (inclinado, despacio)
            Quaternionf rot = new Quaternionf().rotateAxis(p.seed, 0.3f, 0.2f, 0.93f).rotateY(spin * 0.03f * (0.5f + p.speed));
            float alpha = p.alpha * opacity;

            // El halo de atmósfera, detrás
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            drawQuad(skyView, projection, upY, upZ, dir, 0.0f, half * 2.4f, half * 2.4f, 1.0f, 1.0f, 4, false, 8, alpha * 0.45f, p.a, p.b,
                    p.atmo, new Vector3f(0, 0, 1), 0.0f);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            if (p.ring) {
                drawRing(skyView, projection, upY, upZ, center, rot, half, p, alpha, 0.0f);
            }
            RenderSystem.enableCull();
            drawCube(skyView, projection, upY, upZ, center, rot, half, p, alpha, new Vector3f(0.0f, 1.0f, 0.0f), 0.2f);
            // Sus lunitas (cubos pequeños que le giran alrededor) o, si es binario, su compañero al lado
            int moons = tonightMoons[i];
            for (int m = 0; m < Math.abs(moons); m++) {
                float orbit = moons < 0 ? 0.0f : spin * 0.05f * (1.0f + m * 0.6f) + m * 2.1f + p.seed;
                float reach = moons < 0 ? half * 2.6f : half * (1.9f + 0.7f * m);
                Vector3f off = new Vector3f((float) Math.cos(orbit) * reach, (float) Math.sin(orbit) * reach * 0.35f, (float) Math.sin(orbit) * reach);
                rot.transform(off);
                float small = moons < 0 ? half * 0.7f : half * (0.16f + 0.06f * m);
                Planet moonP = moons < 0 ? new Planet(0, 0, 0, p.radius * 0.7f, 2, false, p.pixels * 0.7f, p.alpha, p.atmo, p.b, p.atmo,
                        p.speed, p.seed + 3.0f) : new Planet(0, 0, 0, small, 1, false, 4, p.alpha, rgb(0.7f, 0.68f, 0.65f), rgb(0.4f, 0.38f, 0.36f),
                        rgb(0.8f, 0.8f, 0.8f), 1.0f, p.seed + m);
                drawCube(skyView, projection, upY, upZ, new Vector3f(center).add(off), rot, small, moonP, alpha, new Vector3f(0.0f, 1.0f, 0.0f), 0.2f);
            }
            RenderSystem.disableCull();
            if (p.ring) {
                drawRing(skyView, projection, upY, upZ, center, rot, half, p, alpha, 1.0f);
            }
        }
        RenderSystem.enableCull();
    }

    // ¿Se dibuja la luna-cubo (y no la de Minecraft)? Lo pregunta también LevelRendererSkyMixin
    public static boolean moonActive() {
        return Config.CUBE_MOON.get() && cubeShader != null && canDrawNow();
    }

    // ¿Se dibuja el sol-cubo (y no el de Minecraft)? Lo pregunta también LevelRendererSkyMixin
    public static boolean sunActive() {
        return Config.CUBE_SUN.get() && cubeShader != null && canDrawNow();
    }

    // EL SOL-CUBO: un cubo de plasma pixelado (bandas amarillas y naranjas que se mueven despacio) que brilla por sí mismo (sin cara en
    // sombra), con las aristas encendidas y un halo cálido alrededor. Va donde Minecraft pone su sol (arriba en el cielo que gira)
    private static void drawSun(Matrix4f skyView, Matrix4f projection, float upY, float upZ, float rain) {
        Vector3f dir = new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f center = new Vector3f(dir).mul(RADIUS);
        float visible = 1.0f - 0.85f * rain;
        float[] glow = rgb(1.0f, 0.78f, 0.4f);
        // El halo (por detrás del cubo)
        RenderSystem.disableCull();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        drawQuad(skyView, projection, upY, upZ, dir, 0.0f, 60.0f, 60.0f, 1.0f, 1.0f, 4, false, 8, 0.4f * visible, rgb(1, 1, 1), rgb(1, 1, 1),
                glow, new Vector3f(0, 0, 1), 0.0f);
        // El cubo, girando despacio e inclinado para que se vean 2 o 3 caras
        // (sus bandas, muy suaves: el segundo color casi igual al primero; antes era naranja fuerte y el sol "parecía una abeja")
        Quaternionf rot = new Quaternionf().rotateX(0.55f).rotateZ(0.5f).rotateY(0.3f + spin * 0.008f);
        Planet sun = new Planet(0, 1, 0, 11.0f, 0, false, 7, 1.0f, rgb(0.95f, 0.78f, 0.38f), rgb(0.95f, 0.71f, 0.32f), glow, 0.0f,
                2.0f + spin * 0.02f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableCull();
        // (luz de fondo 1: brilla entero, todas las caras)
        drawCube(skyView, projection, upY, upZ, center, rot, 11.0f, sun, visible, new Vector3f(0.0f, 1.0f, 0.0f), 1.0f);
        RenderSystem.disableCull();
    }

    // El color de la luna (y de su halo) se acerca poco a poco al del evento lunar de la noche
    private static final float[] MOON_COLOR = { 1.0f, 1.0f, 1.0f, 0.0f, 1.0f };
    private static long moonNanos;

    // LA LUNA-CUBO: un cubo gris con mares oscuros y cráteres que gira despacio y se bambolea un poco. Su lado iluminado sigue la FASE
    // de Minecraft (0 llena, 4 nueva): la luz le llega desde la cámara en luna llena y desde detrás en luna nueva, y el terminador cruza
    // las caras del cubo. Va donde Minecraft pone su luna (abajo en el cielo que gira, enfrente del sol)
    private static void drawMoon(ClientLevel level, Matrix4f skyView, Matrix4f projection, float upY, float upZ, float rain, float time,
            float partial) {
        float[] want = LunarEvents.moonColor(level);
        long now = System.nanoTime();
        float dt = moonNanos == 0L ? 1.0f : Math.min(1.0f, (now - moonNanos) / 1.0e9f);
        moonNanos = now;
        // (unos 2 segundos para el cambio de color; la entrada de la noche ya la suaviza nightAmount)
        float k = 1.0f - (float) Math.exp(-dt / 0.7f);
        float night = LunarEvents.nightAmount(level, partial);
        for (int i = 0; i < 3; i++) {
            float target = 1.0f + (want[i] - 1.0f) * night;
            MOON_COLOR[i] += (target - MOON_COLOR[i]) * k;
        }
        MOON_COLOR[3] += (want[3] * night - MOON_COLOR[3]) * k;
        // (y su tamaño: crece al empezar el evento y vuelve a lo normal al acabar)
        MOON_COLOR[4] += (1.0f + (want[4] - 1.0f) * night - MOON_COLOR[4]) * k;

        Vector3f dir = new Vector3f(0.0f, -1.0f, 0.0f);
        Vector3f center = new Vector3f(dir).mul(RADIUS);
        float half = 9.0f * MOON_COLOR[4];
        float visible = 1.0f - 0.75f * rain;
        // Halo del color del evento (luna de sangre: rojo)
        if (MOON_COLOR[3] > 0.01f) {
            RenderSystem.disableCull();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            float[] halo = LunarEvents.moonHalo(level);
            drawQuad(skyView, projection, upY, upZ, dir, 0.0f, 60.0f * MOON_COLOR[4], 60.0f * MOON_COLOR[4], 1.0f, 1.0f, 4, false, 8, MOON_COLOR[3] * 0.8f * visible,
                    rgb(1, 1, 1), rgb(1, 1, 1), halo, new Vector3f(0, 0, 1), 0.0f);
        }
        // Giro lento y un bamboleo suave
        // (inclinado de base, para que siempre se vean 2 o 3 caras: es un cubo, no un cuadrado)
        Quaternionf rot = new Quaternionf().rotateX(0.62f + (float) Math.sin(spin * 0.3) * 0.08f).rotateZ(0.48f + (float) Math.sin(spin * 0.21 + 1.0) * 0.06f)
                .rotateY(0.7f + spin * 0.01f);
        // La luz según la fase: llena = desde la cámara (arriba del cubo en el cielo que gira), nueva = desde detrás
        int phase = level.getMoonPhase();
        double angle = phase / 8.0 * Math.PI * 2.0;
        Vector3f toCamera = new Vector3f(0.0f, 1.0f, 0.0f);
        Vector3f side = new Vector3f(0.0f, 0.0f, 1.0f);
        Vector3f light = new Vector3f(toCamera).mul((float) Math.cos(angle)).add(new Vector3f(side).mul((float) Math.sin(angle))).normalize();
        Planet moon = new Planet(0, -1, 0, 9.0f, 4, false, 9, 1.0f,
                rgb(0.86f * MOON_COLOR[0], 0.86f * MOON_COLOR[1], 0.84f * MOON_COLOR[2]),
                rgb(0.5f * MOON_COLOR[0], 0.5f * MOON_COLOR[1], 0.52f * MOON_COLOR[2]),
                rgb(0.7f * MOON_COLOR[0], 0.75f * MOON_COLOR[1], 0.85f * MOON_COLOR[2]), 0.0f, 4.4f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableCull();
        drawCube(skyView, projection, upY, upZ, center, rot, half, moon, visible, light, 0.05f);
        RenderSystem.disableCull();
    }

    // Las 6 caras: normal y dos lados (a × b = normal: así las esquinas van en sentido antihorario vistas desde fuera)
    private static final float[][][] FACES = {
            { { 1, 0, 0 }, { 0, 1, 0 }, { 0, 0, 1 } }, { { -1, 0, 0 }, { 0, 0, 1 }, { 0, 1, 0 } },
            { { 0, 1, 0 }, { 0, 0, 1 }, { 1, 0, 0 } }, { { 0, -1, 0 }, { 1, 0, 0 }, { 0, 0, 1 } },
            { { 0, 0, 1 }, { 1, 0, 0 }, { 0, 1, 0 } }, { { 0, 0, -1 }, { 0, 1, 0 }, { 1, 0, 0 } } };

    private static void drawCube(Matrix4f view, Matrix4f projection, float upY, float upZ, Vector3f center, Quaternionf rot, float half,
            Planet p, float alpha, Vector3f light, float fill) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        float[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
        Vector3f v = new Vector3f();
        Vector3f n = new Vector3f();
        for (float[][] face : FACES) {
            n.set(face[0][0], face[0][1], face[0][2]);
            rot.transform(n);
            for (float[] k : corners) {
                float lx = face[0][0] + face[1][0] * k[0] + face[2][0] * k[1];
                float ly = face[0][1] + face[1][1] * k[0] + face[2][1] * k[1];
                float lz = face[0][2] + face[1][2] * k[0] + face[2][2] * k[1];
                v.set(lx, ly, lz);
                rot.transform(v);
                buffer.addVertex(center.x + v.x * half, center.y + v.y * half, center.z + v.z * half)
                        .setColor((lx + 1.0f) * 0.5f, (ly + 1.0f) * 0.5f, (lz + 1.0f) * 0.5f, 1.0f).setNormal(n.x, n.y, n.z);
            }
        }
        var mesh = buffer.build();
        if (mesh == null) {
            return;
        }
        ShaderInstance s = cubeShader;
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, view, projection, Minecraft.getInstance().getWindow());
        s.safeGetUniform("Up").set(0.0f, upY, upZ);
        s.safeGetUniform("Planet").set((float) p.type, p.seed, p.pixels, alpha);
        s.safeGetUniform("ColorA").set(p.a[0], p.a[1], p.a[2]);
        s.safeGetUniform("ColorB").set(p.b[0], p.b[1], p.b[2]);
        s.safeGetUniform("Atmo").set(p.atmo[0], p.atmo[1], p.atmo[2]);
        // La luz: el sol, arriba en el cielo que gira; y un poco de luz de fondo para que de noche se vea entero
        s.safeGetUniform("Light").set(light.x, light.y, light.z, fill);
        s.apply();
        BufferUploader.draw(mesh);
        s.clear();
    }

    // El anillo: un cuadrado plano en el "ecuador" del cubo, del que el shader solo deja la corona. pass 0 = mitad de detrás, 1 = de delante
    private static void drawRing(Matrix4f view, Matrix4f projection, float upY, float upZ, Vector3f center, Quaternionf rot, float half,
            Planet p, float alpha, float pass) {
        Vector3f t1 = rot.transform(new Vector3f(1, 0, 0));
        Vector3f t2 = rot.transform(new Vector3f(0, 0, 1));
        float size = half * 2.2f;
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
        for (float[] k : corners) {
            buffer.addVertex(center.x + (t1.x * k[0] + t2.x * k[1]) * size, center.y + (t1.y * k[0] + t2.y * k[1]) * size,
                    center.z + (t1.z * k[0] + t2.z * k[1]) * size).setUv(k[0] * 2.2f, k[1] * 2.2f);
        }
        setPlanetUniforms(view, projection, upY, upZ, 6, false, p.pixels * 1.5f, alpha * 0.9f, p.a, p.b, p.atmo, new Vector3f(0, 0, 1), p.seed);
        planetShader.safeGetUniform("Ring").set(center.x, center.y, center.z, pass);
        draw(buffer);
    }

    static void spawn(boolean shower, long nightIndex) {
        if (STREAKS.size() > 40) {
            return;
        }
        Streak s = new Streak();
        s.dir = new Vector3f(RANDOM.nextFloat() * 2 - 1, 0.25f + RANDOM.nextFloat() * 0.7f, RANDOM.nextFloat() * 2 - 1).normalize();
        Vector3f v;
        if (shower) {
            // Todas desde el mismo punto del cielo (el radiante de esa noche)
            Vector3f radiant = new Vector3f((float) LunarEvents.hash(nightIndex, 0xF1) * 2 - 1, 0.8f, (float) LunarEvents.hash(nightIndex, 0xF2) * 2 - 1)
                    .normalize();
            v = new Vector3f(s.dir).sub(radiant);
        } else {
            v = new Vector3f(RANDOM.nextFloat() * 2 - 1, -0.6f, RANDOM.nextFloat() * 2 - 1);
        }
        // Tangente al cielo en ese punto
        v.sub(new Vector3f(s.dir).mul(v.dot(s.dir)));
        if (v.lengthSquared() < 1.0e-4f) {
            return;
        }
        s.vel = v.normalize();
        s.life = 0.5f + RANDOM.nextFloat() * 0.8f;
        s.size = 0.45f + RANDOM.nextFloat() * 0.35f;
        STREAKS.add(s);
    }

    // Un cometa: la cabeza en "dir" y la cola hacia "spin" (en el cielo que gira)
    private static void drawComet(Matrix4f view, Matrix4f projection, float upY, float upZ, Vector3f dir, float spin, float size, float alpha,
            float[] color) {
        float[] t1 = new float[3];
        float[] t2 = new float[3];
        NightSky.tangents(dir.x, dir.y, dir.z, Math.cos(spin), Math.sin(spin), t1, t2);
        drawStrip(view, projection, upY, upZ, dir, new Vector3f(t1[0], t1[1], t1[2]), new Vector3f(t2[0], t2[1], t2[2]), size, alpha, color, 7.0f);
    }

    // Una estela en el espacio del mundo: la cola hacia "back"
    private static void drawOriented(Matrix4f view, Matrix4f projection, float upY, float upZ, Vector3f dir, Vector3f back, float size, float alpha,
            float[] color) {
        Vector3f t2 = new Vector3f(dir).cross(back).normalize();
        drawStrip(view, projection, upY, upZ, dir, back, t2, size, alpha, color, 3.0f);
    }

    private static void drawStrip(Matrix4f view, Matrix4f projection, float upY, float upZ, Vector3f dir, Vector3f t1, Vector3f t2, float size,
            float alpha, float[] color, float pixels) {
        float u0 = -1.0f;
        float u1 = 12.0f;
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float[][] corners = { { u0, -1 }, { u1, -1 }, { u1, 1 }, { u0, 1 } };
        Vector3f c = new Vector3f(dir).mul(RADIUS);
        for (float[] k : corners) {
            buffer.addVertex(c.x + t1.x * k[0] * size + t2.x * k[1] * size, c.y + t1.y * k[0] * size + t2.y * k[1] * size,
                    c.z + t1.z * k[0] * size + t2.z * k[1] * size).setUv(k[0], k[1]);
        }
        setPlanetUniforms(view, projection, upY, upZ, 3, false, pixels, alpha, color, color, color, new Vector3f(0, 0, 1), 0.0f);
        draw(buffer);
    }

    // Un cuadrado mirando a la cámara en "dir", girado "spin", de medio tamaño (s1, s2) en bloques; la textura va de -u a u
    private static void drawQuad(Matrix4f view, Matrix4f projection, float upY, float upZ, Vector3f dir, float spin, float s1, float s2,
            float u1, float u2, int type, boolean ring, float pixels, float alpha, float[] a, float[] b, float[] atmo, Vector3f light, float seed) {
        if (alpha <= 0.001f) {
            return;
        }
        float[] t1 = new float[3];
        float[] t2 = new float[3];
        NightSky.tangents(dir.x, dir.y, dir.z, Math.cos(spin), Math.sin(spin), t1, t2);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
        float cx = dir.x * RADIUS;
        float cy = dir.y * RADIUS;
        float cz = dir.z * RADIUS;
        for (float[] k : corners) {
            buffer.addVertex(cx + t1[0] * k[0] * s1 + t2[0] * k[1] * s2, cy + t1[1] * k[0] * s1 + t2[1] * k[1] * s2,
                    cz + t1[2] * k[0] * s1 + t2[2] * k[1] * s2).setUv(k[0] * u1, k[1] * u2);
        }
        // La luz en el espacio del cuadrado: x e y sobre él, z hacia la cámara (la cámara está en el centro: hacia -dir)
        Vector3f local = new Vector3f(light.x * t1[0] + light.y * t1[1] + light.z * t1[2], light.x * t2[0] + light.y * t2[1] + light.z * t2[2],
                -(light.x * dir.x + light.y * dir.y + light.z * dir.z));
        if (type >= 4) {
            local.set(0, 0, 1);
        }
        setPlanetUniforms(view, projection, upY, upZ, type, ring, pixels, alpha, a, b, atmo, local, seed);
        draw(buffer);
    }

    private static void setPlanetUniforms(Matrix4f view, Matrix4f projection, float upY, float upZ, int type, boolean ring, float pixels,
            float alpha, float[] a, float[] b, float[] atmo, Vector3f light, float seed) {
        ShaderInstance s = planetShader;
        s.setDefaultUniforms(VertexFormat.Mode.QUADS, view, projection, Minecraft.getInstance().getWindow());
        s.safeGetUniform("Up").set(0.0f, upY, upZ);
        s.safeGetUniform("Planet").set((float) type, ring ? 1.0f : 0.0f, pixels, alpha);
        s.safeGetUniform("ColorA").set(a[0], a[1], a[2]);
        s.safeGetUniform("ColorB").set(b[0], b[1], b[2]);
        s.safeGetUniform("Atmo").set(atmo[0], atmo[1], atmo[2]);
        s.safeGetUniform("Light").set(light.x, light.y, light.z, seed);
    }

    private static void draw(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh == null) {
            return;
        }
        planetShader.apply();
        BufferUploader.draw(mesh);
        planetShader.clear();
    }
}
