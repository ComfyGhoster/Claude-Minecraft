package com.comfyghoster.comfystales.client;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.GarmentShapes;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;

// El RELIEVE de las prendas, como la segunda capa de las skins con mods como 3D Skin Layers: cada caja con relieve (GarmentShapes) tiene
// en la textura una "capa de relieve" con su misma distribución; cada píxel pintado ahí se convierte en un cubito que sale de esa cara del
// modelo, del color de ese píxel (cuellos, puños, hebillas, botones, el pompón, la paja suelta del ala...). Así el dibujo decide la
// forma: para cambiar el relieve basta con pintar la textura.
// Los cubitos se calculan una vez por prenda (al primer uso, leyendo la textura) y se vuelven a calcular si se recargan los recursos
public final class GarmentRelief {
    // Una cara de un cubito: sus 4 esquinas (píxeles del modelo, en el espacio de la pieza), su normal y el píxel de la textura
    private record Quad(float[] corners, float nx, float ny, float nz, float u, float v) {
    }

    private static final Map<String, Map<GarmentShapes.Part, List<Quad>>> MESHES = new HashMap<>();
    // Los de las cajas de debajo de la rodilla o del codo (se dibujan con la bisagra de esa parte: ver GarmentBend)
    private static final Map<String, Map<GarmentShapes.Part, List<Quad>>> LOWER_MESHES = new HashMap<>();
    // Los de debajo del centro de una caja que bendy-lib dobla por su centro y no por la articulación (botas a media pierna...)
    private static final Map<String, Map<GarmentShapes.Part, List<Quad>>> CENTER_MESHES = new HashMap<>();

    private GarmentRelief() {
    }

    // Al recargar los recursos (F3+T, packs de recursos): se vuelven a leer las texturas
    // (solo para DevBendTest: false = como antes, todo el relieve de las mangas y perneras enteras con la parte de arriba, para comparar)
    static boolean splitAtJoint = true;

    public static void clear() {
        MESHES.clear();
        LOWER_MESHES.clear();
        CENTER_MESHES.clear();
    }

    // Dibuja el relieve de la prenda con la postura del modelo (ya copiada del cuerpo que la lleva)
    public static void render(String id, ResourceLocation texture, HumanoidModel<?> model, PoseStack pose, VertexConsumer buffer, int light,
            int overlay) {
        Map<GarmentShapes.Part, List<Quad>> mesh = MESHES.computeIfAbsent(id, key -> build(key, texture));
        draw(mesh, model, pose, buffer, light, overlay, null);
        draw(LOWER_MESHES.getOrDefault(id, Map.of()), model, pose, buffer, light, overlay, GarmentBend.LOWER);
        draw(CENTER_MESHES.getOrDefault(id, Map.of()), model, pose, buffer, light, overlay, GarmentBend.CENTER);
    }

