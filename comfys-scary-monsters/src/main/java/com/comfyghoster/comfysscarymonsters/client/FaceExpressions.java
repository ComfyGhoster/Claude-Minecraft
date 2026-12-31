package com.comfyghoster.comfysscarymonsters.client;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.AbstractVillager;

// CARAS de las criaturas al recibir golpes: unos instantes con los OJOS APRETADOS tras cada golpe y con los OJOS CERRADOS al morir.
// Se pintan sobre una COPIA de la textura del propio mob (la que esté usando: así vale también con paquetes de recursos), buscando sus
// ojos solos: en la cara (la parte de delante de la cabeza, que en estos modelos empieza en (8, 8) de una textura de 64 de ancho), los
// píxeles de la franja media que contrastan con la piel. Las texturas pintadas se guardan (una por textura y expresión) y se rehacen al
// recargar los recursos. Si en una textura no se encuentran los ojos, esa criatura no cambia de cara
public final class FaceExpressions {
    public enum Expression {
        HURT, DEAD
    }

    private record Key(ResourceLocation base, Expression expression) {
    }

    private static final Map<Key, ResourceLocation> PAINTED = new HashMap<>();
    private static final List<DynamicTexture> TEXTURES = new ArrayList<>();

    private FaceExpressions() {
    }

    // Las criaturas con la cabeza de siempre en la esquina de su textura: ancho y alto de su cara (en píxeles de una textura de 64)
    private static int[] faceSize(LivingEntity entity) {
        if (entity instanceof AbstractVillager || entity instanceof AbstractIllager || entity instanceof Witch || entity instanceof IronGolem) {
            return new int[] { 8, 10 };
        }
        if (entity instanceof AbstractPiglin) {
            return new int[] { 10, 8 };
        }
        if (entity instanceof Zombie || entity instanceof AbstractSkeleton) {
            return new int[] { 8, 8 };
        }
        return null;
    }

    // La textura con la que dibujar a esta criatura ahora (la suya, o una copia con la cara cambiada)
    public static ResourceLocation swap(LivingEntity entity, ResourceLocation base) {
        if (base == null || !ClientConfig.FACE_EXPRESSIONS.get() || !ReactionClient.reacts(entity)) {
            return base;
        }
        Expression expression = entity.deathTime > 0 && ClientConfig.DEATH_ANIMATIONS.get() ? Expression.DEAD
                : ReactionClient.hurtFace(entity) && ClientConfig.HIT_REACTIONS.get() ? Expression.HURT : null;
        if (expression == null) {
            return base;
        }
        int[] size = faceSize(entity);
        if (size == null) {
            return base;
        }
        Key key = new Key(base, expression);
        ResourceLocation painted = PAINTED.get(key);
        if (painted == null && !PAINTED.containsKey(key)) {
            painted = paint(base, expression, size[0], size[1]);
            PAINTED.put(key, painted);
        }
        return painted != null ? painted : base;
    }

    // Al recargar los recursos: se olvidan las copias (se rehacen al volver a hacer falta)
    public static void clear() {
        for (DynamicTexture texture : TEXTURES) {
            texture.close();
        }
        TEXTURES.clear();
        PAINTED.clear();
    }

