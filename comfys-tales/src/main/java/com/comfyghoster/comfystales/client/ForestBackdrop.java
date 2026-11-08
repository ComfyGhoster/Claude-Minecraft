package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// El fondo de la pantalla de razas: un bosque de Minecraft de fantasía al atardecer, hecho con las texturas de los bloques de
// verdad (troncos, hojas, hierba, flores, hongos) dibujadas en capas con profundidad (árboles lejanos, árboles medios y suelo
// en perspectiva) y SIN desenfoque: la lejanía se nota en el color (más oscuro y azulado), no en que se vea borroso.
// Está vivo: el viento mece las copas y dobla la hierba (con ráfagas que lo empujan más fuerte), arrastra hojas y pétalos por
// la pantalla, y entre los árboles flotan esporas brillantes, rayos de luz y mariposas luminosas; algunos hongos brillan.
// Los cuadrados de textura de cada capa se juntan en una sola pasada de dibujo para que sea ligero.
final class ForestBackdrop {
    private static ResourceLocation block(String name) {
        return ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
    }

    private static final ResourceLocation GRASS = block("grass_block_top");
    private static final ResourceLocation[] LOGS = {block("oak_log"), block("spruce_log"), block("birch_log")};
    private static final ResourceLocation[] LEAVES = {block("oak_leaves"), block("spruce_leaves"), block("birch_leaves")};
    // Plantas del suelo: hierba y helecho (grises, se tiñen de verde), flores y hongos
    private static final String[] PLANT_NAMES = {"short_grass", "fern", "short_grass", "poppy", "dandelion", "cornflower",
            "azure_bluet", "lily_of_the_valley", "red_mushroom", "brown_mushroom", "fern"};
    private static final ResourceLocation[] PLANTS = new ResourceLocation[PLANT_NAMES.length];

    static {
        for (int i = 0; i < PLANT_NAMES.length; i++) {
            PLANTS[i] = block(PLANT_NAMES[i]);
        }
    }

    private static final int OAK = 0;
    private static final int SPRUCE = 1;
    private static final int BIRCH = 2;

    // Brillo de las esporas y las mariposas
    private static final int[] MOTE_COLORS = {0xB8FFE0, 0xFFE9A8, 0xD9B8FF, 0x9FE8FF, 0xFFC8E4};
    private static final int[] PETAL_COLORS = {0x7FC15A, 0xA6D86A, 0xF2B6D2, 0xFFD98A, 0x5FA84A};
    private static final int[] BUTTERFLY_COLORS = {0x6FD6FF, 0xFFB45A, 0xC79BFF, 0xFFF08A};

    // Un árbol: dónde está (fracción del ancho), de qué tipo, cuántos bloques de tronco y qué bloques de hojas lleva
    // (posiciones relativas a la copa del tronco, en bloques)
    private static final class Tree {
        float nx;
        float depthJitter;
        int type;
        int trunk;
        float phase;
        int[] crown;
    }

    private static final class Plant {
        float nx;
        float depth;
        int kind;
        float phase;
        float size;
    }

    private static final class Mote {
        float x, y, vx, vy, life, age, phase;
        int rgb;
        boolean petal;
    }

    private static final class Butterfly {
        float baseX, baseY, speed, phase, ax, ay;
        int rgb;
    }

    private final List<Tree> far = new ArrayList<>();
    private final List<Tree> mid = new ArrayList<>();
    private final List<Plant> plants = new ArrayList<>();
    private final List<Butterfly> butterflies = new ArrayList<>();
    private final List<Mote> motes = new ArrayList<>();
    private final Random random = new Random();
    private int builtFor = -1;
    private float moteTimer;
    private float petalTimer;
    // Viento actual (0 = calma, ~1 = fuerte) y su ráfaga
    private float wind;

