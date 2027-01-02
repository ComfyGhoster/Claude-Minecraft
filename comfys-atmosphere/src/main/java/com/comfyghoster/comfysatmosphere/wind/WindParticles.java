package com.comfyghoster.comfysatmosphere.wind;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

// LAS ESTELAS DE VIENTO Y EL POLVO de Comfy's Atmosphere (opciones windStreaks y windDust). Se dibujan aquí mismo (como el humo de
// los incendios), sin partículas de Minecraft:
//  - ESTELAS: líneas finas, blanquecinas y semitransparentes que cruzan el aire cerca de ti en la dirección del viento (la misma de la
//    hierba: Wind). Cada una es una CINTA que sigue una trayectoria calculada con una fórmula (no guarda posiciones: así se dibuja suave
//    a cualquier número de fotogramas por segundo): avanza con el viento, ondula de lado y arriba-abajo y, algunas, dan un RIZO (una
//    vuelta completa en el plano vertical). Nace en un punto, se estira, viaja y su cola alcanza a la cabeza: así "se dibuja" y "se
//    borra" sola, más fina y transparente en los extremos. Pocas a la vez; más con viento fuerte y en tormenta.
//  - POLVO: motas pequeñas y tenues flotando que derivan con el viento. Más en biomas secos (desierto, sabana, badlands), algo doradas
//    y más brillantes a contraluz (mirando hacia el sol); casi nada con lluvia.
// Nada de esto sale bajo techo, bajo tierra, bajo el agua, en el Nether ni en el End. La cantidad sigue al preajuste de gráficos
public final class WindParticles {
    private static final ResourceLocation TEXTURE = ComfysAtmosphere.id("dynamic/wind_particles");
    private static final RandomSource RANDOM = RandomSource.create();
    // Máximos con la cantidad 1,0 (el preajuste Medio): se multiplican por windStreaksAmount / windDustAmount
    private static final int STREAKS = 6;
    private static final int MOTES = 45;
    // Cuántos trozos tiene cada cinta (más = curvas más suaves)
    private static final int SEGMENTS = 28;
    private static final List<Streak> STREAK_LIST = new ArrayList<>();
    private static final List<Mote> MOTE_LIST = new ArrayList<>();
    private static DynamicTexture texture;
    // Lo que cambia despacio: se mira cada segundo
    private static boolean dryBiome;
    private static int slowTicks;
    // La neblina de arena del bioma ahora mismo (0 a 1, ver AtmosphereFog.sandHaze)
    private static float sand;
    // Solo para las pruebas (DevTests): las nacidas en total
    public static int spawnedStreaks;
    public static int spawnedMotes;

    // Una estela. Su posición en cada momento sale de position(t): el punto de salida, la dirección del viento al nacer y unas ondas
    private static final class Streak {
        double x0;
        double y0;
        double z0;
        // Dirección (horizontal) en la que avanza y su perpendicular
        double fx;
        double fz;
        float speed;
        // Ondas: de lado y arriba-abajo (amplitud en bloques, velocidad y fase)
        float sideAmp;
        float sideFreq;
        float sidePhase;
        float upAmp;
        float upFreq;
        float upPhase;
        float rise;
        // El rizo (si loopLen > 0): empieza en loopStart, dura loopLen ticks, radio loopRadius
        float loopStart;
        float loopLen;
        float loopRadius;
        // Vida: la cabeza avanza durante headLife ticks; la cola va "trail" ticks por detrás
        int age;
        float headLife;
        float trail;
        float width;
        float alpha;
        float r;
        float g;
        float b;
    }

    private static final class Mote {
        double x;
        double y;
        double z;
        double ox;
        double oy;
        double oz;
        double vx;
        double vy;
        double vz;
        int age;
        int life;
        float size;
        float alpha;
        float r;
        float g;
        float b;
        float phase;
        // Granos de arena (personalidad del desierto): van mucho más deprisa con el viento, bajos y pequeños
        boolean sand;
        float speed = 1.0f;
    }

