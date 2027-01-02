package com.comfyghoster.comfysatmosphere.fire;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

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
import net.minecraft.world.phys.Vec3;

// Las COLUMNAS DE HUMO de los incendios: de cada fuego de alrededor salen bocanadas que crecen, suben cada vez más despacio y se las lleva
// el viento (que cambia de dirección poco a poco y sopla más fuerte con lluvia). Se dibujan aquí mismo, mirando siempre a la cámara, con
// una textura propia: bocanadas redondas con volumen (más claras arriba, más oscuras abajo), en píxeles como las texturas de Minecraft.
// Cada bocanada toma la luz del sitio donde está: blanca de día, oscura de noche y naranja cuando la alumbra el fuego de abajo.
// Hay un máximo de bocanadas a la vez (para que un incendio enorme o el Nether no cuesten demasiado)
public final class FireSmoke {
    private static final ResourceLocation TEXTURE = ComfysAtmosphere.id("dynamic/smoke_puffs");
    private static final int MAX = 160;
    private static final double RADIUS = 48.0;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final List<Puff> PUFFS = new ArrayList<>();
    private static final Vector3f AIR = new Vector3f();
    private static DynamicTexture texture;

    private static final class Puff {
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
        float size0;
        float size1;
        float grey;
        float roll;
        float spin;
        int variant;
        // Su color con la luz del sitio (se calcula una vez por tick)
        float r;
        float g;
        float b;
    }

    private FireSmoke() {
    }

    public static void clear() {
        PUFFS.clear();
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            PUFFS.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        float daylight = level.getSkyDarken(1.0f);
        // Mover las que hay (y quitar las que ya se han deshecho)
        PUFFS.removeIf(p -> {
            p.ox = p.x;
            p.oy = p.y;
            p.oz = p.z;
            if (++p.age >= p.life) {
                return true;
            }
            // Sube cada vez más despacio y el viento la empuja cada vez más
            p.vy *= 0.985;
            // (el mismo que mece las plantas, de bloques por segundo a bloques por tick)
            com.comfyghoster.comfysatmosphere.wind.WindField.at(p.x, p.y, p.z, AIR);
            p.vx += (AIR.x * 0.05 * 0.6 - p.vx) * 0.025;
            p.vz += (AIR.z * 0.05 * 0.6 - p.vz) * 0.025;
            p.x += p.vx;
            p.y += p.vy;
            p.z += p.vz;
            p.roll += p.spin;
            light(level, p, daylight);
            return false;
        });
        if (!Config.FIRE_SMOKE.get()) {
            PUFFS.clear();
            return;
        }
        float chance = 0.025f * Config.FIRE_SMOKE_AMOUNT.get().floatValue();
        Vec3 c = mc.gameRenderer.getMainCamera().getPosition();
        FireTracker.forEachNear(c.x, c.z, RADIUS, pos -> {
            if (PUFFS.size() < MAX && RANDOM.nextFloat() < chance && Math.abs(BlockPos.getY(pos) - c.y) < RADIUS) {
                spawn(level, pos, daylight);
            }
        });
    }

    private static void spawn(ClientLevel level, long pos, float daylight) {
        Puff p = new Puff();
        p.x = BlockPos.getX(pos) + 0.5 + (RANDOM.nextDouble() - 0.5) * 0.6;
        p.y = BlockPos.getY(pos) + 0.7;
        p.z = BlockPos.getZ(pos) + 0.5 + (RANDOM.nextDouble() - 0.5) * 0.6;
        p.ox = p.x;
        p.oy = p.y;
        p.oz = p.z;
        p.vx = (RANDOM.nextDouble() - 0.5) * 0.01;
        p.vy = 0.045 + RANDOM.nextDouble() * 0.025;
        p.vz = (RANDOM.nextDouble() - 0.5) * 0.01;
        p.life = 120 + RANDOM.nextInt(80);
        p.size0 = 0.35f + RANDOM.nextFloat() * 0.15f;
        p.size1 = 1.3f + RANDOM.nextFloat() * 0.7f;
        p.grey = 0.78f + RANDOM.nextFloat() * 0.17f;
        p.roll = RANDOM.nextInt(4) * Mth.HALF_PI;
        p.spin = (RANDOM.nextFloat() - 0.5f) * 0.01f;
        p.variant = RANDOM.nextInt(4);
        light(level, p, daylight);
        PUFFS.add(p);
    }

    // La luz del sitio: la del cielo (según la hora) algo azulada y la de bloques (el fuego) anaranjada
    private static void light(ClientLevel level, Puff p, float daylight) {
        BlockPos at = BlockPos.containing(p.x, p.y, p.z);
        float sky = level.getBrightness(LightLayer.SKY, at) / 15.0f * Mth.clamp((daylight - 0.2f) / 0.8f, 0.0f, 1.0f);
        float block = level.getBrightness(LightLayer.BLOCK, at) / 15.0f;
        block *= block;
        float ambient = 0.07f;
        p.r = p.grey * Math.min(1.0f, ambient + sky * 0.95f + block * 0.95f);
        p.g = p.grey * Math.min(1.0f, ambient + sky * 0.97f + block * 0.72f);
        p.b = p.grey * Math.min(1.0f, ambient + sky * 1.0f + block * 0.48f);
    }

    // ---- Dibujo (cada fotograma, al final del mundo: después del agua y de las partículas)

