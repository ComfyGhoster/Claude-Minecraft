package com.comfyghoster.comfysatlas.client.map;

import java.io.InputStream;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.ClientQuests;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// EL MAPA DE LAS DOS PÁGINAS (en la mano). Una imagen de 256x128 (dos páginas de 128x128, una al lado de la otra) que se vuelve a componer
// 10 veces por segundo mientras llevas el Atlas: papel de fondo, el mapa alrededor del jugador encima "impreso" en el papel, la sombra
// del pliegue central, el viñeteado de los bordes, una pequeña rosa de los vientos y las marcas. El jugador queda en el centro (sobre el
// pliegue). Con "rotateMap", el mapa gira para que lo que miras quede siempre arriba
public final class HandMap {
    public static final int W = 256, H = 128;
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map/hand");
    private static final ResourceLocation PAPER = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/paper.png");

    @Nullable
    private static DynamicTexture texture;
    private static int[] paper;
    private static long lastUpdate = -100;
    // Lo que se dibujó por última vez (para colocar la flecha del jugador)
    public static float drawnYaw;

    private HandMap() {
    }

    public static ResourceLocation texture() {
        ensure();
        return TEXTURE;
    }

    private static void ensure() {
        if (texture != null) {
            return;
        }
        texture = new DynamicTexture(W, H, true);
        Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        paper = new int[64 * 64];
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(PAPER); NativeImage image = NativeImage.read(in)) {
            for (int y = 0; y < 64; y++) {
                for (int x = 0; x < 64; x++) {
                    paper[y * 64 + x] = MapRegion.abgrToArgb(image.getPixelRGBA(x % image.getWidth(), y % image.getHeight()));
                }
            }
        } catch (Exception e) {
            java.util.Arrays.fill(paper, 0xFFEAD9B0);
        }
    }

    // Recompone la imagen (como mucho cada 2 ticks)
    public static void update(Minecraft mc, boolean showMap) {
        ensure();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        if (now - lastUpdate < 2 && now >= lastUpdate) {
            return;
        }
        lastUpdate = now;
        NativeImage image = texture.getPixels();
        boolean rotate = Config.ROTATE_MAP.get();
        float zoom = (float) (double) Config.HAND_ZOOM.get();
        float yaw = player.getYRot();
        drawnYaw = yaw;
        double px = player.getX(), pz = player.getZ();
        float rad = yaw * Mth.DEG_TO_RAD;
        // Vectores del mapa: "derecha" y "arriba" de la página en el mundo
        double rx = 1, rz = 0, ux = 0, uz = -1;
        if (rotate) {
            ux = -Mth.sin(rad);
            uz = Mth.cos(rad);
            rx = -Mth.cos(rad);
            rz = -Mth.sin(rad);
        }
        // (el círculo que cubre las dos páginas aunque el mapa esté girado)
        boolean clouds = showMap && MapClouds.prepareHand(px, pz, Math.sqrt(W * W + H * H) / 2.0 / zoom, zoom);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int c = paper[(y & 63) * 64 + (x & 63)];
                if (showMap) {
                    double sx = (x - W / 2 + 0.5) / zoom, sy = (y - H / 2 + 0.5) / zoom;
                    int wx = Mth.floor(px + sx * rx - sy * ux);
                    int wz = Mth.floor(pz + sx * rz - sy * uz);
                    int m = MapStore.sample(wx, wz);
                    if ((m >>> 24) != 0) {
                        c = print(m, c);
                    }
                    // Nubes sobre lo que falta por explorar
                    int cloud = clouds ? MapClouds.handColor(px + sx * rx - sy * ux, pz + sx * rz - sy * uz) : 0;
                    if (cloud != 0) {
                        c = over(cloud, c);
                    }
                }
                c = pageShade(c, x, y);
                image.setPixelRGBA(x, y, MapRegion.argbToAbgr(c));
            }
        }
        if (showMap) {
            drawMarkers(mc, image, px, pz, zoom, rx, rz, ux, uz);
            if (!rotate) {
                compass(image, 10, 10);
            }
        }
        texture.upload();
    }

    // Un color con transparencia encima de otro
    private static int over(int top, int under) {
        int a = top >>> 24;
        int r = (((top >> 16) & 255) * a + ((under >> 16) & 255) * (255 - a)) / 255;
        int g = (((top >> 8) & 255) * a + ((under >> 8) & 255) * (255 - a)) / 255;
        int b = ((top & 255) * a + (under & 255) * (255 - a)) / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    // El mapa "impreso" en el papel: se mezcla con el grano del papel
    static int print(int map, int paperColor) {
        int r = (map >> 16) & 255, g = (map >> 8) & 255, b = map & 255;
        int pr = (paperColor >> 16) & 255, pg = (paperColor >> 8) & 255, pb = paperColor & 255;
        r = (r * 3 + r * pr / 236) / 4;
        g = (g * 3 + g * pg / 222) / 4;
        b = (b * 3 + b * pb / 190) / 4;
        return 0xFF000000 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
    }

    // Sombra del pliegue en el centro y viñeteado hacia los bordes de cada página
    static int pageShade(int c, int x, int y) {
        int local = x < W / 2 ? x : x - W / 2;
        float toSpine = x < W / 2 ? (W / 2 - 1 - x) : (x - W / 2);
        float f = 1f;
        if (toSpine < 10) {
            float t = 1 - toSpine / 10f;
            f *= 1 - t * t * 0.28f;
        }
        float edgeX = x < W / 2 ? local : (W / 2 - 1 - local);
        float edge = Math.min(edgeX, Math.min(y, H - 1 - y));
        if (edge < 8) {
            float t = 1 - edge / 8f;
            f *= 1 - t * t * 0.22f;
        }
        int r = (int) (((c >> 16) & 255) * f), g = (int) (((c >> 8) & 255) * f), b = (int) ((c & 255) * f * 0.97f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static void drawMarkers(Minecraft mc, NativeImage image, double px, double pz, float zoom, double rx, double rz, double ux,
            double uz) {
        // Las criaturas (debajo de las marcas): rojo = hostil, verde = amigable
        MapEntities.forEach(mc, 1.0f, dot -> {
            int[] p = toPage(BlockPos.containing(dot.x(), 0, dot.z()), px, pz, zoom, rx, rz, ux, uz);
            if (p != null) {
                dot(image, p[0], p[1], 0xFF2A160A);
                int c = MapRegion.argbToAbgr(dot.color());
                for (int i = -1; i <= 1; i++) {
                    set(image, p[0] + i, p[1], c);
                    set(image, p[0], p[1] + i, c);
                }
            }
        });
        // Misiones con un lugar: una X roja; puntos de muerte: una x oscura; chinchetas: un punto azul
        for (ClientQuests.MapTarget target : ClientQuests.mapTargets(mc.level)) {
            int[] p = toPage(target.pos(), px, pz, zoom, rx, rz, ux, uz);
            if (p != null) {
                cross(image, p[0], p[1], 3, 0xFFA8322A);
            }
        }
        String dim = mc.level.dimension().location().toString();
        for (MapStore.Marker marker : MapStore.markers()) {
            if (!marker.dimension().equals(dim)) {
                continue;
            }
            int[] p = toPage(new BlockPos(marker.x(), marker.y(), marker.z()), px, pz, zoom, rx, rz, ux, uz);
            if (p == null) {
                continue;
            }
            if (marker.type().equals("death")) {
                cross(image, p[0], p[1], 2, 0xFF2A2218);
            } else {
                dot(image, p[0], p[1], 0xFF3F6FB0);
            }
        }
    }

    @Nullable
    private static int[] toPage(BlockPos pos, double px, double pz, float zoom, double rx, double rz, double ux, double uz) {
        double dx = pos.getX() + 0.5 - px, dz = pos.getZ() + 0.5 - pz;
        // Inversa de la rotación (los vectores son ortonormales)
        double sx = dx * rx + dz * rz, sy = -(dx * ux + dz * uz);
        int x = (int) Math.floor(sx * zoom + W / 2.0), y = (int) Math.floor(sy * zoom + H / 2.0);
        if (x < 3 || y < 3 || x >= W - 3 || y >= H - 3) {
            return null;
        }
        return new int[] { x, y };
    }

    private static void cross(NativeImage image, int x, int y, int r, int argb) {
        int c = MapRegion.argbToAbgr(argb);
        for (int i = -r; i <= r; i++) {
            set(image, x + i, y + i, c);
            set(image, x + i, y - i, c);
            set(image, x + i + 1, y + i, c);
            set(image, x + i + 1, y - i, c);
        }
    }

    private static void dot(NativeImage image, int x, int y, int argb) {
        int c = MapRegion.argbToAbgr(argb);
        for (int j = -2; j <= 2; j++) {
            for (int i = -2; i <= 2; i++) {
                if (i * i + j * j <= 5) {
                    set(image, x + i, y + j, c);
                }
            }
        }
    }

    // Rosa de los vientos pequeña (norte arriba) con una N
    private static void compass(NativeImage image, int cx, int cy) {
        int ink = MapRegion.argbToAbgr(0xFF3B2A1A), red = MapRegion.argbToAbgr(0xFFA8322A);
        for (int i = 1; i <= 5; i++) {
            set(image, cx, cy - i, red);
            set(image, cx, cy + i, ink);
            set(image, cx - i, cy, ink);
            set(image, cx + i, cy, ink);
        }
        set(image, cx - 1, cy - 2, red);
        set(image, cx + 1, cy - 2, red);
        set(image, cx, cy, ink);
        // "N" de 3x5 encima
        int nx = cx - 1, ny = cy - 12;
        for (int j = 0; j < 5; j++) {
            set(image, nx, ny + j, ink);
            set(image, nx + 2, ny + j, ink);
        }
        set(image, nx + 1, ny + 1, ink);
        set(image, nx + 1, ny + 2, ink);
    }

    private static void set(NativeImage image, int x, int y, int abgr) {
        if (x >= 0 && y >= 0 && x < W && y < H) {
            image.setPixelRGBA(x, y, abgr);
        }
    }
}