    private static void draw(Map<GarmentShapes.Part, List<Quad>> mesh, HumanoidModel<?> model, PoseStack pose, VertexConsumer buffer,
            int light, int overlay, String child) {
        if (mesh.isEmpty()) {
            return;
        }
        for (Map.Entry<GarmentShapes.Part, List<Quad>> entry : mesh.entrySet()) {
            ModelPart part = partOf(model, entry.getKey());
            if (!part.visible || entry.getValue().isEmpty()) {
                continue;
            }
            pose.pushPose();
            // (en los bebés, como hace Minecraft con su modelo: la cabeza y el resto encogidos; si no, el relieve sale de tamaño adulto)
            if (model.young) {
                babyScale(pose, entry.getKey() == GarmentShapes.Part.HEAD);
            }
            part.translateAndRotate(pose);
            if (child != null) {
                if (!part.hasChild(child)) {
                    pose.popPose();
                    continue;
                }
                part.getChild(child).translateAndRotate(pose);
            }
            PoseStack.Pose last = pose.last();
            for (Quad quad : entry.getValue()) {
                float[] c = quad.corners();
                for (int i = 0; i < 4; i++) {
                    buffer.addVertex(last, c[i * 3] / 16.0f, c[i * 3 + 1] / 16.0f, c[i * 3 + 2] / 16.0f).setColor(-1).setUv(quad.u(), quad.v())
                            .setOverlay(overlay).setLight(light).setNormal(last, quad.nx(), quad.ny(), quad.nz());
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

    // ---- Construir los cubitos a partir de la textura

    private static Map<GarmentShapes.Part, List<Quad>> build(String id, ResourceLocation texture) {
        Map<GarmentShapes.Part, List<Quad>> mesh = new EnumMap<>(GarmentShapes.Part.class);
        GarmentShapes.Shape shape = GarmentShapes.of(id);
        if (shape == null) {
            return mesh;
        }
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture); NativeImage image = NativeImage.read(in)) {
            // (la primera caja de cada brazo y pierna: bendy-lib solo dobla esa, y por su centro)
            Map<GarmentShapes.Part, GarmentShapes.Box> firstBoxes = GarmentBend.firstBoxes(shape);
            for (GarmentShapes.Box box : shape.boxes()) {
                boolean first = firstBoxes.get(box.part()) == box;
                if (box.hasRelief() && GarmentBend.isLower(box)) {
                    addBox(LOWER_MESHES.computeIfAbsent(id, k -> new EnumMap<>(GarmentShapes.Part.class))
                            .computeIfAbsent(box.part(), p -> new ArrayList<>()), GarmentBend.shifted(box), image);
                } else if (box.hasRelief() && first && splitAtJoint) {
                    // La caja de brazo o pierna que dobla bendy-lib (mangas, perneras, botas): los cubitos de debajo de donde se dobla (su
                    // centro: el codo o la rodilla si es entera) van con una pieza hija que se dobla igual (puños, bajos vueltos, la vuelta
                    // de las botas); si no, se quedaban rectos, flotando fuera del brazo o de la pierna doblados
                    List<Quad> all = new ArrayList<>();
                    addBox(all, box, image);
                    float joint = GarmentBend.bendCenter(box);
                    List<Quad> upper = mesh.computeIfAbsent(box.part(), p -> new ArrayList<>());
                    List<Quad> below = (GarmentBend.bendsOffJoint(box) ? CENTER_MESHES : LOWER_MESHES)
                            .computeIfAbsent(id, k -> new EnumMap<>(GarmentShapes.Part.class))
                            .computeIfAbsent(box.part(), p -> new ArrayList<>());
                    for (Quad quad : all) {
                        float[] c = quad.corners();
                        float y = (c[1] + c[4] + c[7] + c[10]) / 4.0f;
                        if (y > joint) {
                            float[] shifted = c.clone();
                            for (int i = 1; i < shifted.length; i += 3) {
                                shifted[i] -= joint;
                            }
                            below.add(new Quad(shifted, quad.nx(), quad.ny(), quad.nz(), quad.u(), quad.v()));
                        } else {
                            upper.add(quad);
                        }
                    }
                } else if (box.hasRelief()) {
                    addBox(mesh.computeIfAbsent(box.part(), p -> new ArrayList<>()), box, image);
                }
            }
        } catch (Exception e) {
            ComfysTales.LOGGER.warn("Could not read the relief layer of garment {}", id, e);
        }
        return mesh;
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
        if (inner != 0) {
            out.add(new Quad(new float[] { x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1 }, 0, -1, 0, tu, tv));
        }
        if (inner != 1) {
            out.add(new Quad(new float[] { x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0 }, 0, 1, 0, tu, tv));
        }
        if (inner != 2) {
            out.add(new Quad(new float[] { x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0 }, -1, 0, 0, tu, tv));
        }
        if (inner != 3) {
            out.add(new Quad(new float[] { x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1 }, 1, 0, 0, tu, tv));
        }
        if (inner != 4) {
            out.add(new Quad(new float[] { x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0 }, 0, 0, -1, tu, tv));
        }
        if (inner != 5) {
            out.add(new Quad(new float[] { x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1 }, 0, 0, 1, tu, tv));
        }
    }
}
