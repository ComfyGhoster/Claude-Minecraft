package com.comfyghoster.comfysatlas.client;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.map.HandMap;
import com.comfyghoster.comfysatlas.client.map.MapEntities;
import com.comfyghoster.comfysatlas.client.map.MobIcons;
import com.comfyghoster.comfysatlas.client.screen.AtlasArt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// EL LIBRO EN 3D (para la mano, en primera y tercera persona): el mismo de la pantalla grande, con volumen y hecho a mano, sin Blockbench:
//  - dos tapas de cuero con grosor y esquinas redondas, cantoneras de latón en relieve con su esmeralda, y el lomo abombado con sus nervios
//  - dos tacos de hojas curvados hacia la costura; encima, el mapa (una sola imagen de 2:1 que cruza el lomo)
//  - la enredadera, las flores y la cinta, que se mueven de verdad (BookLife)
// open = cuánto está abierto: cerrado, la mitad izquierda (la tapa de delante) está doblada sobre la derecha; al abrirse gira sobre el lomo y unas hojas
// sueltas van detrás. Medidas en "unidades del libro": cada página mide 1 x 1, el lomo está en x = 0, el norte del mapa hacia z = -0.5 y las páginas miran a +y
public final class BookModel {
    private static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/icons.png");
    // La inclinación de cada mitad con el libro abierto
    private static final float TILT = 9.0f * Mth.DEG_TO_RAD;
    static final float COVER = 0.035f;
    static final float BLOCK = 0.085f;
    // La altura del eje sobre el que gira la tapa: donde se juntan los dos tacos de hojas
    static final float HINGE = COVER + BLOCK;
    private static final float INNER = 0.05f;
    static final float EDGE_X = 1.09f;
    static final float EDGE_Z = 0.59f;
    private static final int SEGMENTS = 9;
    private static final float CUT = 0.035f;

    private static BookMesh left;
    private static BookMesh right;
    private static BookMesh clasp;

    private BookModel() {
    }