    private WindParticles() {
    }

    public static int streakCount() {
        return STREAK_LIST.size();
    }

    public static int moteCount() {
        return MOTE_LIST.size();
    }

    public static void clear() {
        STREAK_LIST.clear();
        MOTE_LIST.clear();
    }

    // ---- Cada tick

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 cam = camera.getPosition();
        boolean sky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
        boolean water = camera.getFluidInCamera() != FogType.NONE;
        // Al aire libre: el cielo se ve desde la cabeza (o casi: un árbol encima no cuenta como techo si hay luz del cielo de sobra)
        BlockPos head = BlockPos.containing(cam);
        boolean outdoors = sky && !water && (level.canSeeSky(head) || level.getBrightness(LightLayer.SKY, head) >= 13);
        if (++slowTicks % 20 == 1) {
            Biome biome = level.getBiome(head).value();
            dryBiome = !biome.hasPrecipitation() && biome.getBaseTemperature() > 1.0f;
        }
        float daylight = level.getSkyDarken(1.0f);
        sand = com.comfyghoster.comfysatmosphere.fog.AtmosphereFog.sandHaze();
        float strength = Wind.strength(level, cam, 1.0f);
        float storm = level.getThunderLevel(1.0f);
        float rain = level.getRainLevel(1.0f);
        Vec3 dir = Wind.direction(level, 1.0f);

        // Las estelas que hay: envejecen y se van al acabar (la cola ha alcanzado a la cabeza)
        STREAK_LIST.removeIf(s -> ++s.age > s.headLife + s.trail);
        if (Config.WIND_STREAKS.get() && outdoors) {
            // Cuántas tocan: ninguna con calma, todas con viento fuerte; la tormenta añade más
            float windy = Mth.clamp((strength - 0.12f) / 0.75f, 0.0f, 1.0f);
            float target = STREAKS * Config.WIND_STREAKS_AMOUNT.get().floatValue() * (windy * (1.0f + storm * 0.8f + sand * 0.6f) + rain * 0.15f);
            if (STREAK_LIST.size() < target && RANDOM.nextFloat() < 0.12f + 0.25f * windy) {
                spawnStreak(level, camera, dir, strength, storm, daylight);
            }
        }
        if (!Config.WIND_STREAKS.get()) {
            STREAK_LIST.clear();
        }