    private static ResourceLocation paint(ResourceLocation base, Expression expression, int faceW, int faceH) {
        Minecraft mc = Minecraft.getInstance();
        try (InputStream in = mc.getResourceManager().open(base)) {
            NativeImage image = NativeImage.read(in);
            double scale = image.getWidth() / 64.0;
            int fx = (int) Math.round(8 * scale);
            int fy = (int) Math.round(8 * scale);
            int fw = (int) Math.round(faceW * scale);
            int fh = (int) Math.round(faceH * scale);
            boolean painted = false;
            try {
                painted = paintFace(image, fx, fy, fw, fh, expression, Math.max(1, (int) Math.round(scale)));
            } finally {
                if (!painted) {
                    image.close();
                }
            }
            if (!painted) {
                return null;
            }
            DynamicTexture texture = new DynamicTexture(image);
            TEXTURES.add(texture);
            String path = "face/" + base.getNamespace() + "/" + base.getPath().replace('/', '_').replace(".png", "") + "_"
                    + expression.name().toLowerCase(java.util.Locale.ROOT);
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, path);
            mc.getTextureManager().register(id, texture);
            return id;
        } catch (Exception e) {
            ComfysScaryMonsters.LOGGER.debug("No face expression for {}", base, e);
            return null;
        }
    }

    // ---- Encontrar los ojos y pintar la expresión

    private static int abgr(int r, int g, int b) {
        return 0xFF000000 | (b << 16) | (g << 8) | r;
    }

    private static int red(int c) {
        return c & 0xFF;
    }

    private static int green(int c) {
        return (c >> 8) & 0xFF;
    }

    private static int blue(int c) {
        return (c >> 16) & 0xFF;
    }

    private static int alpha(int c) {
        return (c >>> 24) & 0xFF;
    }

    private static double luminance(int c) {
        return 0.299 * red(c) + 0.587 * green(c) + 0.114 * blue(c);
    }

    private static boolean paintFace(NativeImage image, int fx, int fy, int fw, int fh, Expression expression, int px) {
        if (fx + fw > image.getWidth() || fy + fh > image.getHeight()) {
            return false;
        }
        // La piel: el color medio (mediana de la luz) de la cara
        double[] lums = new double[fw * fh];
        int count = 0;
        for (int y = fy; y < fy + fh; y++) {
            for (int x = fx; x < fx + fw; x++) {
                int c = image.getPixelRGBA(x, y);
                if (alpha(c) > 128) {
                    lums[count++] = luminance(c);
                }
            }
        }
        if (count < fw * fh / 2) {
            return false;
        }
        double[] sorted = Arrays.copyOf(lums, count);
        Arrays.sort(sorted);
        double skin = sorted[count / 2];
        // Los ojos: en la franja media de la cara, los píxeles que contrastan con la piel; uno a cada lado
        int bandTop = fy + (int) Math.round(fh * 0.25);
        int bandBottom = fy + (int) Math.round(fh * 0.7);
        int[][] boxes = new int[2][];
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? fx : fx + fw / 2;
            int x1 = side == 0 ? fx + fw / 2 : fx + fw;
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int maxX = -1;
            int maxY = -1;
            for (int y = bandTop; y < bandBottom; y++) {
                for (int x = x0; x < x1; x++) {
                    int c = image.getPixelRGBA(x, y);
                    if (alpha(c) > 128 && Math.abs(luminance(c) - skin) > 38.0) {
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);
                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            // (un "ojo" demasiado grande no es un ojo: será el pelo, la nariz o una mancha)
            if (maxX >= 0 && maxX - minX < fw / 2 && maxY - minY <= Math.max(3 * px, fh / 3)) {
                boxes[side] = new int[] { minX, minY, maxX, maxY };
            }
        }
        if (boxes[0] == null && boxes[1] == null) {
            return false;
        }
        for (int[] box : boxes) {
            if (box == null) {
                continue;
            }
            // El color más oscuro del ojo (para dibujar) y se borra el ojo con la piel de encima de cada columna
            int ink = abgr(25, 20, 18);
            double darkest = 999.0;
            for (int y = box[1]; y <= box[3]; y++) {
                for (int x = box[0]; x <= box[2]; x++) {
                    int c = image.getPixelRGBA(x, y);
                    if (luminance(c) < darkest) {
                        darkest = luminance(c);
                        ink = c;
                    }
                }
            }
            if (darkest > skin) {
                // (ojos claros sobre piel oscura: se dibuja con un tono muy oscuro)
                ink = abgr(20, 18, 16);
            }
            for (int x = box[0]; x <= box[2]; x++) {
                int above = image.getPixelRGBA(x, Math.max(fy, box[1] - px));
                for (int y = box[1]; y <= box[3]; y++) {
                    image.setPixelRGBA(x, y, above);
                }
            }
            int cx = (box[0] + box[2]) / 2;
            int cy = (box[1] + box[3]) / 2;
            if (expression == Expression.HURT) {
                // Ojo apretado: una raya en la parte de abajo del ojo, un poco más ancha
                int y = box[3];
                for (int x = box[0] - (box[2] - box[0] < px ? px : 0); x <= box[2]; x++) {
                    for (int k = 0; k < px; k++) {
                        set(image, x, y - k, ink, fx, fy, fw, fh);
                    }
                }
            } else {
                // Ojo cerrado (muerto): una raya plana a media altura del ojo
                for (int x = box[0]; x <= box[2]; x++) {
                    for (int k = 0; k < px; k++) {
                        set(image, x, cy + k, ink, fx, fy, fw, fh);
                    }
                }
            }
        }
        return true;
    }

    private static void set(NativeImage image, int x, int y, int color, int fx, int fy, int fw, int fh) {
        if (x >= fx && y >= fy && x < fx + fw && y < fy + fh) {
            image.setPixelRGBA(x, y, color);
        }
    }
}