    // arrowAngle: giro de la flecha del jugador en grados (NaN = sin flecha). holder = quién lo lleva (null = nadie: las hojas, quietas). hands = en las manos planas
    // de Minecraft, en primera persona
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation pageTexture, float arrowAngle, float age,
            @Nullable AbstractClientPlayer holder, boolean hands) {
        build();
        GEMS.clear();
        boolean live = pageTexture == HandMap.TEXTURE && Config.MAP_IN_HAND.get();
        float open = BookHold.open(age);
        pose.pushPose();
        // (la base entera: también es el sitio del lomo)
        Matrix4f base = new Matrix4f(pose.last().pose());
        VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(BookSkin.SKIN));
        pose.pushPose();
        hinge(pose, TILT * open);
        Matrix4f rightHalf = new Matrix4f(pose.last().pose());
        right.draw(pose.last(), skin, light);
        block(pose.last(), skin, light, 1, open);
        pose.popPose();
        pose.pushPose();
        hinge(pose, -leftAngle(open));
        Matrix4f leftHalf = new Matrix4f(pose.last().pose());
        left.draw(pose.last(), skin, light);
        block(pose.last(), skin, light, -1, open);
        pose.popPose();
        spine(pose, skin, light, open);
        // Las hojas que van detrás de la tapa al abrirlo
        VertexConsumer sheets = null;
        for (int i = 0; i < 4; i++) {
            float late = BookHold.open(age - 1.6f - i * 1.7f);
            if (open > 0.04f && late < 0.985f) {
                sheets = sheets == null ? buffers.getBuffer(RenderType.entityCutoutNoCull(BookSkin.PAGES)) : sheets;
                sheet(pose.last(), sheets, light, late, i);
            }
        }
        // Las páginas con el mapa
        if (open > 0.02f) {
            VertexConsumer pages = buffers.getBuffer(RenderType.text(pageTexture));
            page(rightHalf, pages, light, 1, open);
            page(leftHalf, pages, light, -1, open);
        }
        if (live && open > 0.9f) {
            creatures(leftHalf, rightHalf, buffers, light, open);
        }
        // La flecha del jugador, en el centro
        if (!Float.isNaN(arrowAngle) && open > 0.97f) {
            pose.pushPose();
            pose.translate(0, HINGE + 0.012f, 0);
            pose.mulPose(Axis.YP.rotationDegrees(arrowAngle));
            VertexConsumer icons = buffers.getBuffer(RenderType.text(ICONS));
            Matrix4f a = pose.last().pose();
            float r = 0.075f;
            // Icono (0,40)-(16,56) de icons.png (64x64): la punta mira a -z (arriba de la página)
            icons.addVertex(a, -r, 0, -r).setColor(-1).setUv(0, 40 / 64f).setLight(light);
            icons.addVertex(a, -r, 0, r).setColor(-1).setUv(0, 56 / 64f).setLight(light);
            icons.addVertex(a, r, 0, r).setColor(-1).setUv(16 / 64f, 56 / 64f).setLight(light);
            icons.addVertex(a, r, 0, -r).setColor(-1).setUv(16 / 64f, 40 / 64f).setLight(light);
            pose.popPose();
        }
        BookLife.render(leftHalf, rightHalf, base, buffers, light, holder, hands);
        glow(buffers);
        pose.popPose();
    }

    private static void hinge(PoseStack pose, float angle) {
        pose.translate(0, HINGE, 0);
        pose.mulPose(Axis.ZP.rotation(angle));
        pose.translate(0, -HINGE, 0);
    }

    private static float leftAngle(float open) {
        return Mth.lerp(open, Mth.PI, TILT);
    }

    // Un punto de la tapa de ese lado (a x del lomo, z hacia abajo de la página), según lo abierto que está: ahí la agarra la mano
    static Vector3f grip(int side, float open, float x, float z) {
        float a = side > 0 ? TILT * open : -leftAngle(open);
        float px = side * x;
        // (por fuera de la tapa: con el libro abierto, por debajo)
        float py = -0.2f - HINGE;
        return new Vector3f(px * Mth.cos(a) - py * Mth.sin(a), HINGE + px * Mth.sin(a) + py * Mth.cos(a), z);
    }

    // ---- Lo que no cambia de forma

    private static void build() {
        if (left != null) {
            return;
        }
        AtlasArt.Canvas skin = BookSkin.get().skin();
        right = half(skin, 1);
        left = half(skin, -1);
        clasp = new BookMesh();
        float p = 0.0115f;
        int[] r = AtlasArt.SKIN_CLASP;
        clasp.extrude(skin, r, -r[2] * p / 2, -r[3] * p / 2, p, p, -0.03f, 0.035f);
        // El engaste: un anillo de latón en relieve (un píxel de la propia pieza)
        float[] brass = { r[0] + r[2] / 2.0f + 0.5f, r[1] + 1.5f };
        gem = new BookMesh();
        ring(clasp, 0.062f, 0.03f, 0.058f, 0.052f, k -> brass, k -> 0.78f + 0.22f * light(k));
        ring(clasp, 0.058f, 0.052f, 0.047f, 0.055f, k -> brass, k -> 1.0f);
        // LA ESMERALDA, tallada: de ocho lados, sale recta del engaste, se inclina en facetas (cada una con su tono, según le da la luz) y acaba en una mesa plana
        ring(gem, 0.048f, 0.05f, 0.05f, 0.072f, k -> tone(light(k) > 0.45f ? 2 : 0), k -> 0.9f);
        ring(gem, 0.05f, 0.072f, 0.04f, 0.098f, k -> tone(light(k) > 0.8f ? 5 : light(k) > 0.4f ? 3 : 1), k -> 1.0f);
        ring(gem, 0.04f, 0.098f, 0.025f, 0.112f, k -> tone(k % 2 == 0 ? 4 : 3), k -> 1.0f);
        ring(gem, 0.025f, 0.112f, 0.0f, 0.113f, k -> tone(k == 5 || k == 6 ? 5 : 4), k -> 1.0f);
    }

    private static final int SIDES = 8;
    private static BookMesh gem;
    // Dónde están las dos esmeraldas del lomo en este dibujo (para su resplandor, que va al final)
    private static final List<Matrix4f> GEMS = new ArrayList<>();

    private static float[] tone(int tone) {
        return new float[] { AtlasArt.SKIN_EMERALD[0] + tone + 0.5f, AtlasArt.SKIN_EMERALD[1] + 0.5f };
    }

    // Lo que le da la luz a la faceta k (viene de arriba a la izquierda): 0 a 1
    private static float light(int k) {
        float a = (k + 0.5f) / SIDES * Mth.TWO_PI;
        return 0.5f + 0.5f * (-Mth.cos(a) * 0.6f - Mth.sin(a) * 0.8f);
    }

    // Un cinturón de facetas entre dos octógonos: de radio r0 a la altura y0, a r1 en y1
    private static void ring(BookMesh mesh, float r0, float y0, float r1, float y1, java.util.function.IntFunction<float[]> pixel, java.util.function.IntFunction<Float> shade) {
        for (int k = 0; k < SIDES; k++) {
            float a = k / (float) SIDES * Mth.TWO_PI + Mth.PI / SIDES;
            float b = (k + 1) / (float) SIDES * Mth.TWO_PI + Mth.PI / SIDES;
            float mid = (a + b) / 2;
            float[] uv = pixel.apply(k);
            float rise = r0 - r1;
            mesh.quad(BookMesh.at(r0 * Mth.cos(b), y0, r0 * Mth.sin(b), uv[0], uv[1]), BookMesh.at(r0 * Mth.cos(a), y0, r0 * Mth.sin(a), uv[0], uv[1]),
                    BookMesh.at(r1 * Mth.cos(a), y1, r1 * Mth.sin(a), uv[0], uv[1]), BookMesh.at(r1 * Mth.cos(b), y1, r1 * Mth.sin(b), uv[0], uv[1]),
                    Mth.cos(mid) * (y1 - y0), rise, Mth.sin(mid) * (y1 - y0), shade.apply(k));
        }
    }

    // EL RESPLANDOR: un halo verde, suave, que respira despacio (una vuelta cada 5 segundos)
    private static float breath() {
        return 0.5f + 0.5f * Mth.sin((net.minecraft.Util.getMillis() % 5000L) / 5000.0f * Mth.TWO_PI);
    }

    private static void glow(MultiBufferSource buffers) {
        if (GEMS.isEmpty()) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        int center = (int) (46 + 30 * breath());
        for (Matrix4f m : GEMS) {
            halo(vc, m, 0.118f, 0.075f, center);
            halo(vc, m, 0.07f, 0.17f, center / 2);
        }
        GEMS.clear();
    }

    private static void halo(VertexConsumer vc, Matrix4f m, float y, float radius, int alpha) {
        for (int k = 0; k < 16; k += 2) {
            float a = k / 16.0f * Mth.TWO_PI;
            float b = (k + 1) / 16.0f * Mth.TWO_PI;
            float c = (k + 2) / 16.0f * Mth.TWO_PI;
            vc.addVertex(m, 0, y, 0).setColor(90, 255, 150, alpha);
            vc.addVertex(m, radius * Mth.cos(c), y, radius * Mth.sin(c)).setColor(40, 220, 110, 0);
            vc.addVertex(m, radius * Mth.cos(b), y, radius * Mth.sin(b)).setColor(40, 220, 110, 0);
            vc.addVertex(m, radius * Mth.cos(a), y, radius * Mth.sin(a)).setColor(40, 220, 110, 0);
        }
    }

    private static BookMesh half(AtlasArt.Canvas skin, int side) {
        BookMesh mesh = new BookMesh();
        // El contorno de la tapa: recto junto al lomo, redondo por fuera
        List<float[]> outline = new ArrayList<>();
        float r = 0.1f;
        outline.add(new float[] { INNER, -EDGE_Z });
        for (int i = 0; i <= 4; i++) {
            float a = i / 4.0f * Mth.HALF_PI;
            outline.add(new float[] { EDGE_X - r + r * Mth.sin(a), -EDGE_Z + r - r * Mth.cos(a) });
        }
        for (int i = 0; i <= 4; i++) {
            float a = i / 4.0f * Mth.HALF_PI;
            outline.add(new float[] { EDGE_X - r + r * Mth.cos(a), EDGE_Z - r + r * Mth.sin(a) });
        }
        outline.add(new float[] { INNER, EDGE_Z });
        int[] outside = side < 0 ? AtlasArt.SKIN_FRONT : AtlasArt.SKIN_BACK;
        float[] first = outline.get(0);
        for (int i = 1; i + 1 < outline.size(); i++) {
            float[] a = outline.get(i);
            float[] b = outline.get(i + 1);
            mesh.quad(cover(first, side, 0, outside), cover(a, side, 0, outside), cover(b, side, 0, outside), cover(b, side, 0, outside), 0, -1, 0, 1.0f);
            mesh.quad(cover(first, side, COVER, AtlasArt.SKIN_INSIDE), cover(a, side, COVER, AtlasArt.SKIN_INSIDE), cover(b, side, COVER, AtlasArt.SKIN_INSIDE),
                    cover(b, side, COVER, AtlasArt.SKIN_INSIDE), 0, 1, 0, 1.0f);
        }
        for (int i = 0; i < outline.size(); i++) {
            float[] a = outline.get(i);
            float[] b = outline.get((i + 1) % outline.size());
            float nx = b[1] - a[1];
            float nz = a[0] - b[0];
            // (el canto: una tira de cuero del filo de la tapa)
            float u0 = AtlasArt.SKIN_BACK[0] + 2.0f;
            mesh.quad(BookMesh.at(side * a[0], 0, a[1], u0, 10 + i * 4), BookMesh.at(side * b[0], 0, b[1], u0, 14 + i * 4),
                    BookMesh.at(side * b[0], COVER, b[1], u0 + 2, 14 + i * 4), BookMesh.at(side * a[0], COVER, a[1], u0 + 2, 10 + i * 4), side * nx, 0, nz, 0.92f);
        }
        // Las cantoneras: abrazan la tapa por los dos lados
        float p = 0.0135f;
        for (int end = -1; end <= 1; end += 2) {
            mesh.extrude(skin, AtlasArt.SKIN_CORNER, side * (EDGE_X + 0.022f), end * (EDGE_Z + 0.022f), -side * p, -end * p, -0.02f, COVER + 0.02f);
            // (la esmeralda, por fuera)
            float gx = side * (EDGE_X + 0.022f - 6.5f * p);
            float gz = end * (EDGE_Z + 0.022f - 6.5f * p);
            mesh.box(gx - 0.024f, -0.038f, gz - 0.024f, gx + 0.024f, -0.02f, gz + 0.024f, AtlasArt.SKIN_EMERALD, 3, 4, 1);
        }
        if (side < 0) {
            // El medallón de la tapa de delante, con su gema en relieve
            float mx = -(INNER + (EDGE_X - INNER) * 0.5f);
            mesh.box(mx - 0.045f, -0.022f, -0.045f, mx + 0.045f, 0.0f, 0.045f, AtlasArt.SKIN_EMERALD, 2, 3, 1);
            mesh.box(mx - 0.027f, -0.036f, -0.027f, mx + 0.027f, -0.022f, 0.027f, AtlasArt.SKIN_EMERALD, 4, 5, 2);
        }
        BookLife.stems(mesh, side);
        return mesh;
    }

    private static float[] cover(float[] p, int side, float y, int[] region) {
        return BookMesh.at(side * p[0], y, p[1], region[0] + 0.5f + (p[0] - INNER) / (EDGE_X - INNER) * (region[2] - 1),
                region[1] + 0.5f + (p[1] + EDGE_Z) / (2 * EDGE_Z) * (region[3] - 1));
    }

    // ---- Lo que cambia al abrirse

    // La altura de la página a una distancia u del lomo (0 a 1): abierto, sube desde la costura, hace una loma y cae un poco; cerrado, es plana
    private static float height(float u, float open) {
        float rise = Mth.clamp(u / 0.2f, 0.0f, 1.0f);
        rise = Mth.sin(rise * Mth.HALF_PI);
        float fall = Mth.clamp((u - 0.25f) / 0.75f, 0.0f, 1.0f);
        float curved = 0.3f + 0.8f * rise - 0.24f * fall * fall;
        return COVER + BLOCK * Mth.lerp(Mth.clamp(open, 0.0f, 1.0f), 1.0f, curved);
    }

    // El canto del taco de hojas, con las puntas de fuera cortadas
    private static void block(PoseStack.Pose pose, VertexConsumer vc, int light, int side, float open) {
        int[] r = AtlasArt.SKIN_EDGES;
        float y = COVER;
        for (int end = -1; end <= 1; end += 2) {
            for (int i = 0; i < SEGMENTS; i++) {
                float a = i / (float) SEGMENTS * (1.0f - CUT);
                float b = (i + 1) / (float) SEGMENTS * (1.0f - CUT);
                edge(pose, vc, light, side * a, end * 0.5f, side * b, end * 0.5f, y, height(a, open), height(b, open), r[0] + a * r[2], r[0] + b * r[2], 0, end, 0.95f);
            }
            edge(pose, vc, light, side * (1.0f - CUT), end * 0.5f, side, end * (0.5f - CUT), y, height(1.0f - CUT, open), height(1.0f, open), r[0], r[0] + 4, side, end,
                    0.9f);
        }
        edge(pose, vc, light, side, -0.5f + CUT, side, 0.5f - CUT, y, height(1.0f, open), height(1.0f, open), r[0], r[0] + r[2], side, 0, 0.9f);
    }

    private static void edge(PoseStack.Pose pose, VertexConsumer vc, int light, float xa, float za, float xb, float zb, float y0, float ya, float yb, float ua,
            float ub, float nx, float nz, float shade) {
        int[] r = AtlasArt.SKIN_EDGES;
        float v0 = r[1] + 0.1f;
        float v1 = r[1] + r[3] - 0.1f;
        put(pose, vc, light, xa, ya, za, ua / AtlasArt.SKIN, v0 / AtlasArt.SKIN, nx, 0, nz, shade);
        put(pose, vc, light, xb, yb, zb, ub / AtlasArt.SKIN, v0 / AtlasArt.SKIN, nx, 0, nz, shade);
        put(pose, vc, light, xb, y0, zb, ub / AtlasArt.SKIN, v1 / AtlasArt.SKIN, nx, 0, nz, shade);
        put(pose, vc, light, xa, y0, za, ua / AtlasArt.SKIN, v1 / AtlasArt.SKIN, nx, 0, nz, shade);
    }

    private static void put(PoseStack.Pose pose, VertexConsumer vc, int light, float x, float y, float z, float u, float v, float nx, float ny, float nz, float shade) {
        int g = (int) (255 * shade);
        vc.addVertex(pose, x, y, z).setColor(0xFF000000 | g << 16 | g << 8 | g).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx,
                ny, nz);
    }

    // Una página (formato "text": sin sombreado de luz direccional, se lee bien), siguiendo la curva del taco
    private static void page(Matrix4f m, VertexConsumer vc, int light, int side, float open) {
        for (int i = 0; i < SEGMENTS; i++) {
            float a = i / (float) SEGMENTS;
            float b = (i + 1) / (float) SEGMENTS;
            // (de izquierda a derecha: así la cara mira siempre hacia arriba)
            float from = side > 0 ? a : b;
            float to = side > 0 ? b : a;
            float y0 = height(from, open) + 0.002f;
            float y1 = height(to, open) + 0.002f;
            float u0 = 0.5f + side * from * 0.5f;
            float u1 = 0.5f + side * to * 0.5f;
            // (junto al lomo pasan un poco al otro lado: al inclinarse cada mitad quedaba una rendija en la costura)
            float x0 = side * (from == 0.0f ? -0.014f : from);
            float x1 = side * (to == 0.0f ? -0.014f : to);
            vc.addVertex(m, x0, y0, -0.5f).setColor(-1).setUv(u0, 0).setLight(light);
            vc.addVertex(m, x0, y0, 0.5f).setColor(-1).setUv(u0, 1).setLight(light);
            vc.addVertex(m, x1, y1, 0.5f).setColor(-1).setUv(u1, 1).setLight(light);
            vc.addVertex(m, x1, y1, -0.5f).setColor(-1).setUv(u1, 0).setLight(light);
        }
    }

    // Las caras de las criaturas cercanas, tumbadas sobre el mapa
    private static void creatures(Matrix4f left, Matrix4f right, MultiBufferSource buffers, int light, float open) {
        Minecraft mc = Minecraft.getInstance();
        float half = 0.047f * Config.ICON_SIZE.get().floatValue();
        int row = MobIcons.SHEET / MobIcons.CELL;
        float cell = MobIcons.CELL / (float) MobIcons.SHEET;
        int[] count = new int[1];
        MapEntities.forEach(mc, mc.getTimer().getGameTimeDeltaPartialTick(false), dot -> {
            float[] at = HandMap.onPages(dot.x(), dot.z());
            int slot = at == null ? -1 : MapEntities.icon(dot);
            if (at == null) {
                return;
            }
            Matrix4f m = at[0] < 0 ? left : right;
            // (cada una un pelo por encima de la anterior: si se pisan, no parpadean)
            float y = height(Math.abs(at[0]), open) + 0.006f + count[0]++ % 24 * 0.0006f;
            int c = dot.far() ? 0xFF8C8C8C : 0xFFFFFFFF;
            float r = half;
            float u0 = slot % row * cell;
            float v0 = slot / row * cell;
            float u1 = u0 + cell;
            float v1 = v0 + cell;
            VertexConsumer vc;
            if (slot < 0) {
                // (sin cara: un punto de su color, con un trozo liso de la página)
                vc = buffers.getBuffer(RenderType.textBackground());
                c = dot.color();
                r = half * 0.4f;
            } else {
                vc = buffers.getBuffer(RenderType.text(MobIcons.TEXTURE));
            }
            corner(vc, m, at[0] - r, y, at[1] - r, c, u0, v0, light, slot >= 0);
            corner(vc, m, at[0] - r, y, at[1] + r, c, u0, v1, light, slot >= 0);
            corner(vc, m, at[0] + r, y, at[1] + r, c, u1, v1, light, slot >= 0);
            corner(vc, m, at[0] + r, y, at[1] - r, c, u1, v0, light, slot >= 0);
        });
    }

    private static void corner(VertexConsumer vc, Matrix4f m, float x, float y, float z, int color, float u, float v, int light, boolean textured) {
        vc.addVertex(m, x, y, z).setColor(color);
        if (textured) {
            vc.setUv(u, v);
        }
        vc.setLight(light);
    }

    // Una hoja suelta que pasa: se dobla hacia atrás, arrastrada por el aire
    private static void sheet(PoseStack.Pose pose, VertexConsumer vc, int light, float open, int index) {
        float angle = Mth.lerp(open, Mth.PI - 0.02f, TILT + 0.02f);
        float bend = Mth.sin(Mth.clamp(open, 0.0f, 1.0f) * Mth.PI) * (0.75f + index * 0.12f);
        float x = 0.0f;
        float y = HINGE + 0.004f * (index + 1);
        int pieces = 6;
        for (int i = 0; i < pieces; i++) {
            float a = angle + bend * (i + 0.5f) / pieces;
            float nx = x - Mth.cos(a) * 0.97f / pieces;
            float ny = y + Mth.sin(a) * 0.97f / pieces;
            float u0 = 0.5f - 0.5f * i / pieces;
            float u1 = 0.5f - 0.5f * (i + 1) / pieces;
            thin(pose, vc, light, x, y, -0.49f, u0, 0.01f);
            thin(pose, vc, light, x, y, 0.49f, u0, 0.99f);
            thin(pose, vc, light, nx, ny, 0.49f, u1, 0.99f);
            thin(pose, vc, light, nx, ny, -0.49f, u1, 0.01f);
            x = nx;
            y = ny;
        }
    }

    // (iluminada desde arriba por las dos caras, esté como esté: al ser tan finas, se transparentan)
    private static void thin(PoseStack.Pose pose, VertexConsumer vc, int light, float x, float y, float z, float u, float v) {
        vc.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0.0f, 1.0f, 0.0f);
    }

    // El lomo: une las dos tapas; cerrado, es la espalda abombada del libro. Y sus dos cierres de latón
    private static void spine(PoseStack pose, VertexConsumer vc, int light, float open) {
        float tr = TILT * open;
        float tl = -leftAngle(open);
        float rx = INNER * Mth.cos(tr) + HINGE * Mth.sin(tr);
        float ry = HINGE + INNER * Mth.sin(tr) - HINGE * Mth.cos(tr);
        float lx = -INNER * Mth.cos(tl) + HINGE * Mth.sin(tl);
        float ly = HINGE - INNER * Mth.sin(tl) - HINGE * Mth.cos(tl);
        float mx = (rx + lx) / 2;
        float my = (ry + ly) / 2;
        float ox = mx;
        float oy = my - HINGE;
        float len = Math.max(1.0e-4f, Mth.sqrt(ox * ox + oy * oy));
        float out = Mth.lerp(open, 0.075f, 0.02f);
        float cx = mx + ox / len * out * 2;
        float cy = my + oy / len * out * 2;
        int[] r = AtlasArt.SKIN_SPINE;
        int pieces = 5;
        float px = lx;
        float py = ly;
        for (int i = 1; i <= pieces; i++) {
            float t = i / (float) pieces;
            float qx = (1 - t) * (1 - t) * lx + 2 * (1 - t) * t * cx + t * t * rx;
            float qy = (1 - t) * (1 - t) * ly + 2 * (1 - t) * t * cy + t * t * ry;
            float u0 = (r[0] + (t - 1.0f / pieces) * r[2]) / AtlasArt.SKIN;
            float u1 = (r[0] + t * r[2]) / AtlasArt.SKIN;
            float nx = qy - py;
            float ny = px - qx;
            if (nx * ox + ny * oy < 0) {
                nx = -nx;
                ny = -ny;
            }
            put(pose.last(), vc, light, px, py, -EDGE_Z, u0, r[1] / (float) AtlasArt.SKIN, nx, ny, 0, 1.0f);
            put(pose.last(), vc, light, qx, qy, -EDGE_Z, u1, r[1] / (float) AtlasArt.SKIN, nx, ny, 0, 1.0f);
            put(pose.last(), vc, light, qx, qy, EDGE_Z, u1, (r[1] + r[3]) / (float) AtlasArt.SKIN, nx, ny, 0, 1.0f);
            put(pose.last(), vc, light, px, py, EDGE_Z, u0, (r[1] + r[3]) / (float) AtlasArt.SKIN, nx, ny, 0, 1.0f);
            px = qx;
            py = qy;
        }
        float turn = (float) Mth.atan2(ry - ly, rx - lx);
        for (int end = -1; end <= 1; end += 2) {
            pose.pushPose();
            pose.translate(mx, my, end * (EDGE_Z - 0.015f));
            pose.mulPose(Axis.ZP.rotation(turn));
            pose.translate(0, 0.012f * open, 0);
            float wide = Mth.lerp(open, 0.5f, 1.0f);
            pose.scale(wide, 1, end < 0 ? 0.75f : 1.0f);
            clasp.draw(pose.last(), vc, light);
            // (la piedra tiene luz propia, poca: a oscuras se sigue viendo)
            int own = (int) (7 + 3 * breath());
            gem.draw(pose.last(), vc, net.minecraft.client.renderer.LightTexture.pack(Math.max(own, net.minecraft.client.renderer.LightTexture.block(light)),
                    net.minecraft.client.renderer.LightTexture.sky(light)));
            GEMS.add(new Matrix4f(pose.last().pose()));
            pose.popPose();
        }
    }

    // (para BookLife) un punto del libro, en el espacio de la cámara
    static Vector3f point(Matrix4f m, float x, float y, float z, Vector3f out) {
        return m.transformPosition(x, y, z, out);
    }
}