        // El polvo: se mueve con el viento (que cambia poco a poco) y un pequeño temblor
        double drift = 0.012 + 0.05 * strength;
        for (Mote m : MOTE_LIST) {
            m.ox = m.x;
            m.oy = m.y;
            m.oz = m.z;
            m.age++;
            m.vx += (dir.x * drift * m.speed - m.vx) * (m.sand ? 0.15 : 0.04) + (RANDOM.nextDouble() - 0.5) * 0.002;
            m.vz += (dir.z * drift * m.speed - m.vz) * (m.sand ? 0.15 : 0.04) + (RANDOM.nextDouble() - 0.5) * 0.002;
            m.vy += (Math.sin((m.age + m.phase) * 0.07) * 0.004 - m.vy) * 0.05;
            m.x += m.vx;
            m.y += m.vy;
            m.z += m.vz;
        }
        MOTE_LIST.removeIf(m -> m.age >= m.life);
        if (Config.WIND_DUST.get() && outdoors) {
            float amount = Config.WIND_DUST_AMOUNT.get().floatValue() * (dryBiome ? 2.0f : 1.0f) * (1.0f - 0.8f * rain);
            // De noche apenas se ve: menos motas
            amount *= 0.35f + 0.65f * Mth.clamp((daylight - 0.2f) / 0.8f, 0.0f, 1.0f);
            int target = Math.round(MOTES * amount);
            // Con la personalidad del desierto: además, granos de arena y tierra que arrastra el viento (más con más neblina de arena)
            target += Math.round(MOTES * 2.2f * sand * Config.WIND_DUST_AMOUNT.get().floatValue() * (1.0f - 0.8f * rain));
            for (int i = 0; i < 6 && MOTE_LIST.size() < target; i++) {
                spawnMote(level, cam, dir, drift, daylight, RANDOM.nextFloat() < sand * 0.75f);
            }
        } else if (!Config.WIND_DUST.get()) {
            MOTE_LIST.clear();
        }
    }

    private static void spawnStreak(ClientLevel level, Camera camera, Vec3 dir, float strength, float storm, float daylight) {
        Vec3 cam = camera.getPosition();
        // Delante de la cámara (hasta 75 grados a cada lado), entre 4 y 16 bloques; un poco por encima de los ojos
        float yaw = (camera.getYRot() + (RANDOM.nextFloat() - 0.5f) * 150.0f) * Mth.DEG_TO_RAD;
        double dist = 4.0 + RANDOM.nextDouble() * 12.0;
        double px = cam.x - Mth.sin(yaw) * dist;
        double pz = cam.z + Mth.cos(yaw) * dist;
        Streak s = new Streak();
        s.speed = 0.22f + 0.3f * Math.min(strength, 1.2f) + storm * 0.12f;
        s.fx = dir.x;
        s.fz = dir.z;
        s.trail = 9.0f + RANDOM.nextFloat() * 5.0f;
        s.headLife = 26.0f + RANDOM.nextFloat() * 24.0f;
        // Sale de un poco antes (a contraviento) para que cruce por donde la vas a ver
        double back = s.speed * s.headLife * 0.45;
        px -= s.fx * back;
        pz -= s.fz * back;
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(px), Mth.floor(pz));
        double py = Math.max(cam.y - 1.0 + RANDOM.nextDouble() * 5.5, ground + 0.8 + RANDOM.nextDouble() * 1.5);
        BlockPos at = BlockPos.containing(px, py, pz);
        if (!level.getBlockState(at).isAir() || !level.canSeeSky(at) || py - cam.y > 12.0) {
            return;
        }
        s.x0 = px;
        s.y0 = py;
        s.z0 = pz;
        s.sideAmp = 0.4f + RANDOM.nextFloat() * 0.7f;
        s.sideFreq = 0.12f + RANDOM.nextFloat() * 0.1f;
        s.sidePhase = RANDOM.nextFloat() * Mth.TWO_PI;
        s.upAmp = 0.2f + RANDOM.nextFloat() * 0.35f;
        s.upFreq = 0.14f + RANDOM.nextFloat() * 0.1f;
        s.upPhase = RANDOM.nextFloat() * Mth.TWO_PI;
        s.rise = (RANDOM.nextFloat() - 0.4f) * 0.012f;
        // Una de cada tres da un rizo, a mitad de camino
        if (RANDOM.nextFloat() < 0.33f) {
            s.loopLen = 11.0f + RANDOM.nextFloat() * 6.0f;
            s.loopStart = s.headLife * (0.25f + RANDOM.nextFloat() * 0.3f);
            s.loopRadius = 0.55f + RANDOM.nextFloat() * 0.45f;
        }
        s.width = 0.1f + RANDOM.nextFloat() * 0.06f;
        s.alpha = 0.5f + RANDOM.nextFloat() * 0.2f;
        // Su color: blanco con la luz del cielo (de noche, gris azulado y muy tenue)
        float day = Mth.clamp((daylight - 0.2f) / 0.8f, 0.0f, 1.0f);
        float light = 0.25f + 0.75f * day;
        s.r = light * (0.93f + 0.07f * day);
        s.g = light * (0.96f + 0.04f * day);
        s.b = light;
        s.alpha *= 0.45f + 0.55f * day;
        // En el desierto (con neblina de arena), algunas estelas van cargadas de arena: color ocre pálido y algo más visibles
        if (RANDOM.nextFloat() < sand * 0.6f) {
            s.r = light * 0.95f;
            s.g = light * 0.82f;
            s.b = light * 0.6f;
            s.alpha = Math.min(0.85f, s.alpha * 1.15f);
        }
        STREAK_LIST.add(s);
        spawnedStreaks++;
    }

    private static void spawnMote(ClientLevel level, Vec3 cam, Vec3 dir, double drift, float daylight, boolean grain) {
        double a = RANDOM.nextDouble() * Math.PI * 2.0;
        double r = 1.5 + RANDOM.nextDouble() * 10.0;
        double x = cam.x + Math.cos(a) * r;
        double z = cam.z + Math.sin(a) * r;
        // (los granos de arena, cerca del suelo: entre los pies y un poco por encima de la cabeza; salen a contraviento para cruzar)
        double y = grain ? cam.y - 1.7 + RANDOM.nextDouble() * 2.6 : cam.y - 1.8 + RANDOM.nextDouble() * 4.5;
        if (grain) {
            x -= dir.x * 6.0;
            z -= dir.z * 6.0;
        }
        BlockPos at = BlockPos.containing(x, y, z);
        if (!level.getBlockState(at).isAir() || level.getBrightness(LightLayer.SKY, at) < 10) {
            return;
        }
        Mote m = new Mote();
        m.x = m.ox = x;
        m.y = m.oy = y;
        m.z = m.oz = z;
        m.vx = dir.x * drift;
        m.vz = dir.z * drift;
        m.life = 90 + RANDOM.nextInt(110);
        m.size = 0.022f + RANDOM.nextFloat() * 0.03f;
        m.alpha = 0.35f + RANDOM.nextFloat() * 0.3f;
        m.phase = RANDOM.nextFloat() * 100.0f;
        float day = Mth.clamp((daylight - 0.2f) / 0.8f, 0.0f, 1.0f);
        float light = 0.3f + 0.7f * day;
        // Cálido; arena en los biomas secos
        m.r = light;
        m.g = light * (dryBiome ? 0.88f : 0.95f);
        m.b = light * (dryBiome ? 0.68f : 0.85f);
        if (grain) {
            // Un grano de arena o de tierra: pequeño, más opaco, de ocre claro a tierra tostada, rápido y de vida corta
            m.sand = true;
            m.speed = 4.0f + RANDOM.nextFloat() * 3.0f;
            m.vx = dir.x * drift * m.speed;
            m.vz = dir.z * drift * m.speed;
            m.life = 35 + RANDOM.nextInt(40);
            m.size = 0.02f + RANDOM.nextFloat() * 0.02f;
            m.alpha = 0.7f + RANDOM.nextFloat() * 0.25f;
            // (más oscuros que la neblina, que también es color arena: si no, no se distinguen)
            float earth = RANDOM.nextFloat();
            m.r = light * (0.78f - earth * 0.26f);
            m.g = light * (0.62f - earth * 0.24f);
            m.b = light * (0.42f - earth * 0.18f);
        }
        MOTE_LIST.add(m);
        spawnedMotes++;
    }

    // La posición de una estela en el momento t (ticks desde que nació)
    private static void position(Streak s, float t, double[] out) {
        double along = s.speed * t;
        double side = s.sideAmp * Math.sin(t * s.sideFreq + s.sidePhase) - s.sideAmp * Math.sin(s.sidePhase);
        double up = s.upAmp * Math.sin(t * s.upFreq + s.upPhase) - s.upAmp * Math.sin(s.upPhase) + s.rise * t;
        if (s.loopLen > 0.0f && t > s.loopStart) {
            // El rizo: un ángulo que va de 0 a una vuelta entera con arranque y final suaves; el punto da la vuelta en el plano vertical
            // que contiene la dirección del viento (hacia atrás arriba y vuelve), como una cinta que hace un bucle
            float k = Mth.clamp((t - s.loopStart) / s.loopLen, 0.0f, 1.0f);
            double angle = Mth.TWO_PI * (k * k * (3.0f - 2.0f * k));
            along -= s.loopRadius * Math.sin(angle);
            up += s.loopRadius * (1.0 - Math.cos(angle));
        }
        out[0] = s.x0 + s.fx * along - s.fz * side;
        out[1] = s.y0 + up;
        out[2] = s.z0 + s.fz * along + s.fx * side;
    }

    // ---- Dibujo (cada fotograma, al final del mundo, junto al humo)

    public static void render(Matrix4f modelView, Camera camera, float partialTick) {
        if ((STREAK_LIST.isEmpty() && MOTE_LIST.isEmpty()) || com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return;
        }
        float sight = com.comfyghoster.comfysatmosphere.fog.FogOnScreen.sight(camera);
        if (sight < 0.02f) {
            return;
        }
        ensureTexture();
        Vec3 c = camera.getPosition();
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int quads = 0;
        quads += drawStreaks(buffer, c, partialTick);
        quads += drawMotes(buffer, camera, c, partialTick);
        MeshData mesh = buffer.build();
        if (mesh != null) {
            // (con Ceguera u Oscuridad, transparente)
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, sight);
            BufferUploader.drawWithShader(mesh);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static int drawStreaks(BufferBuilder buffer, Vec3 c, float partialTick) {
        double[] p = new double[3];
        double[] q = new double[3];
        float[] xs = new float[SEGMENTS + 1];
        float[] ys = new float[SEGMENTS + 1];
        float[] zs = new float[SEGMENTS + 1];
        int quads = 0;
        for (Streak s : STREAK_LIST) {
            float now = s.age + partialTick;
            float headT = Math.min(now, s.headLife);
            float tailT = Math.max(0.0f, now - s.trail);
            if (headT - tailT < 0.3f) {
                continue;
            }
            // Los puntos de la cinta, de la cola a la cabeza
            for (int i = 0; i <= SEGMENTS; i++) {
                position(s, Mth.lerp(i / (float) SEGMENTS, tailT, headT), p);
                xs[i] = (float) (p[0] - c.x);
                ys[i] = (float) (p[1] - c.y);
                zs[i] = (float) (p[2] - c.z);
            }
            // Lo larga que es ahora respecto a la entera (al nacer y al borrarse es corta: más transparente)
            float grown = Mth.clamp((headT - tailT) / s.trail, 0.0f, 1.0f);
            float prevLx = 0.0f;
            float prevLy = 0.0f;
            float prevLz = 0.0f;
            for (int i = 0; i <= SEGMENTS; i++) {
                // La dirección de la cinta en este punto y el "lado" (perpendicular a ella y a la vista): así siempre se ve de cara
                int i0 = Math.max(0, i - 1);
                int i1 = Math.min(SEGMENTS, i + 1);
                float tx = xs[i1] - xs[i0];
                float ty = ys[i1] - ys[i0];
                float tz = zs[i1] - zs[i0];
                float sx = ty * zs[i] - tz * ys[i];
                float sy = tz * xs[i] - tx * zs[i];
                float sz = tx * ys[i] - ty * xs[i];
                float len = Mth.sqrt(sx * sx + sy * sy + sz * sz);
                if (len < 1.0e-6f) {
                    sx = prevLx;
                    sy = prevLy;
                    sz = prevLz;
                } else {
                    // Más fina en los extremos: un huso
                    float u = i / (float) SEGMENTS;
                    float taper = Mth.sin(u * Mth.PI);
                    float half = s.width * 0.5f * (0.25f + 0.75f * taper);
                    sx = sx / len * half;
                    sy = sy / len * half;
                    sz = sz / len * half;
                }
                if (i > 0) {
                    float u0 = (i - 1) / (float) SEGMENTS;
                    float u1 = i / (float) SEGMENTS;
                    // La cola casi invisible y la cabeza viva (como una pincelada que se desvanece hacia atrás)
                    float a0 = s.alpha * grown * fadeAlong(u0);
                    float a1 = s.alpha * grown * fadeAlong(u1);
                    int j = i - 1;
                    // (la niebla, también la de dentro de una nube, las borra)
                    a0 *= com.comfyghoster.comfysatmosphere.fog.FogOnScreen.clear(xs[j], ys[j], zs[j]);
                    a1 *= com.comfyghoster.comfysatmosphere.fog.FogOnScreen.clear(xs[i], ys[i], zs[i]);
                    buffer.addVertex(xs[j] - prevLx, ys[j] - prevLy, zs[j] - prevLz).setUv(0.75f, 0.0f).setColor(s.r, s.g, s.b, a0);
                    buffer.addVertex(xs[j] + prevLx, ys[j] + prevLy, zs[j] + prevLz).setUv(0.75f, 1.0f).setColor(s.r, s.g, s.b, a0);
                    buffer.addVertex(xs[i] + sx, ys[i] + sy, zs[i] + sz).setUv(0.75f, 1.0f).setColor(s.r, s.g, s.b, a1);
                    buffer.addVertex(xs[i] - sx, ys[i] - sy, zs[i] - sz).setUv(0.75f, 0.0f).setColor(s.r, s.g, s.b, a1);
                    quads++;
                }
                prevLx = sx;
                prevLy = sy;
                prevLz = sz;
            }
        }
        return quads;
    }

    // Lo opaca que es la cinta a lo largo (u: 0 = cola, 1 = cabeza): sube despacio desde la cola y cae rápido en la punta
    private static float fadeAlong(float u) {
        float tail = Mth.clamp(u / 0.6f, 0.0f, 1.0f);
        float tip = Mth.clamp((1.0f - u) / 0.12f, 0.0f, 1.0f);
        return tail * tail * (3.0f - 2.0f * tail) * tip;
    }

    private static int drawMotes(BufferBuilder buffer, Camera camera, Vec3 c, float partialTick) {
        if (MOTE_LIST.isEmpty()) {
            return 0;
        }
        org.joml.Vector3f left = camera.getLeftVector();
        org.joml.Vector3f up = camera.getUpVector();
        org.joml.Vector3f look = camera.getLookVector();
        // El sol (la misma cuenta que usa Minecraft para colocarlo en el cielo): a contraluz, el polvo brilla más y se dora
        ClientLevel level = Minecraft.getInstance().level;
        float sunAngle = level == null ? 0.0f : level.getSunAngle(partialTick);
        float sunX = -Mth.sin(sunAngle);
        float sunY = Mth.cos(sunAngle);
        float facing = Mth.clamp(look.x() * sunX + look.y() * sunY, 0.0f, 1.0f);
        float against = facing * facing * Mth.clamp(sunY * 3.0f + 0.3f, 0.0f, 1.0f);
        int quads = 0;
        for (Mote m : MOTE_LIST) {
            float life = (m.age + partialTick) / m.life;
            float fade = Mth.clamp(life / 0.2f, 0.0f, 1.0f) * Mth.clamp((1.0f - life) / 0.3f, 0.0f, 1.0f);
            // Un parpadeo suave, como si girara al sol
            float glint = 0.75f + 0.25f * Mth.sin((m.age + partialTick + m.phase) * 0.21f);
            float alpha = m.alpha * fade * (m.sand ? 0.95f : glint * (0.55f + 0.9f * against));
            if (alpha < 0.01f) {
                continue;
            }
            float px = (float) (Mth.lerp(partialTick, m.ox, m.x) - c.x);
            float py = (float) (Mth.lerp(partialTick, m.oy, m.y) - c.y);
            float pz = (float) (Mth.lerp(partialTick, m.oz, m.z) - c.z);
            // (las que quedan detrás de la cámara, fuera)
            if (px * look.x() + py * look.y() + pz * look.z() < -1.0f) {
                continue;
            }
            alpha *= com.comfyghoster.comfysatmosphere.fog.FogOnScreen.clear(px, py, pz);
            float half = m.size * (1.0f + 0.4f * against);
            float ax = left.x() * half;
            float ay = left.y() * half;
            float az = left.z() * half;
            float bx = up.x() * half;
            float by = up.y() * half;
            float bz = up.z() * half;
            if (m.sand) {
                // Un grano de arena volando: un trazo corto estirado en la dirección en la que va (como arena arrastrada por el viento).
                // a = a lo largo de la velocidad; b = de lado (perpendicular a ella y a la vista)
                float vx = (float) m.vx;
                float vy = (float) m.vy;
                float vz = (float) m.vz;
                float speed = Mth.sqrt(vx * vx + vy * vy + vz * vz);
                if (speed > 1.0e-4f) {
                    float stretch = half + speed * 1.6f;
                    ax = vx / speed * stretch;
                    ay = vy / speed * stretch;
                    az = vz / speed * stretch;
                    float sx = vy * pz - vz * py;
                    float sy = vz * px - vx * pz;
                    float sz = vx * py - vy * px;
                    float sl = Mth.sqrt(sx * sx + sy * sy + sz * sz);
                    if (sl > 1.0e-5f) {
                        bx = sx / sl * half * 0.8f;
                        by = sy / sl * half * 0.8f;
                        bz = sz / sl * half * 0.8f;
                    }
                }
            }
            float r = Math.min(1.0f, m.r + against * 0.15f);
            float g = Math.min(1.0f, m.g + against * 0.05f);
            float b = m.b * (1.0f - against * 0.2f);
            buffer.addVertex(px + ax - bx, py + ay - by, pz + az - bz).setUv(0.0f, 1.0f).setColor(r, g, b, alpha);
            buffer.addVertex(px - ax - bx, py - ay - by, pz - az - bz).setUv(0.5f, 1.0f).setColor(r, g, b, alpha);
            buffer.addVertex(px - ax + bx, py - ay + by, pz - az + bz).setUv(0.5f, 0.0f).setColor(r, g, b, alpha);
            buffer.addVertex(px + ax + bx, py + ay + by, pz + az + bz).setUv(0.0f, 0.0f).setColor(r, g, b, alpha);
            quads++;
        }
        return quads;
    }

    // ---- La textura (32 x 16): a la izquierda una mota redonda de bordes suaves; a la derecha, una franja que es opaca en el centro
    // y se apaga hacia arriba y hacia abajo (el corte de la cinta: así las estelas tienen el borde suave, sin dientes)

    private static void ensureTexture() {
        if (texture != null) {
            return;
        }
        NativeImage image = new NativeImage(32, 16, true);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = (x + 0.5 - 8.0) / 8.0;
                double dy = (y + 0.5 - 8.0) / 8.0;
                double d = Math.sqrt(dx * dx + dy * dy);
                double a = Mth.clamp(1.0 - d, 0.0, 1.0);
                a = a * a * (3.0 - 2.0 * a);
                image.setPixelRGBA(x, y, ((int) Math.round(a * 255.0) << 24) | 0xFFFFFF);
            }
            double v = Math.abs((y + 0.5 - 8.0) / 8.0);
            double band = Mth.clamp(1.0 - v, 0.0, 1.0);
            band = 1.0 - (1.0 - band) * (1.0 - band);
            for (int x = 16; x < 32; x++) {
                image.setPixelRGBA(x, y, ((int) Math.round(band * 255.0) << 24) | 0xFFFFFF);
            }
        }
        texture = new DynamicTexture(image);
        texture.setFilter(true, false);
        Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
    }
}
