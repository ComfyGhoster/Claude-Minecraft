package com.comfyghoster.comfystales.client;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.GarmentShapes;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;

// LA MALLA DE LAS PRENDAS (lo que va en el torso, los brazos y las piernas; los sombreros son modelos normales, GarmentModels): sus cajas y
// su RELIEVE, como la segunda capa de las skins con mods como 3D Skin Layers: cada caja con relieve (GarmentShapes) tiene en la textura una
// "capa de relieve" con su misma distribución; cada píxel pintado ahí se convierte en un cubito que sale de esa cara del modelo, del color
// de ese píxel (cuellos, puños, hebillas, botones, el pompón, la paja suelta del ala...). Así el dibujo decide la forma: para cambiar el
// relieve basta con pintar la textura.
// Todo se dobla con el cuerpo, vértice a vértice (GarmentBend). La malla se calcula una vez por prenda (al primer uso, leyendo la textura)
// y se vuelve a calcular si se recargan los recursos
public final class GarmentMesh {
    // Una cara: sus 4 esquinas (píxeles del modelo, en el espacio de la pieza), su normal y las 4 esquinas de su dibujo (u, v)
    private record Quad(float[] corners, float nx, float ny, float nz, float[] uv) {
        float middle() {
            return (corners[1] + corners[4] + corners[7] + corners[10]) / 4.0f;
        }
    }

    private static final Map<String, Map<GarmentShapes.Part, List<Quad>>> MESHES = new HashMap<>();
    private static final GarmentBend BEND = new GarmentBend();
    private static final Vector3f POINT = new Vector3f();
    private static final Vector3f NORMAL = new Vector3f();

    private GarmentMesh() {
    }

    // Al recargar los recursos (F3+T, packs de recursos): se vuelven a leer las texturas
    public static void clear() {
        MESHES.clear();
    }