    // Los árboles, las plantas y las mariposas siempre salen igual (semilla fija), repartidos a lo ancho
    private void build(int w) {
        if (builtFor == w && !far.isEmpty()) {
            return;
        }
        builtFor = w;
        far.clear();
        mid.clear();
        plants.clear();
        butterflies.clear();
        Random r = new Random(20261103L);
        for (int i = 0; i < 26; i++) {
            far.add(tree(r, (i + r.nextFloat() * 0.8f) / 26.0f, true));
        }
        for (int i = 0; i < 11; i++) {
            mid.add(tree(r, (i + 0.1f + r.nextFloat() * 0.8f) / 11.0f, false));
        }
        for (int i = 0; i < 70; i++) {
            Plant p = new Plant();
            p.nx = r.nextFloat();
            p.depth = 0.08f + 0.9f * r.nextFloat() * r.nextFloat() + 0.02f;
            p.kind = r.nextInt(PLANTS.length);
            p.phase = r.nextFloat() * 6.28f;
            p.size = 0.8f + r.nextFloat() * 0.5f;
            plants.add(p);
        }
        for (int i = 0; i < 8; i++) {
            Butterfly b = new Butterfly();
            b.baseX = r.nextFloat();
            b.baseY = 0.30f + r.nextFloat() * 0.40f;
            b.speed = 0.012f + r.nextFloat() * 0.02f;
            b.phase = r.nextFloat() * 20.0f;
            b.ax = 0.03f + r.nextFloat() * 0.05f;
            b.ay = 0.03f + r.nextFloat() * 0.05f;
            b.rgb = BUTTERFLY_COLORS[r.nextInt(BUTTERFLY_COLORS.length)];
            butterflies.add(b);
        }
    }

