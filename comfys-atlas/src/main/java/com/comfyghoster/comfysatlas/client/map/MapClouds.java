package com.comfyghoster.comfysatlas.client.map;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// LAS NUBES DE LO QUE FALTA POR EXPLORAR: cubren el papel en blanco de los tres mapas (el grande, el de la pantalla y el de la mano), se mueven
// despacio con el viento y se abren cuando llegas. Lo explorado lo sabe cada región, por trozos (MapRegion.cover); el dibujo es cosa de
// CloudPainter. Cada mapa tiene su lámina de nubes, que se repinta unas 12 veces por segundo
public final class MapClouds {
    private static final long REPAINT_MS = 80L;
    // Lo que tarda en despejarse lo recién explorado
    private static final float CLEAR_MS = 1300.0f;
    // Lo que se puede mover la vista entre dos repintados, en píxeles de nube
    private static final int SLACK = 5;
    // (y lo que se pinta de más por cada lado: las bolas del borde dependen de lo que hay alrededor)
    private static final int MARGIN = SLACK + CloudPainter.REACH;

    private static final Sheet TAB = new Sheet("map/clouds_tab");
    private static final Sheet HUD = new Sheet("map/clouds_hud");
    private static final Sheet HAND = new Sheet(null);
    private static long lastClear = Util.getMillis();

    private MapClouds() {
    }

    // En la vista grande: quien llama ha puesto pose() en el centro de la vista, con 1 unidad = 1 bloque
    public static void drawTab(GuiGraphics g, double camX, double camZ, double halfW, double halfH, float zoom) {
        TAB.draw(g, camX, camZ, halfW, halfH, 2.0 / zoom);
    }

    // En el mapa de la pantalla, más pequeño: con más detalle
    static void drawHud(GuiGraphics g, double camX, double camZ, double reach, float zoom) {
        HUD.draw(g, camX, camZ, reach, reach, 1.0 / zoom);
    }

    // El mapa de la mano se pinta píxel a píxel: primero se prepara su lámina y luego se pregunta el color (ARGB, 0 = nada) de cada punto
    static boolean prepareHand(double camX, double camZ, double reach, float zoom) {
        if (!Config.SHOW_CLOUDS.get()) {
            return false;
        }
        HAND.update(camX, camZ, reach, reach, 1.5 / zoom);
        return true;
    }

    static int handColor(double wx, double wz) {
        return HAND.at(wx, wz);
    }

    private static void clear() {
        long now = Util.getMillis();
        float step = (now - lastClear) / CLEAR_MS;
        lastClear = now;
        for (MapRegion region : MapStore.loaded()) {
            region.fadeCover(step);
        }
    }

    private static final class Sheet {
        private final CloudPainter painter = new CloudPainter();
        private final ResourceLocation id;
        private DynamicTexture texture;
        private int w, h;
        private long ox, oz, paintedAt;
        // Bloques que mide cada píxel de nube
        private double texel;
        private float[] cleared = new float[0];
        private int[] pixels = new int[0];

        Sheet(String path) {
            id = path == null ? null : ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, path);
        }

        void draw(GuiGraphics g, double camX, double camZ, double halfW, double halfH, double size) {
            if (!Config.SHOW_CLOUDS.get()) {
                return;
            }
            update(camX, camZ, halfW, halfH, size);
            g.pose().pushPose();
            g.pose().translate((float) (ox * texel - camX), (float) (oz * texel - camZ), 0.0f);
            g.pose().scale((float) texel, (float) texel, 1.0f);
            g.blit(id, 0, 0, 0, 0, w, h, w, h);
            g.pose().popPose();
        }

        int at(double wx, double wz) {
            long x = Mth.lfloor(wx / texel) - ox, z = Mth.lfloor(wz / texel) - oz;
            return x < 0 || z < 0 || x >= w || z >= h ? 0 : pixels[(int) z * w + (int) x];
        }

        void update(double camX, double camZ, double halfW, double halfH, double size) {
            int needW = Mth.ceil(halfW * 2 / size) + 1 + MARGIN * 2, needH = Mth.ceil(halfH * 2 / size) + 1 + MARGIN * 2;
            long x = Mth.lfloor((camX - halfW) / size) - MARGIN, z = Mth.lfloor((camZ - halfH) / size) - MARGIN;
            long now = Util.getMillis();
            boolean resized = needW != w || needH != h;
            if (!resized && size == texel && now - paintedAt < REPAINT_MS && Math.abs(x - ox) <= SLACK && Math.abs(z - oz) <= SLACK) {
                return;
            }
            if (resized) {
                w = needW;
                h = needH;
                cleared = new float[w * h];
                pixels = new int[w * h];
                if (id != null) {
                    texture = new DynamicTexture(new NativeImage(NativeImage.Format.RGBA, w, h, true));
                    // (al registrar la nueva, Minecraft suelta la anterior)
                    Minecraft.getInstance().getTextureManager().register(id, texture);
                }
            }
            texel = size;
            ox = x;
            oz = z;
            paintedAt = now;
            clear();
            readCleared();
            painter.paint(cleared, pixels, w, h, ox, oz, now / 1000.0);
            if (texture != null) {
                NativeImage image = texture.getPixels();
                for (int j = 0; j < h; j++) {
                    for (int i = 0; i < w; i++) {
                        image.setPixelRGBA(i, j, MapRegion.argbToAbgr(pixels[j * w + i]));
                    }
                }
                texture.upload();
            }
        }

        // Cuánto se ha despejado lo que hay debajo de cada píxel. (Los vecinos casi siempre caen en la misma región: solo se busca al cambiar)
        private void readCleared() {
            MapRegion region = null;
            MapFar.Piece far = null;
            int rx = 0, rz = 0;
            boolean found = false;
            for (int j = 0; j < h; j++) {
                int bz = Mth.floor((oz + j + 0.5) * texel);
                for (int i = 0; i < w; i++) {
                    int bx = Mth.floor((ox + i + 0.5) * texel);
                    if (!found || bx >> MapRegion.SHIFT != rx || bz >> MapRegion.SHIFT != rz) {
                        rx = bx >> MapRegion.SHIFT;
                        rz = bz >> MapRegion.SHIFT;
                        region = MapStore.get(rx, rz);
                        far = region == null ? MapFar.get(rx, rz) : null;
                        found = true;
                    }
                    int cx = (bx & MapRegion.SIZE - 1) / MapRegion.CELL;
                    int cz = (bz & MapRegion.SIZE - 1) / MapRegion.CELL;
                    cleared[j * w + i] = region != null ? region.cover(cx, cz) : far != null && far.explored(cx, cz) ? 1.0f : 0.0f;
                }
            }
        }
    }
}
