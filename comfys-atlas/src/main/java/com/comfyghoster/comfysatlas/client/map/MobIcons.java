package com.comfyghoster.comfysatlas.client.map;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

// LAS CARAS DE LAS CRIATURAS para el mapa. No son dibujos hechos: se toma la cabeza del MODELO de cada una, con su textura de verdad, y se pinta vista de
// frente en un cuadro de 16 x 16. Así sale bien cualquiera, también las de otros mods y con el paquete de texturas que se lleve (y cada color de gato, de
// oveja, de caballo...). Las que no tienen cabeza (un slime, un pez) salen enteras. El borde es rojo en las hostiles.
// Cada cara se pinta una sola vez, la primera vez que se ve, y todas van en una imagen de 256 x 256
public final class MobIcons {
    public static final int CELL = 16;
    public static final int SHEET = 256;
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map/mob_icons");
    private static final int SLOTS = (SHEET / CELL) * (SHEET / CELL);
    private static final int OUTLINE = 0xFF24150C;
    private static final int OUTLINE_HOSTILE = 0xFFC02A22;

    private record Key(EntityType<?> type, ResourceLocation texture, boolean baby, boolean hostile) {
    }

    private static final Map<Key, Integer> ICONS = new HashMap<>();
    @Nullable
    private static DynamicTexture sheet;
    private static int used;
    private static long lastPainted = -1L;

    private MobIcons() {
    }

    // (al recargar los paquetes de recursos, las texturas pueden ser otras)
    public static void clear() {
        ICONS.clear();
        used = 0;
    }