    // Dibuja la prenda con la postura de "model" (ya copiada del cuerpo que la lleva, "parent", del que se lee además cuánto se dobla)
    public static void render(String id, ResourceLocation texture, HumanoidModel<?> parent, HumanoidModel<?> model, PoseStack pose,
            VertexConsumer buffer, int light, int overlay) {
        for (Map.Entry<GarmentShapes.Part, List<Quad>> entry : MESHES.computeIfAbsent(id, key -> build(key, texture)).entrySet()) {
            GarmentShapes.Part kind = entry.getKey();
            ModelPart part = partOf(model, kind);
            if (!part.visible || entry.getValue().isEmpty()) {
                continue;
            }
            pose.pushPose();
            // (en los bebés, como hace Minecraft con su modelo: la cabeza y el resto encogidos; si no, la ropa sale de tamaño adulto)
            if (model.young) {
                babyScale(pose, kind == GarmentShapes.Part.HEAD);
            }
            if (kind == GarmentShapes.Part.HEAD || kind == GarmentShapes.Part.RIGHT_ARM || kind == GarmentShapes.Part.LEFT_ARM) {
                GarmentBend.upperBody(pose, parent);
            }
            part.translateAndRotate(pose);
            boolean bent = BEND.load(kind, partOf(parent, kind));
            PoseStack.Pose last = pose.last();
            for (Quad quad : entry.getValue()) {
                boolean moving = bent && BEND.moves(quad.middle());
                NORMAL.set(quad.nx(), quad.ny(), quad.nz());
                if (moving) {
                    BEND.normal(NORMAL);
                }
                float[] c = quad.corners();
                float[] uv = quad.uv();
                for (int i = 0; i < 4; i++) {
                    POINT.set(c[i * 3], c[i * 3 + 1], c[i * 3 + 2]);
                    if (bent) {
                        BEND.point(POINT, moving);
                    }
                    buffer.addVertex(last, POINT.x / 16.0f, POINT.y / 16.0f, POINT.z / 16.0f).setColor(-1).setUv(uv[i * 2], uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(light).setNormal(last, NORMAL.x, NORMAL.y, NORMAL.z);
                }
            }
            pose.popPose();
        }
    }

    // Lo que hace Minecraft al dibujar un modelo humanoide BEBÉ (AgeableListModel, con los valores de HumanoidModel): la cabeza a 3/4 de
    // su tamaño y subida 16 píxeles; el cuerpo, los brazos y las piernas a la mitad y subidos 24 píxeles. Las piezas que se dibujan a mano
    // (el relieve de la ropa, las puntas de la bufanda) tienen que hacer lo mismo para encajar en zombis y aldeanos zombi bebés
    public static void babyScale(PoseStack pose, boolean head) {
        if (head) {
            pose.scale(0.75f, 0.75f, 0.75f);
            pose.translate(0.0f, 1.0f, 0.0f);
        } else {
            pose.scale(0.5f, 0.5f, 0.5f);
            pose.translate(0.0f, 1.5f, 0.0f);
        }
    }

    private static ModelPart partOf(HumanoidModel<?> model, GarmentShapes.Part part) {
        return switch (part) {
            case HEAD -> model.head;
            case BODY -> model.body;
            case RIGHT_ARM -> model.rightArm;
            case LEFT_ARM -> model.leftArm;
            case RIGHT_LEG -> model.rightLeg;
            case LEFT_LEG -> model.leftLeg;
        };
    }

    // ---- Construir la malla: las cajas y, a partir de la textura, los cubitos

    private static Map<GarmentShapes.Part, List<Quad>> build(String id, ResourceLocation texture) {
        Map<GarmentShapes.Part, List<Quad>> mesh = new EnumMap<>(GarmentShapes.Part.class);
        GarmentShapes.Shape shape = GarmentShapes.of(id);
        if (shape == null) {
            return mesh;
        }
        for (GarmentShapes.Box box : shape.boxes()) {
            if (box.part() != GarmentShapes.Part.HEAD) {
                addFaces(mesh.computeIfAbsent(box.part(), p -> new ArrayList<>()), box);
            }
        }
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture); NativeImage image = NativeImage.read(in)) {
            for (GarmentShapes.Box box : shape.boxes()) {
                if (box.hasRelief()) {
                    addBox(mesh.computeIfAbsent(box.part(), p -> new ArrayList<>()), box, image);
                }
            }
        } catch (Exception e) {
            ComfysTales.LOGGER.warn("Could not read the relief layer of garment {}", id, e);
        }
        return mesh;
    }

    // Las seis caras de una caja con su dibujo (la distribución de siempre de Minecraft: ver ModelPart.Cube). Las cuatro de alrededor se
    // parten por la articulación, para que se doblen por ahí, y las de los lados además en tiras de un píxel: al doblarse, cada tira se
    // estira o se encoge distinto y así el dibujo no se tuerce
    private static void addFaces(List<Quad> out, GarmentShapes.Box b) {
        float x0 = b.x() - b.grow();
        float x1 = b.x() + b.w() + b.grow();
        float y0 = b.y() - b.grow();
        float y1 = b.y() + b.h() + b.grow();
        float z0 = b.z() - b.grow();
        float z1 = b.z() + b.d() + b.grow();
        int w = b.w();
        int d = b.d();
        int u = b.u();
        int v = b.v();
        // Arriba y abajo (la primera fila del dibujo es la de atrás)
        out.add(new Quad(new float[] { x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1 }, 0, -1, 0, uv(u + d, v + d, u + d + w, v)));
        out.add(new Quad(new float[] { x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1 }, 0, 1, 0, uv(u + d + w, v + d, u + d + 2 * w, v)));
        float joint = GarmentBend.joint(b.part());
        float[] cuts = joint > y0 + 0.01f && joint < y1 - 0.01f ? new float[] { y0, joint, y1 } : new float[] { y0, y1 };
        for (int k = 0; k + 1 < cuts.length; k++) {
            float ya = cuts[k];
            float yb = cuts[k + 1];
            float va = v + d + (ya - y0) / (y1 - y0) * b.h();
            float vb = v + d + (yb - y0) / (y1 - y0) * b.h();
            // Delante y detrás
            out.add(new Quad(new float[] { x0, ya, z0, x1, ya, z0, x1, yb, z0, x0, yb, z0 }, 0, 0, -1, uv(u + d, va, u + d + w, vb)));
            out.add(new Quad(new float[] { x1, ya, z1, x0, ya, z1, x0, yb, z1, x1, yb, z1 }, 0, 0, 1, uv(u + 2 * d + w, va, u + 2 * (d + w), vb)));
            // Los lados
            float step = (z1 - z0) / d;
            for (int i = 0; i < d; i++) {
                float back = z1 - i * step;
                out.add(new Quad(new float[] { x0, ya, back, x0, ya, back - step, x0, yb, back - step, x0, yb, back }, -1, 0, 0,
                        uv(u + i, va, u + i + 1, vb)));
                float front = z0 + i * step;
                out.add(new Quad(new float[] { x1, ya, front, x1, ya, front + step, x1, yb, front + step, x1, yb, front }, 1, 0, 0,
                        uv(u + d + w + i, va, u + d + w + i + 1, vb)));
            }
        }
    }

    // Las 4 esquinas de un trozo del dibujo, en el orden de las caras de addFaces: arriba izquierda, arriba derecha, abajo derecha, abajo
    // izquierda
    private static float[] uv(float u0, float v0, float u1, float v1) {
        return new float[] { u0 / 64.0f, v0 / 64.0f, u1 / 64.0f, v0 / 64.0f, u1 / 64.0f, v1 / 64.0f, u0 / 64.0f, v1 / 64.0f };
    }

    private static boolean painted(NativeImage image, int u, int v) {
        if (u < 0 || v < 0 || u >= image.getWidth() || v >= image.getHeight()) {
            return false;
        }
        return ((image.getPixelRGBA(u, v) >>> 24) & 0xFF) > 16;
    }

    // Las seis caras de la caja (la distribución de la textura de Minecraft: ver ModelPart.Cube) y, en cada píxel pintado de su capa de
    // relieve, un cubito
    private static void addBox(List<Quad> out, GarmentShapes.Box b, NativeImage image) {
        float x0 = b.x() - b.grow();
        float x1 = b.x() + b.w() + b.grow();
        float y0 = b.y() - b.grow();
        float y1 = b.y() + b.h() + b.grow();
        float z0 = b.z() - b.grow();
        float z1 = b.z() + b.d() + b.grow();
        float cx = (x1 - x0) / b.w();
        float cy = (y1 - y0) / b.h();
        float cz = (z1 - z0) / b.d();
        float depth = b.depth();
        int w = b.w();
        int h = b.h();
        int d = b.d();
        int ru = b.ru();
        int rv = b.rv();
        // Arriba (en la textura: d..d+w, 0..d; la fila 0 es la de atrás)
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                int u = ru + d + i;
                int v = rv + j;
                if (painted(image, u, v)) {
                    voxel(out, x0 + i * cx, x0 + (i + 1) * cx, y0 - depth, y0, z1 - (j + 1) * cz, z1 - j * cz, u, v, 1);
                }
            }
        }
        // Abajo (d+w..d+2w, 0..d)
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                int u = ru + d + w + i;
                int v = rv + j;
                if (painted(image, u, v)) {
                    voxel(out, x0 + i * cx, x0 + (i + 1) * cx, y1, y1 + depth, z1 - (j + 1) * cz, z1 - j * cz, u, v, 0);
                }
            }
        }
        for (int j = 0; j < h; j++) {
            float ya = y0 + j * cy;
            float yb = y0 + (j + 1) * cy;
            int v = rv + d + j;
            // Lado derecho (-X; 0..d): de atrás a delante
            for (int i = 0; i < d; i++) {
                int u = ru + i;
                if (painted(image, u, v)) {
                    voxel(out, x0 - depth, x0, ya, yb, z1 - (i + 1) * cz, z1 - i * cz, u, v, 3);
                }
            }
            // Delante (-Z; d..d+w): de derecha a izquierda (de -X a +X)
            for (int i = 0; i < w; i++) {
                int u = ru + d + i;
                if (painted(image, u, v)) {
                    voxel(out, x0 + i * cx, x0 + (i + 1) * cx, ya, yb, z0 - depth, z0, u, v, 5);
                }
            }
            // Lado izquierdo (+X; d+w..2d+w): de delante a atrás
            for (int i = 0; i < d; i++) {
                int u = ru + d + w + i;
                if (painted(image, u, v)) {
                    voxel(out, x1, x1 + depth, ya, yb, z0 + i * cz, z0 + (i + 1) * cz, u, v, 2);
                }
            }
            // Detrás (+Z; 2d+w..2d+2w): de izquierda a derecha (de +X a -X)
            for (int i = 0; i < w; i++) {
                int u = ru + 2 * d + w + i;
                if (painted(image, u, v)) {
                    voxel(out, x1 - (i + 1) * cx, x1 - i * cx, ya, yb, z1, z1 + depth, u, v, 4);
                }
            }
        }
    }

    // Un cubito: todas sus caras menos la que toca la prenda ("inner": 0 = la de arriba (-Y), 1 = abajo (+Y), 2 = -X, 3 = +X, 4 = -Z,
    // 5 = +Z). Todas las caras con el color del mismo píxel
    private static void voxel(List<Quad> out, float x0, float x1, float y0, float y1, float z0, float z1, int u, int v, int inner) {
        float tu = (u + 0.5f) / 64.0f;
        float tv = (v + 0.5f) / 64.0f;
        float[] uv = { tu, tv, tu, tv, tu, tv, tu, tv };
        if (inner != 0) {
            out.add(new Quad(new float[] { x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1 }, 0, -1, 0, uv));
        }
        if (inner != 1) {
            out.add(new Quad(new float[] { x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0 }, 0, 1, 0, uv));
        }
        if (inner != 2) {
            out.add(new Quad(new float[] { x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0 }, -1, 0, 0, uv));
        }
        if (inner != 3) {
            out.add(new Quad(new float[] { x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1 }, 1, 0, 0, uv));
        }
        if (inner != 4) {
            out.add(new Quad(new float[] { x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0 }, 0, 0, -1, uv));
        }
        if (inner != 5) {
            out.add(new Quad(new float[] { x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1 }, 0, 0, 1, uv));
        }
    }
}
