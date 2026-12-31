package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

// LA FORMA DE UN ARCO: hacia dónde dispara, hacia dónde van sus brazos y dónde está la empuñadura, MEDIDO en su modelo. En el de Minecraft el
// arco está dibujado en diagonal; un paquete de texturas puede traer otro modelo (Vanilla Mashup: en 3D, de pie y más arriba) y, si se da por
// hecho el de siempre, el arco queda torcido en la mano. Cómo se mide: se cogen los puntos pintados del modelo (los transparentes no cuentan);
// la dirección en la que más se alargan son los brazos, la que menos, el grosor, y la que queda, la del disparo (la cuerda une las puntas; la
// madera sale hacia el otro lado).
// (Copia de la de Comfy's Animations, que la usa al tensar; aquí, para el arco en reposo: cada mod funciona solo. Si se cambia una, cambiar la otra)
final class BowShape {
    // El de Minecraft (y lo que se usa si un modelo no se puede medir). Píxeles, desde el centro del objeto
    static final BowShape VANILLA = new BowShape(new Vector3f(-1.0f, 1.0f, 0.0f).normalize(), new Vector3f(1.0f, 1.0f, 0.0f).normalize(),
            new Vector3f(-2.5f, 2.5f, 0.0f), 1.0f);
    // En el dibujo de Minecraft: de punta a punta, y de la madera de delante al centro de la empuñadura
    private static final float VANILLA_LENGTH = 19.17f;
    private static final float WOOD_TO_GRIP = 1.08f;

    // Hacia dónde sale la flecha y hacia dónde va el brazo de arriba (a escuadra), la empuñadura y el tamaño (1 = el de Minecraft)
    final Vector3f arrow;
    final Vector3f limbs;
    final Vector3f grip;
    final float size;

    private static BakedModel lastModel;
    private static BowShape last = VANILLA;

    private BowShape(Vector3f arrow, Vector3f limbs, Vector3f grip, float size) {
        this.arrow = arrow;
        this.limbs = limbs;
        this.grip = grip;
        this.size = size;
    }

    // El modelo sin tensar (los de tensar llevan la flecha, que estorba para medir; van en la misma posición)
    static BakedModel model(ItemStack bow) {
        return Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(bow);
    }

    // (se mide una vez por modelo: al cambiar de paquete de texturas, el modelo es otro)
    static BowShape of(ItemStack bow) {
        BakedModel model = model(bow);
        if (model != lastModel) {
            lastModel = model;
            BowShape measured = null;
            try {
                measured = measure(model);
            } catch (RuntimeException e) {
                // (un modelo raro de otro mod: se queda con el de Minecraft)
            }
            last = measured == null ? VANILLA : measured;
        }
        return last;
    }

    private static BowShape measure(BakedModel model) {
        List<Vector3f> points = new ArrayList<>();
        RandomSource random = RandomSource.create(42L);
        for (int i = 0; i <= 6; i++) {
            random.setSeed(42L);
            for (BakedQuad quad : model.getQuads(null, i == 6 ? null : Direction.from3DDataValue(i), random)) {
                sample(quad, points);
            }
        }
        if (points.size() < 30) {
            return null;
        }
        Vector3f mean = new Vector3f();
        for (Vector3f p : points) {
            mean.add(p);
        }
        mean.div(points.size());
        // Cuánto se alarga en cada dirección (la matriz de covarianza)
        Matrix3f spread = new Matrix3f().zero();
        for (Vector3f p : points) {
            Vector3f d = new Vector3f(p).sub(mean);
            spread.add(new Matrix3f(d.x * d.x, d.x * d.y, d.x * d.z, d.y * d.x, d.y * d.y, d.y * d.z, d.z * d.x, d.z * d.y, d.z * d.z));
        }
        spread.scale(1.0f / points.size());
        Vector3f limbs = longest(spread, null);
        Vector3f across = longest(spread, limbs);
        if (limbs == null || across == null) {
            return null;
        }
        if (Math.abs(limbs.y) > 0.05f ? limbs.y < 0.0f : limbs.x < 0.0f) {
            limbs.negate();
        }
        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;
        for (Vector3f p : points) {
            low = Math.min(low, p.dot(limbs));
            high = Math.max(high, p.dot(limbs));
        }
        float middle = (low + high) / 2.0f;
        float half = (high - low) / 2.0f;
        // Las puntas (donde se ata la cuerda) y lo que más sale a cada lado en el centro
        float tips = 0.0f;
        int count = 0;
        float front = -Float.MAX_VALUE;
        float back = Float.MAX_VALUE;
        for (Vector3f p : points) {
            float along = Math.abs(p.dot(limbs) - middle);
            float side = p.dot(across);
            if (along > half * 0.88f) {
                tips += side;
                count++;
            } else if (along < half * 0.2f) {
                front = Math.max(front, side);
                back = Math.min(back, side);
            }
        }
        if (count == 0 || front < back) {
            return null;
        }
        tips /= count;
        float size = half * 2.0f / VANILLA_LENGTH;
        if (tips - back > front - tips) {
            across.negate();
            front = -back;
        }
        Vector3f thickness = new Vector3f(limbs).cross(across);
        Vector3f grip = new Vector3f(across).mul(front - WOOD_TO_GRIP * size).add(new Vector3f(limbs).mul(middle))
                .add(new Vector3f(thickness).mul(mean.dot(thickness)));
        return new BowShape(across, limbs, grip, size);
    }