    // El sitio de su cara en la imagen, o -1 si no se puede (o aún no toca: como mucho se pinta una por tick, para no dar tirones)
    public static int of(Mob mob, boolean hostile) {
        try {
            if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(mob) instanceof LivingEntityRenderer<?, ?> renderer)) {
                return -1;
            }
            Key key = new Key(mob.getType(), texture(renderer, mob), mob.isBaby(), hostile);
            Integer known = ICONS.get(key);
            if (known != null) {
                return known;
            }
            long now = mob.level().getGameTime();
            if (now == lastPainted) {
                return -1;
            }
            lastPainted = now;
            if (used >= SLOTS) {
                clear();
            }
            int slot = -1;
            int[] face = paint(renderer.getModel(), key.texture, hostile);
            if (face != null) {
                slot = used++;
                store(slot, face);
            }
            ICONS.put(key, slot);
            return slot;
        } catch (RuntimeException | LinkageError e) {
            // (un modelo raro de otro mod: se queda con su punto)
            ComfysAtlas.LOGGER.debug("Comfy's Atlas: no map icon for {}", mob.getType(), e);
            return -1;
        }
    }

    @SuppressWarnings("unchecked")
    private static ResourceLocation texture(LivingEntityRenderer<?, ?> renderer, Mob mob) {
        return ((LivingEntityRenderer<LivingEntity, ?>) renderer).getTextureLocation(mob);
    }

    private static void store(int slot, int[] face) {
        if (sheet == null) {
            sheet = new DynamicTexture(SHEET, SHEET, true);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, sheet);
        }
        NativeImage image = sheet.getPixels();
        int x0 = slot % (SHEET / CELL) * CELL;
        int y0 = slot / (SHEET / CELL) * CELL;
        for (int y = 0; y < CELL; y++) {
            for (int x = 0; x < CELL; x++) {
                image.setPixelRGBA(x0 + x, y0 + y, MapRegion.argbToAbgr(face[y * CELL + x]));
            }
        }
        sheet.upload();
    }

    // ---- Del modelo a un dibujo

    // Apunta los vértices que "dibuja" el modelo, en vez de mandarlos a la tarjeta gráfica
    private static final class Capture implements VertexConsumer {
        final List<float[]> points = new ArrayList<>();
        private float[] last = new float[6];

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            last = new float[] { x * 16.0f, y * 16.0f, z * 16.0f, 0, 0, 0 };
            points.add(last);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            last[3] = u;
            last[4] = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            last[5] = z;
            return this;
        }
    }

    @Nullable
    private static int[] paint(EntityModel<?> model, ResourceLocation texture, boolean hostile) {
        Capture capture = new Capture();
        for (ModelPart part : heads(model)) {
            PartPose pose = part.storePose();
            boolean visible = part.visible;
            part.xRot = part.yRot = part.zRot = 0.0f;
            part.visible = true;
            part.render(new PoseStack(), capture, 0, OverlayTexture.NO_OVERLAY);
            part.loadPose(pose);
            part.visible = visible;
        }
        boolean head = !capture.points.isEmpty();
        if (!head) {
            model.renderToBuffer(new PoseStack(), capture, 0, OverlayTexture.NO_OVERLAY, -1);
        }
        if (capture.points.size() < 4) {
            return null;
        }
        NativeImage skin = null;
        boolean ours = false;
        try {
            if (Minecraft.getInstance().getTextureManager().getTexture(texture) instanceof DynamicTexture dynamic) {
                skin = dynamic.getPixels();
            } else {
                try (InputStream in = Minecraft.getInstance().getResourceManager().open(texture)) {
                    skin = NativeImage.read(in);
                    ours = true;
                }
            }
            return skin == null ? null : frame(raster(capture.points, skin, head), hostile);
        } catch (java.io.IOException e) {
            return null;
        } finally {
            if (ours) {
                skin.close();
            }
        }
    }

    // Las piezas de la cabeza (vacío = no tiene: se dibuja entera)
    private static List<ModelPart> heads(EntityModel<?> model) {
        List<ModelPart> parts = new ArrayList<>();
        if (model instanceof HierarchicalModel<?> tree) {
            tree.getAnyDescendantWithName("head").ifPresent(parts::add);
        } else if (model instanceof HeadedModel headed) {
            parts.add(headed.getHead());
        } else if (model instanceof AgeableListModel<?>) {
            // (es un método protegido: cada animal dice ahí cuáles son las piezas de su cabeza, con el pico, el hocico...)
            for (Class<?> c = model.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    Method method = c.getDeclaredMethod("headParts");
                    method.setAccessible(true);
                    ((Iterable<?>) method.invoke(model)).forEach(part -> parts.add((ModelPart) part));
                    break;
                } catch (NoSuchMethodException e) {
                    // (lo dirá la clase de la que viene)
                } catch (ReflectiveOperationException | RuntimeException e) {
                    break;
                }
            }
        }
        return parts;
    }

    // Visto de frente, sin perspectiva: cada cara de cada caja, con su trozo de textura, y delante lo que está delante
    private static int[] raster(List<float[]> points, NativeImage skin, boolean head) {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (float[] p : points) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        // (una cabeza con el cuello pegado, como la del caballo o la llama: solo lo de arriba, que es la cara)
        if (head) {
            maxY = Math.min(maxY, minY + Math.max(6.0f, (maxX - minX) * 1.4f));
        }
        // (cabe entero en 14 píxeles: lo pequeño, a su tamaño; lo grande, encogido)
        float scale = Math.min(1.0f, (CELL - 2) / Math.max(1.0f, Math.max(maxX - minX, maxY - minY)));
        float cx = (minX + maxX) / 2.0f;
        float cy = (minY + maxY) / 2.0f;
        float half = (CELL - 2) / 2.0f;
        int n = CELL - 2;
        int[] color = new int[n * n];
        float[] depth = new float[n * n];
        java.util.Arrays.fill(depth, Float.MAX_VALUE);
        for (int q = 0; q + 3 < points.size(); q += 4) {
            for (int t = 0; t < 2; t++) {
                float[] a = points.get(q);
                float[] b = points.get(q + 1 + t);
                float[] c = points.get(q + 2 + t);
                float ax = (a[0] - cx) * scale + half;
                float ay = (a[1] - cy) * scale + half;
                float bx = (b[0] - cx) * scale + half;
                float by = (b[1] - cy) * scale + half;
                float dx = (c[0] - cx) * scale + half;
                float dy = (c[1] - cy) * scale + half;
                float area = (bx - ax) * (dy - ay) - (dx - ax) * (by - ay);
                if (Math.abs(area) < 1.0e-4f) {
                    continue;
                }
                int x0 = Math.max(0, Mth.floor(Math.min(ax, Math.min(bx, dx))));
                int x1 = Math.min(n - 1, Mth.ceil(Math.max(ax, Math.max(bx, dx))));
                int y0 = Math.max(0, Mth.floor(Math.min(ay, Math.min(by, dy))));
                int y1 = Math.min(n - 1, Mth.ceil(Math.max(ay, Math.max(by, dy))));
                for (int y = y0; y <= y1; y++) {
                    for (int x = x0; x <= x1; x++) {
                        float px = x + 0.5f;
                        float py = y + 0.5f;
                        if (py > (maxY - cy) * scale + half) {
                            continue;
                        }
                        float wb = ((px - ax) * (dy - ay) - (dx - ax) * (py - ay)) / area;
                        float wc = ((bx - ax) * (py - ay) - (px - ax) * (by - ay)) / area;
                        float wa = 1.0f - wb - wc;
                        if (wa < -1.0e-4f || wb < -1.0e-4f || wc < -1.0e-4f) {
                            continue;
                        }
                        float z = wa * a[2] + wb * b[2] + wc * c[2];
                        int at = y * n + x;
                        if (z >= depth[at] - 1.0e-4f) {
                            continue;
                        }
                        int u = Mth.clamp(Mth.floor((wa * a[3] + wb * b[3] + wc * c[3]) * skin.getWidth()), 0, skin.getWidth() - 1);
                        int v = Mth.clamp(Mth.floor((wa * a[4] + wb * b[4] + wc * c[4]) * skin.getHeight()), 0, skin.getHeight() - 1);
                        int texel = MapRegion.abgrToArgb(skin.getPixelRGBA(u, v));
                        if (texel >>> 24 < 100) {
                            continue;
                        }
                        depth[at] = z;
                        // (las caras de lado, algo más oscuras)
                        color[at] = shade(texel, Math.abs(a[5]) > 0.7f ? 1.0f : 0.78f);
                    }
                }
            }
        }
        return color;
    }

    private static int shade(int c, float f) {
        return 0xFF000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f);
    }

    // Centrada en su cuadro y con un borde de un píxel. null = no salió nada
    @Nullable
    private static int[] frame(int[] face, boolean hostile) {
        int n = CELL - 2;
        int[] out = new int[CELL * CELL];
        int solid = 0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (face[y * n + x] != 0) {
                    out[(y + 1) * CELL + x + 1] = face[y * n + x];
                    solid++;
                }
            }
        }
        if (solid < 6) {
            return null;
        }
        int[] done = out.clone();
        for (int y = 0; y < CELL; y++) {
            for (int x = 0; x < CELL; x++) {
                if (out[y * CELL + x] == 0 && (filled(out, x + 1, y) || filled(out, x - 1, y) || filled(out, x, y + 1) || filled(out, x, y - 1))) {
                    done[y * CELL + x] = hostile ? OUTLINE_HOSTILE : OUTLINE;
                }
            }
        }
        return done;
    }

    private static boolean filled(int[] c, int x, int y) {
        return x >= 0 && y >= 0 && x < CELL && y < CELL && c[y * CELL + x] != 0;
    }
}