    private static Tree tree(Random r, float nx, boolean farLayer) {
        Tree t = new Tree();
        t.nx = nx;
        t.depthJitter = r.nextFloat();
        t.phase = r.nextFloat() * 6.28f;
        float roll = r.nextFloat();
        t.type = roll < 0.45f ? OAK : roll < 0.80f ? SPRUCE : BIRCH;
        List<int[]> tiles = new ArrayList<>();
        switch (t.type) {
            case SPRUCE -> {
                t.trunk = (farLayer ? 7 : 8) + r.nextInt(3);
                // Pisos cada vez más anchos hacia abajo
                int[] widths = {1, 3, 3, 5, 5, 7};
                for (int row = 0; row < widths.length; row++) {
                    for (int x = -(widths[row] / 2); x <= widths[row] / 2; x++) {
                        if (Math.abs(x) == widths[row] / 2 && widths[row] > 3 && r.nextFloat() < 0.25f) {
                            continue;
                        }
                        tiles.add(new int[] {x, -row + 1});
                    }
                }
                // Los pisos están sobre el tronco: hay que subirlos
                for (int[] tile : tiles) {
                    tile[1] -= 1;
                }
            }
            default -> {
                t.trunk = (farLayer ? 4 : 5) + r.nextInt(3) + (t.type == BIRCH ? 1 : 0);
                int[] widths = {3, 5, 7, 5};
                for (int row = 0; row < widths.length; row++) {
                    for (int x = -(widths[row] / 2); x <= widths[row] / 2; x++) {
                        boolean edge = Math.abs(x) == widths[row] / 2;
                        if (edge && r.nextFloat() < 0.3f) {
                            continue;
                        }
                        // Fila 0 = arriba; la copa llega hasta la altura del final del tronco
                        tiles.add(new int[] {x, row - 3});
                    }
                }
            }
        }
        t.crown = new int[tiles.size() * 2];
        for (int i = 0; i < tiles.size(); i++) {
            t.crown[i * 2] = tiles.get(i)[0];
            t.crown[i * 2 + 1] = tiles.get(i)[1];
        }
        return t;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Una pasada de dibujo: muchos cuadrados de una misma textura, cada uno con su color y su inclinación arriba

    private static final class QuadBatch {
        final ResourceLocation texture;
        float[] f = new float[5 * 128];
        int[] c = new int[128];
        int n;

        QuadBatch(ResourceLocation texture) {
            this.texture = texture;
        }

        void add(float x, float y, float w, float h, float skew, int argb) {
            if (n == c.length) {
                f = Arrays.copyOf(f, f.length * 2);
                c = Arrays.copyOf(c, c.length * 2);
            }
            int i = n * 5;
            f[i] = x;
            f[i + 1] = y;
            f[i + 2] = w;
            f[i + 3] = h;
            f[i + 4] = skew;
            c[n++] = argb;
        }

        void flush(GuiGraphics g) {
            if (n == 0) {
                return;
            }
            g.flush();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            Matrix4f m = g.pose().last().pose();
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int q = 0; q < n; q++) {
                int i = q * 5;
                float x = f[i];
                float y = f[i + 1];
                float w = f[i + 2];
                float h = f[i + 3];
                float s = f[i + 4];
                b.addVertex(m, x + s, y, 0.0f).setUv(0.0f, 0.0f).setColor(c[q]);
                b.addVertex(m, x, y + h, 0.0f).setUv(0.0f, 1.0f).setColor(c[q]);
                b.addVertex(m, x + w, y + h, 0.0f).setUv(1.0f, 1.0f).setColor(c[q]);
                b.addVertex(m, x + w + s, y, 0.0f).setUv(1.0f, 0.0f).setColor(c[q]);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
            n = 0;
        }
    }

    private static int argb(float r, float g, float b) {
        return 0xFF000000 | (Mth.clamp(Math.round(r), 0, 255) << 16) | (Mth.clamp(Math.round(g), 0, 255) << 8) | Mth.clamp(Math.round(b), 0, 255);
    }

    private static int lerpRgb(int a, int b, float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gr = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (gr << 8) | bl;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dibujo

    // w, h: tamaño de la pantalla; time: segundos desde que se abrió; dt: segundos desde el fotograma anterior
    // Solo las partículas y el viento (esporas, hojas y pétalos que cruzan, mariposas), para ponerlas sobre otro fondo, como
    // un panorama real de Minecraft
    void renderFx(GuiGraphics g, int w, int h, float time, float dt) {
        build(w);
        updateWind(time);
        updateParticles(dt, w, h);
        drawParticles(g, w, h, time);
    }

    // Viento: una brisa que sube y baja despacio y ráfagas de vez en cuando
    private void updateWind(float time) {
        float breeze = 0.5f + 0.5f * Mth.sin(time * 0.35f);
        float gust = (float) Math.pow(Math.max(0.0, Mth.sin(time * 0.9f + 1.3f)), 4.0);
        wind = 0.3f + 0.45f * breeze + 0.9f * gust;
    }

    void render(GuiGraphics g, int w, int h, float time, float dt) {
        build(w);
        updateWind(time);

        int hz = Math.round(h * 0.50f);
        drawSky(g, w, h, hz, time);
        drawGround(g, w, h, hz, time);
        drawTrees(g, w, h, hz, time, far, Math.max(5, Math.round(h * 0.028f)), hz + h * 0.012f, h * 0.022f, 0.0f);
        drawTrees(g, w, h, hz, time, mid, Math.max(8, Math.round(h * 0.052f)), hz + h * 0.105f, h * 0.045f, 1.0f);
        drawPlants(g, w, h, hz, time);
        updateParticles(dt, w, h);
        drawParticles(g, w, h, time);
    }

    private void drawSky(GuiGraphics g, int w, int h, int hz, float time) {
        // Crepúsculo mágico: añil arriba, verde azulado en medio y un verde luminoso en el horizonte
        g.fillGradient(0, 0, w, Math.round(hz * 0.55f), 0xFF0A1030, 0xFF14404A);
        g.fillGradient(0, Math.round(hz * 0.55f), w, hz + 6, 0xFF14404A, 0xFF5FB08A);
        // Un sol enorme y suave entre los árboles, de donde salen los rayos
        float sx = w * 0.66f;
        float sy = hz * 0.78f;
        float pulse = 0.9f + 0.1f * Mth.sin(time * 0.7f);
        for (int i = 0; i < 12; i++) {
            float f = 1.0f - i / 12.0f;
            float r = h * (0.05f + 0.26f * f);
            int a = Math.round(0x0D * pulse);
            ellipse(g, sx, sy, r, r, (a << 24) | 0xFFF0B0);
        }
        // Rayos de luz en diagonal, que respiran
        for (int beam = 0; beam < 5; beam++) {
            float phase = time * 0.5f + beam * 1.7f;
            float alpha = 0.5f + 0.5f * Mth.sin(phase);
            float width = h * (0.05f + 0.025f * beam % 3);
            float startX = sx + (beam - 2) * h * 0.09f;
            int a = Math.round((0x10 + 0x10 * alpha) * (beam % 2 == 0 ? 1.0f : 0.7f));
            for (int y = 0; y < h; y += 2) {
                float x = startX - y * 0.42f;
                g.fill(Math.round(x), y, Math.round(x + width * (0.6f + y / (float) h)), y + 2, (a << 24) | 0xFFF2B8);
            }
        }
    }

    private static void ellipse(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        int ri = Math.round(ry);
        for (int dy = -ri; dy <= ri; dy++) {
            float t = ry <= 0 ? 0 : dy / ry;
            float half = rx * (float) Math.sqrt(Math.max(0.0f, 1.0f - t * t));
            g.fill(Math.round(cx - half), Math.round(cy) + dy, Math.round(cx + half), Math.round(cy) + dy + 1, color);
        }
    }

    // Altura (en pantalla) de la fila de suelo con profundidad t (0 = horizonte, 1 = abajo del todo): en perspectiva
    private static float groundY(int hz, int h, float t) {
        return hz + (h - hz) * (float) Math.pow(t, 1.7);
    }

    private void drawGround(GuiGraphics g, int w, int h, int hz, float time) {
        QuadBatch batch = new QuadBatch(GRASS);
        int rows = 16;
        float tileFar = Math.max(4, h * 0.020f);
        float tileNear = h * 0.085f;
        for (int row = 0; row < rows; row++) {
            float t0 = row / (float) rows;
            float t1 = (row + 1) / (float) rows;
            float y0 = groundY(hz, h, t0);
            float y1 = groundY(hz, h, t1) + 1.0f;
            float tile = Mth.lerp((float) Math.pow(t0, 1.4), tileFar, tileNear);
            // Más oscuro y azulado lejos, más verde y vivo cerca
            int color = lerpRgb(0x2A5E55, 0x5EA83E, (float) Math.pow(t0, 0.8f));
            float offset = -((row * 37) % 16) * tile / 16.0f - wind * 0.0f;
            for (float x = offset; x < w; x += tile) {
                // Algunas baldosas más oscuras para que no se vea un tablero
                int shade = ((int) (x / tile) * 7 + row * 13) % 5 == 0 ? lerpRgb(color, 0x000000, 0.18f) : color;
                batch.add(x, y0, tile + 1.0f, y1 - y0, 0.0f, shade);
            }
        }
        batch.flush(g);
        // Una neblina de luz verde sobre el horizonte
        g.fillGradient(0, hz - Math.round(h * 0.03f), w, hz + Math.round(h * 0.06f), 0x00000000, 0x305FD6A0);
    }

    private void drawTrees(GuiGraphics g, int w, int h, int hz, float time, List<Tree> trees, int tile, float baseY, float spread,
            float near) {
        QuadBatch[] logs = {new QuadBatch(LOGS[OAK]), new QuadBatch(LOGS[SPRUCE]), new QuadBatch(LOGS[BIRCH])};
        QuadBatch[] leaves = {new QuadBatch(LEAVES[OAK]), new QuadBatch(LEAVES[SPRUCE]), new QuadBatch(LEAVES[BIRCH])};
        // Colores por capa: lejos, tintados de azul verdoso y oscuros; más cerca, más claros y verdes
        int[] leafColor = {
                lerpRgb(0x2E6A52, 0x57A83C, near),
                lerpRgb(0x265A4C, 0x3C7C52, near),
                lerpRgb(0x4E8E5A, 0x86C456, near)};
        int logColor = lerpRgb(0x6A7C72, 0xC8B8A0, near);
        for (Tree tree : trees) {
            float bx = tree.nx * w;
            float by = baseY + tree.depthJitter * spread;
            // Los troncos aguantan quietos; las copas se mecen: más arriba y más lejos del tronco, más se mueven
            for (int i = 0; i < tree.trunk; i++) {
                logs[tree.type].add(bx - tile / 2.0f, by - (i + 1) * tile, tile, tile + 1.0f, 0.0f, logColor);
            }
            float crownBaseY = by - tree.trunk * tile;
            for (int k = 0; k < tree.crown.length; k += 2) {
                int cx = tree.crown[k];
                int cy = tree.crown[k + 1];
                float sway = Mth.sin(time * (1.5f + wind * 0.5f) + cx * 0.55f + cy * 0.4f + tree.phase) * tile * 0.10f * (0.4f + wind)
                        * (1.0f + (-cy) * 0.12f) + wind * tile * 0.12f * (1.0f + (-cy) * 0.1f);
                float bob = Mth.sin(time * 1.9f + cx * 0.8f + tree.phase * 2.0f) * tile * 0.03f * wind;
                int shade = leafColor[tree.type];
                // Las hojas de arriba reciben más luz
                shade = lerpRgb(shade, 0xFFFFFF, Mth.clamp(-cy * 0.025f, 0.0f, 0.12f));
                leaves[tree.type].add(bx + cx * tile - tile / 2.0f + sway, crownBaseY + cy * tile + bob, tile + 1.0f, tile + 1.0f, 0.0f, shade);
            }
        }
        for (QuadBatch batch : logs) {
            batch.flush(g);
        }
        for (QuadBatch batch : leaves) {
            batch.flush(g);
        }
    }

    private void drawPlants(GuiGraphics g, int w, int h, int hz, float time) {
        QuadBatch[] batches = new QuadBatch[PLANTS.length];
        List<float[]> glows = new ArrayList<>();
        float tileFar = Math.max(4, h * 0.020f);
        float tileNear = h * 0.085f;
        for (Plant p : plants) {
            int kind = p.kind;
            if (batches[kind] == null) {
                batches[kind] = new QuadBatch(PLANTS[kind]);
            }
            float t = p.depth;
            float y = groundY(hz, h, t);
            float tile = Mth.lerp((float) Math.pow(t, 1.4), tileFar, tileNear);
            float size = tile * 1.9f * p.size;
            float x = p.nx * w - size / 2.0f;
            // Se doblan con el viento (la punta se mueve y la base no)
            float skew = Mth.sin(time * 2.1f + p.phase + x * 0.02f) * size * 0.10f * (0.3f + wind) + wind * size * 0.18f;
            boolean grassy = kind == 0 || kind == 1 || kind == 2 || kind == 10;
            int color = grassy ? lerpRgb(0x2F7A5A, 0x6FC13F, t) : lerpRgb(0x6A8E96, 0xFFFFFF, t);
            batches[kind].add(x, y - size, size, size, skew, color);
            // Los hongos brillan
            if (kind == 8 || kind == 9) {
                glows.add(new float[] {x + size / 2.0f, y - size * 0.35f, size * 1.1f, kind == 8 ? 0xFF7AA0 : 0x7AE0FF, p.phase});
            }
        }
        // Primero el resplandor de los hongos, luego las plantas encima
        for (float[] glow : glows) {
            float pulse = 0.6f + 0.4f * Mth.sin(time * 1.8f + glow[4]);
            for (int i = 0; i < 5; i++) {
                float f = 1.0f - i / 5.0f;
                ellipse(g, glow[0], glow[1], glow[2] * (0.4f + f), glow[2] * (0.4f + f) * 0.8f,
                        (Math.round(0x0E * pulse) << 24) | (int) glow[3]);
            }
        }
        for (QuadBatch batch : batches) {
            if (batch != null) {
                batch.flush(g);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Partículas: esporas que suben, hojas y pétalos que cruza el viento, y mariposas

    private void updateParticles(float dt, int w, int h) {
        moteTimer += dt * (9.0f + wind * 4.0f);
        while (moteTimer >= 1.0f) {
            moteTimer -= 1.0f;
            if (motes.size() < 160) {
                Mote m = new Mote();
                m.x = random.nextFloat() * w;
                m.y = h * (0.35f + random.nextFloat() * 0.6f);
                m.vx = (random.nextFloat() - 0.4f) * 4.0f;
                m.vy = -3.0f - random.nextFloat() * 7.0f;
                m.life = 4.0f + random.nextFloat() * 5.0f;
                m.phase = random.nextFloat() * 10.0f;
                m.rgb = MOTE_COLORS[random.nextInt(MOTE_COLORS.length)];
                motes.add(m);
            }
        }
        // Hojas y pétalos que entran por la izquierda empujados por el viento
        petalTimer += dt * (2.5f + wind * 5.0f);
        while (petalTimer >= 1.0f) {
            petalTimer -= 1.0f;
            if (motes.size() < 200) {
                Mote m = new Mote();
                m.petal = true;
                m.x = -4.0f;
                m.y = h * (0.12f + random.nextFloat() * 0.65f);
                m.vx = 20.0f + random.nextFloat() * 20.0f;
                m.vy = 2.0f + random.nextFloat() * 6.0f;
                m.life = 14.0f;
                m.phase = random.nextFloat() * 10.0f;
                m.rgb = PETAL_COLORS[random.nextInt(PETAL_COLORS.length)];
                motes.add(m);
            }
        }
        for (int i = motes.size() - 1; i >= 0; i--) {
            Mote m = motes.get(i);
            m.age += dt;
            if (m.petal) {
                // El viento las arrastra y las hace revolotear
                m.x += (m.vx * (0.5f + wind)) * dt;
                m.y += (m.vy + Mth.sin(m.age * 3.0f + m.phase) * 12.0f) * dt;
            } else {
                m.x += (m.vx + wind * 6.0f + Mth.sin(m.age * 1.3f + m.phase) * 3.0f) * dt;
                m.y += m.vy * dt;
            }
            if (m.age >= m.life || m.x > w + 4 || m.y < -4 || m.y > h + 4) {
                motes.remove(i);
            }
        }
    }

    private void drawParticles(GuiGraphics g, int w, int h, float time) {
        for (Mote m : motes) {
            int px = Math.round(m.x);
            int py = Math.round(m.y);
            if (m.petal) {
                int a = 0xE0 << 24;
                // Girando: a ratos horizontal, a ratos vertical
                if (((int) (m.age * 4.0f + m.phase)) % 2 == 0) {
                    g.fill(px, py, px + 2, py + 1, a | m.rgb);
                } else {
                    g.fill(px, py, px + 1, py + 2, a | m.rgb);
                }
                continue;
            }
            float t = m.age / m.life;
            float twinkle = 0.65f + 0.35f * Mth.sin(m.age * 5.0f + m.phase);
            float fade = Mth.sin(Mth.PI * t) * twinkle;
            g.fill(px - 1, py - 1, px + 2, py + 2, (Math.round(fade * 0x40) << 24) | m.rgb);
            g.fill(px, py, px + 1, py + 1, (Math.round(fade * 0xFF) << 24) | m.rgb);
        }
        // Mariposas luminosas
        int p = Math.max(1, Math.round(h / 220.0f));
        for (Butterfly b : butterflies) {
            float t = time * b.speed * 6.0f + b.phase;
            float x = ((b.baseX + time * b.speed) % 1.2f - 0.1f) * w + Mth.sin(t * 2.3f) * b.ax * w;
            float y = (b.baseY + Mth.sin(t * 1.7f) * b.ay) * h;
            float flap = Mth.sin(time * 16.0f + b.phase * 5.0f);
            drawButterfly(g, Math.round(x), Math.round(y), p, flap, b.rgb);
        }
    }

    private static void drawButterfly(GuiGraphics g, int x, int y, int p, float flap, int rgb) {
        // Brillo alrededor
        ellipse(g, x, y, 6 * p, 5 * p, 0x18000000 | rgb);
        int wing = flap > 0.3f ? 3 : flap > -0.3f ? 2 : 1;
        int body = 0xFF1A1A28;
        int light = 0xFF000000 | rgb;
        int dark = 0xFF000000 | lerpRgb(rgb, 0x000000, 0.35f);
        // Alas arriba (grandes) y abajo (más pequeñas), a los dos lados
        g.fill(x - wing * p, y - 2 * p, x, y, light);
        g.fill(x + p, y - 2 * p, x + (wing + 1) * p, y, light);
        g.fill(x - (wing - 1) * p - p, y, x, y + 2 * p, dark);
        g.fill(x + p, y, x + wing * p, y + 2 * p, dark);
        g.fill(x, y - 2 * p, x + p, y + 2 * p, body);
    }
}