    public static void render(Matrix4f modelView, Camera camera, float partialTick) {
        // (con un shaderpack de Iris puesto, Atmosphere se aparta: como las marcas de quemado)
        if (PUFFS.isEmpty() || com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return;
        }
        float sight = com.comfyghoster.comfysatmosphere.fog.FogOnScreen.sight(camera);
        if (sight < 0.02f) {
            return;
        }
        ensureTexture();
        Vec3 c = camera.getPosition();
        // De la más lejana a la más cercana (las transparencias se mezclan bien así)
        List<Puff> sorted = new ArrayList<>(PUFFS);
        sorted.sort((a, b) -> Double.compare(distSq(b, c, partialTick), distSq(a, c, partialTick)));
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();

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
        for (Puff p : sorted) {
            float life = Mth.clamp((p.age + partialTick) / p.life, 0.0f, 1.0f);
            float grow = 1.0f - (1.0f - life) * (1.0f - life);
            float half = Mth.lerp(grow, p.size0, p.size1) * 0.5f;
            // Aparece deprisa y se deshace en la segunda mitad de su vida
            float fade = 1.0f - smooth(Mth.clamp((life - 0.45f) / 0.55f, 0.0f, 1.0f));
            float alpha = 0.7f * Math.min(1.0f, life / 0.06f) * fade;
            if (alpha < 0.01f) {
                continue;
            }
            float px = (float) (Mth.lerp(partialTick, p.ox, p.x) - c.x);
            float py = (float) (Mth.lerp(partialTick, p.oy, p.y) - c.y);
            float pz = (float) (Mth.lerp(partialTick, p.oz, p.z) - c.z);
            // (la niebla también lo borra)
            alpha *= com.comfyghoster.comfysatmosphere.fog.FogOnScreen.clear(px, py, pz);
            float cos = Mth.cos(p.roll) * half;
            float sin = Mth.sin(p.roll) * half;
            // Las esquinas, giradas por "roll" en el plano de la pantalla
            float ax = left.x() * cos + up.x() * sin;
            float ay = left.y() * cos + up.y() * sin;
            float az = left.z() * cos + up.z() * sin;
            float bx = -left.x() * sin + up.x() * cos;
            float by = -left.y() * sin + up.y() * cos;
            float bz = -left.z() * sin + up.z() * cos;
            float u0 = p.variant * 0.25f;
            float u1 = u0 + 0.25f;
            buffer.addVertex(px + ax - bx, py + ay - by, pz + az - bz).setUv(u0, 1.0f).setColor(p.r, p.g, p.b, alpha);
            buffer.addVertex(px - ax - bx, py - ay - by, pz - az - bz).setUv(u1, 1.0f).setColor(p.r, p.g, p.b, alpha);
            buffer.addVertex(px - ax + bx, py - ay + by, pz - az + bz).setUv(u1, 0.0f).setColor(p.r, p.g, p.b, alpha);
            buffer.addVertex(px + ax + bx, py + ay + by, pz + az + bz).setUv(u0, 0.0f).setColor(p.r, p.g, p.b, alpha);
        }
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

    private static double distSq(Puff p, Vec3 c, float partialTick) {
        double dx = Mth.lerp(partialTick, p.ox, p.x) - c.x;
        double dy = Mth.lerp(partialTick, p.oy, p.y) - c.y;
        double dz = Mth.lerp(partialTick, p.oz, p.z) - c.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static float smooth(float t) {
        return t * t * (3.0f - 2.0f * t);
    }

    // ---- La textura: 4 bocanadas de 32 x 32 (128 x 32). Cada una son 3 o 4 bolas que se juntan (como una coliflor); cada píxel se
    // sombrea como si fuera una esfera iluminada desde arriba, en 4 tonos (píxel art)

    private static void ensureTexture() {
        if (texture != null) {
            return;
        }
        NativeImage image = new NativeImage(128, 32, true);
        for (int v = 0; v < 4; v++) {
            paintPuff(image, v * 32, new Random(7741L + v * 97L));
        }
        texture = new DynamicTexture(image);
        Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
    }

    private static void paintPuff(NativeImage image, int ox, Random random) {
        int balls = 3 + random.nextInt(2);
        double[][] ball = new double[balls][3];
        // Una grande en el centro y otras más pequeñas alrededor
        ball[0] = new double[] { 16, 17, 10.5 };
        for (int i = 1; i < balls; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = 5.5 + random.nextDouble() * 3.5;
            ball[i] = new double[] { 16 + Math.cos(angle) * 6.5, 15 + Math.sin(angle) * 5.5, r };
        }
        // Luz desde arriba y un poco de lado
        double lx = -0.35;
        double ly = -0.75;
        double lz = 0.55;
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 32; x++) {
                double best = -1;
                double nx = 0;
                double ny = 0;
                for (double[] b : ball) {
                    double dx = (x + 0.5 - b[0]) / b[2];
                    double dy = (y + 0.5 - b[1]) / b[2];
                    double d2 = dx * dx + dy * dy;
                    if (d2 < 1.0) {
                        double nz = Math.sqrt(1.0 - d2);
                        if (nz > best) {
                            best = nz;
                            nx = dx;
                            ny = dy;
                        }
                    }
                }
                if (best < 0) {
                    image.setPixelRGBA(ox + x, y, 0);
                    continue;
                }
                double shade = 0.6 + 0.4 * Math.max(0.0, nx * lx + ny * ly + best * lz);
                // En 4 tonos, como las texturas de Minecraft
                shade = Math.round(shade * 4.0) / 4.0;
                int grey = (int) Mth.clamp(shade * 255.0, 0, 255);
                int alpha = best < 0.3 ? 150 : 235;
                image.setPixelRGBA(ox + x, y, (alpha << 24) | (grey << 16) | (grey << 8) | grey);
            }
        }
    }
}