    // La dirección en la que más se alarga (a escuadra de "not"), acercándose poco a poco (iteración de potencias)
    private static Vector3f longest(Matrix3f spread, Vector3f not) {
        Vector3f best = null;
        float most = 1.0E-4f;
        for (Vector3f v : new Vector3f[] { new Vector3f(1.0f, 0.3f, 0.1f), new Vector3f(0.1f, 1.0f, 0.3f), new Vector3f(0.3f, 0.1f, 1.0f) }) {
            for (int i = 0; i < 60; i++) {
                spread.transform(v);
                if (not != null) {
                    v.sub(new Vector3f(not).mul(v.dot(not)));
                }
                if (v.lengthSquared() < 1.0E-12f) {
                    break;
                }
                v.normalize();
            }
            float along = spread.transform(new Vector3f(v)).dot(v);
            if (v.lengthSquared() > 0.5f && along > most) {
                most = along;
                best = v;
            }
        }
        return best;
    }

    // Los puntos pintados de una cara (píxeles, desde el centro del objeto), uno por píxel más o menos
    private static void sample(BakedQuad quad, List<Vector3f> points) {
        int[] data = quad.getVertices();
        int stride = data.length / 4;
        Vector3f[] corner = new Vector3f[4];
        float[] u = new float[4];
        float[] v = new float[4];
        for (int i = 0; i < 4; i++) {
            int at = i * stride;
            corner[i] = new Vector3f(Float.intBitsToFloat(data[at]), Float.intBitsToFloat(data[at + 1]), Float.intBitsToFloat(data[at + 2]))
                    .sub(0.5f, 0.5f, 0.5f).mul(16.0f);
            u[i] = Float.intBitsToFloat(data[at + 4]);
            v[i] = Float.intBitsToFloat(data[at + 5]);
        }
        // (las caras sin grosor no se ven: algunos modelos las traen)
        if (corner[0].distance(corner[1]) < 0.01f || corner[0].distance(corner[3]) < 0.01f) {
            return;
        }
        TextureAtlasSprite sprite = quad.getSprite();
        SpriteContents contents = sprite.contents();
        int across = steps(corner[0], corner[1]);
        int down = steps(corner[0], corner[3]);
        for (int i = 0; i < across; i++) {
            for (int j = 0; j < down; j++) {
                float a = (i + 0.5f) / across;
                float b = (j + 0.5f) / down;
                int x = (int) (sprite.getUOffset(mix(u, a, b)) * contents.width());
                int y = (int) (sprite.getVOffset(mix(v, a, b)) * contents.height());
                // (por debajo de 26 de 255, Minecraft no lo dibuja: hay paquetes con píxeles casi invisibles)
                if ((contents.getOriginalImage().getPixelRGBA(Math.clamp(x, 0, contents.width() - 1), Math.clamp(y, 0, contents.height() - 1)) >>> 24) < 26) {
                    continue;
                }
                Vector3f top = new Vector3f(corner[0]).lerp(corner[1], a);
                points.add(top.lerp(new Vector3f(corner[3]).lerp(corner[2], a), b));
            }
        }
    }

    private static int steps(Vector3f from, Vector3f to) {
        return Math.clamp(Math.round(from.distance(to)), 1, 32);
    }

    private static float mix(float[] c, float a, float b) {
        return (c[0] * (1.0f - a) + c[1] * a) * (1.0f - b) + (c[3] * (1.0f - a) + c[2] * a) * b;
    }

    // La empuñadura, desde el punto de la mano (píxeles, con el sitio y el giro que ese modelo tiene en tercera persona: ItemTransform.apply)
    Vector3f gripInHand(boolean leftHand, ItemTransform display) {
        float d = (float) (Math.PI / 180.0);
        float s = leftHand ? -1.0f : 1.0f;
        Vector3f point = new Vector3f(grip);
        new Quaternionf().rotationXYZ(display.rightRotation.x() * d, s * display.rightRotation.y() * d, s * display.rightRotation.z() * d).transform(point);
        point.mul(display.scale.x(), display.scale.y(), display.scale.z());
        new Quaternionf().rotationXYZ(display.rotation.x() * d, s * display.rotation.y() * d, s * display.rotation.z() * d).transform(point);
        return point.add(s * display.translation.x() * 16.0f, display.translation.y() * 16.0f, display.translation.z() * 16.0f);
    }
}
