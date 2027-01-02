package com.comfyghoster.comfysatlas.client.map;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.ClientQuests;
import com.comfyghoster.comfysatlas.client.BookSkin;
import com.comfyghoster.comfysatlas.client.screen.AtlasArt;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// EL MAPA DE LAS DOS PÁGINAS (en la mano). Una imagen de 256x128 (dos páginas de 128x128, una al lado de la otra) que se vuelve a componer
// 10 veces por segundo mientras llevas el Atlas (el terreno, siempre el mismo dibujo: StillMap; las nubes y las marcas, vivas): papel de fondo, el mapa alrededor del jugador encima "impreso" en el papel, la sombra
// del pliegue central, el viñeteado de los bordes, una pequeña rosa de los vientos y las marcas. El jugador queda en el centro (sobre el
// pliegue). Con "rotateMap", el mapa gira para que lo que miras quede siempre arriba
public final class HandMap {
    public static final int W = 256, H = 128;
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map/hand");
    // El rectángulo del mapa dentro de las dos páginas, de esquinas redondas
    private static final int X0 = 11, Y0 = 9, X1 = W - 11, Y1 = H - 9, RADIUS = 9;

    @Nullable
    private static DynamicTexture texture;
    private static int[] paper;
    // El marco a tinta y la sombra de dentro, que van encima del mapa (ARGB)
    private static int[] frame;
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
        paper = BookSkin.get().blank().px;
        frame = new int[W * H];
        AtlasArt.Canvas line = AtlasArt.mapFrame(X1 - X0, Y1 - Y0, RADIUS);
        for (int y = 0; y < line.h; y++) {
            System.arraycopy(line.px, y * line.w, frame, (Y0 - 3 + y) * W + X0 - 3, line.w);
        }
    }

    // Al abrir o cerrar el libro: el terreno se vuelve a mirar
    public static void refresh() {
        StillMap.refresh();
        lastUpdate = -100;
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
        StillMap.prepare(zoom);
        // (de píxel en píxel: así el dibujo se desliza entero)
        double px = Math.floor(player.getX() * zoom) / zoom, pz = Math.floor(player.getZ() * zoom) / zoom;
        float rad = yaw * Mth.DEG_TO_RAD;
        // Vectores del mapa: "derecha" y "arriba" de la página en el mundo
        double rx = 1, rz = 0, ux = 0, uz = -1;
        if (rotate) {
            ux = -Mth.sin(rad);
            uz = Mth.cos(rad);
            rx = -Mth.cos(rad);
            rz = -Mth.sin(rad);
        }
        centerX = px;
        centerZ = pz;
        rightX = rx;
        rightZ = rz;
        upX = ux;
        upZ = uz;
        scale = zoom;
        // (el círculo que cubre las dos páginas aunque el mapa esté girado)
        boolean clouds = showMap && MapClouds.prepareHand(px, pz, Math.sqrt(W * W + H * H) / 2.0 / zoom, zoom);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int c = paper[y * W + x];
                if ((c >>> 24) == 0) {
                    // (las puntas de las hojas, redondas)
                    image.setPixelRGBA(x, y, 0);
                    continue;
                }
                if (showMap && AtlasArt.inside(x, y, X0, Y0, X1, Y1, RADIUS)) {
                    double sx = (x - W / 2 + 0.5) / zoom, sy = (y - H / 2 + 0.5) / zoom;
                    int m = StillMap.at(px + sx * rx - sy * ux, pz + sx * rz - sy * uz);
                    if ((m >>> 24) != 0) {
                        c = print(m, c);
                    }
                    // Nubes sobre lo que falta por explorar
                    int cloud = clouds ? MapClouds.handColor(px + sx * rx - sy * ux, pz + sx * rz - sy * uz) : 0;
                    if (cloud != 0) {
                        c = over(cloud, c);
                    }
                    c = spineShade(c, x);
                }
                if (showMap && frame[y * W + x] != 0) {
                    c = over(frame[y * W + x], c);
                }
                image.setPixelRGBA(x, y, MapRegion.argbToAbgr(c));
            }
        }
        if (showMap) {
            drawMarkers(mc, image, px, pz, zoom, rx, rz, ux, uz);
            if (!rotate) {
                compass(image, X0 + 11, Y0 + 11);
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

    // La sombra de la costura sobre el mapa: la hoja se hunde hacia el centro
    private static int spineShade(int c, int x) {
        float in = Math.abs(x + 0.5f - W / 2.0f);
        if (in >= 14.0f) {
            return c;
        }
        float t = 1.0f - in / 14.0f;
        float f = 1.0f - t * t * 0.45f;
        return 0xFF000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f);
    }

    private static void drawMarkers(Minecraft mc, NativeImage image, double px, double pz, float zoom, double rx, double rz, double ux,
            double uz) {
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
        if (x < X0 + 3 || y < Y0 + 3 || x >= X1 - 3 || y >= Y1 - 3) {
            return null;
        }
        return new int[] { x, y };
    }

    // (con qué se dibujó el mapa la última vez: el centro, la escala y hacia dónde van la derecha y el arriba de la página)
    private static double centerX, centerZ, rightX, rightZ, upX, upZ;
    private static float scale = 1.0f;

    // Dónde cae un punto del mundo en las páginas: x de -1 (borde izquierdo) a 1, z de -0.5 (arriba) a 0.5. null = fuera del mapa
    @Nullable
    public static float[] onPages(double wx, double wz) {
        double dx = wx - centerX, dz = wz - centerZ;
        double x = (dx * rightX + dz * rightZ) * scale + W / 2.0, y = -(dx * upX + dz * upZ) * scale + H / 2.0;
        if (x < X0 + 4 || y < Y0 + 4 || x >= X1 - 4 || y >= Y1 - 4) {
            return null;
        }
        return new float[] { (float) (x / (W / 2.0) - 1.0), (float) (y / H - 0.5) };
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
