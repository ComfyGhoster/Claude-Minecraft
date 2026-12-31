package com.comfyghoster.comfysatlas.client.map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.ClientQuests;
import com.comfyghoster.comfysatlas.client.ComfysAtlasClient;
import com.comfyghoster.comfysatlas.client.screen.BookArt;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// EL MAPA EN LA PANTALLA: en TERCERA PERSONA y con el Atlas en el inventario (en primera persona ya está el libro en la mano). Es el mismo
// mapa de la pestaña grande (las texturas de MapStore, así que no cuesta casi nada), en un marco de cuero cosido con el papel detrás.
// Con Comfy's HUD, él decide dónde va y a qué tamaño (llama a claim() y a render(); se puede mover con su editor del HUD). Sin él, va
// abajo a la derecha
public final class MapHud {
    public static final int WIDTH = 132;
    public static final int HEIGHT = 74;
    // El marco de cuero
    private static final int FRAME = 5;
    private static boolean claimed;

    private MapHud() {
    }

    // Otro mod se encarga de colocarlo y dibujarlo
    public static void claim() {
        claimed = true;
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map"), MapHud::layer);
    }

    public static boolean visible() {
        Minecraft mc = Minecraft.getInstance();
        return Config.MAP_ON_HUD.get() && mc.player != null && mc.level != null && !mc.options.hideGui && !mc.player.isSpectator()
                && !mc.options.getCameraType().isFirstPerson() && !mc.getDebugOverlay().showDebugScreen()
                && ComfysAtlasClient.hasAtlas(mc.player);
    }

    private static void layer(GuiGraphics g, DeltaTracker delta) {
        if (claimed || !visible()) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(g.guiWidth() - WIDTH - 8, g.guiHeight() - HEIGHT - 8, 0);
        render(g, delta.getGameTimeDeltaPartialTick(false));
        g.pose().popPose();
    }

    // Lo dibuja con la esquina en (0, 0): quien llama lo coloca con pose()
    public static void render(GuiGraphics g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int x0 = FRAME, y0 = FRAME, x1 = WIDTH - FRAME, y1 = HEIGHT - FRAME;
        float cx = WIDTH / 2.0f, cy = HEIGHT / 2.0f;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // El marco: cuero con borde oscuro y costura
        BookArt.tile(g, BookArt.LEATHER, 0, 0, WIDTH, HEIGHT, 64);
        g.renderOutline(0, 0, WIDTH, HEIGHT, 0xFF2A160A);
        for (int i = 4; i < WIDTH - 4; i += 4) {
            g.fill(i, 2, i + 2, 3, BookArt.STITCH);
            g.fill(i, HEIGHT - 3, i + 2, HEIGHT - 2, BookArt.STITCH);
        }
        for (int j = 4; j < HEIGHT - 4; j += 4) {
            g.fill(2, j, 3, j + 2, BookArt.STITCH);
            g.fill(WIDTH - 3, j, WIDTH - 2, j + 2, BookArt.STITCH);
        }
        BookArt.tile(g, BookArt.PAPER, x0, y0, x1 - x0, y1 - y0, 64);

        // El mapa, centrado en el jugador; con "rotateMap", lo que miras queda arriba
        MapStore.uploadDirty();
        double px = Mth.lerp(partialTick, player.xo, player.getX()), pz = Mth.lerp(partialTick, player.zo, player.getZ());
        float zoom = Config.HUD_ZOOM.get().floatValue();
        float yaw = player.getViewYRot(partialTick);
        float turn = Config.ROTATE_MAP.get() ? 180.0f - yaw : 0.0f;
        scissor(g, x0, y0, x1, y1);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(turn));
        g.pose().scale(zoom, zoom, 1);
        // (el círculo que cubre el mapa aunque esté girado)
        double reach = Math.sqrt(WIDTH * WIDTH + HEIGHT * HEIGHT) / 2.0 / zoom;
        g.setColor(1.0f, 0.97f, 0.92f, 1.0f);
        for (int rz = Mth.floor((pz - reach) / MapRegion.SIZE); rz <= Mth.floor((pz + reach) / MapRegion.SIZE); rz++) {
            for (int rx = Mth.floor((px - reach) / MapRegion.SIZE); rx <= Mth.floor((px + reach) / MapRegion.SIZE); rx++) {
                // (solo lo que ya está en memoria: aquí se dibuja en cada fotograma y no se mira el disco)
                MapRegion region = MapStore.get(rx, rz);
                if (region != null && region.textureId != null) {
                    // Lejos del origen del mundo las coordenadas son enormes: se restan aquí, con precisión doble
                    g.pose().pushPose();
                    g.pose().translate((float) ((double) rx * MapRegion.SIZE - px), (float) ((double) rz * MapRegion.SIZE - pz), 0);
                    g.blit(region.textureId, 0, 0, 0, 0, MapRegion.SIZE, MapRegion.SIZE, MapRegion.SIZE, MapRegion.SIZE);
                    g.pose().popPose();
                }
            }
        }
        g.setColor(1, 1, 1, 1);
        // Nubes sobre lo que falta por explorar
        MapClouds.drawHud(g, px, pz, reach, zoom);
        g.pose().popPose();

        // Las criaturas cercanas
        g.drawManaged(() -> MapEntities.forEach(mc, partialTick, dot -> {
            double[] p = turned(dot.x() - px, dot.z() - pz, zoom, turn);
            if (Math.abs(p[0]) < cx && Math.abs(p[1]) < cy) {
                MapEntities.draw(g, (int) Math.round(cx + p[0]), (int) Math.round(cy + p[1]), dot);
            }
        }));
        // Marcas: muertes, chinchetas y lugares de las misiones (las misiones lejanas se quedan en el borde, hacia donde están)
        String dim = mc.level.dimension().location().toString();
        for (MapStore.Marker marker : MapStore.markers()) {
            if (marker.dimension().equals(dim)) {
                boolean death = marker.type().equals("death");
                mark(g, marker.x() + 0.5 - px, marker.z() + 0.5 - pz, zoom, turn, cx, cy, death ? 32 : 48, -8, death ? -8 : -14, false);
            }
        }
        for (ClientQuests.MapTarget target : ClientQuests.mapTargets(mc.level)) {
            mark(g, target.pos().getX() + 0.5 - px, target.pos().getZ() + 0.5 - pz, zoom, turn, cx, cy, 16, -4, -15, true);
        }
        // Tu flecha
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(yaw + 180.0f + turn));
        BookArt.icon(g, -8, -8, 0, 40, 16, 16);
        g.pose().popPose();
        g.disableScissor();

        // Sombra suave por dentro del marco: el papel queda hundido en el cuero
        for (int i = 0; i < 4; i++) {
            int c = (90 - i * 22) << 24 | 0x2A1A0A;
            g.fill(x0, y0 + i, x1, y0 + i + 1, c);
            g.fill(x0, y1 - 1 - i, x1, y1 - i, c);
            g.fill(x0 + i, y0, x0 + i + 1, y1, c);
            g.fill(x1 - 1 - i, y0, x1 - i, y1, c);
        }
        g.renderOutline(x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, 0xFF2A160A);
    }

    // Una distancia en bloques, en píxeles del mapa (girado "turn" grados)
    private static double[] turned(double dx, double dz, float zoom, float turn) {
        double rad = Math.toRadians(turn), cos = Math.cos(rad), sin = Math.sin(rad);
        return new double[] { (dx * cos - dz * sin) * zoom, (dx * sin + dz * cos) * zoom };
    }

    // Un icono de la hoja de iconos (columna "u") en un punto que está a (dx, dz) bloques del jugador
    private static void mark(GuiGraphics g, double dx, double dz, float zoom, float turn, float cx, float cy, int u, int ox, int oy,
            boolean clamp) {
        double[] p = turned(dx, dz, zoom, turn);
        double sx = p[0], sy = p[1];
        double hw = cx - FRAME - 6, hh = cy - FRAME - 8;
        if (Math.abs(sx) > hw || Math.abs(sy) > hh) {
            if (!clamp) {
                if (Math.abs(sx) > cx + 8 || Math.abs(sy) > cy + 8) {
                    return;
                }
            } else {
                double k = Math.min(hw / Math.max(1e-3, Math.abs(sx)), hh / Math.max(1e-3, Math.abs(sy)));
                sx *= k;
                sy *= k;
            }
        }
        BookArt.icon(g, (int) Math.round(cx + sx) + ox, (int) Math.round(cy + sy) + oy, u, 40, 16, 16);
    }

    // El recorte de Minecraft no tiene en cuenta pose(): se convierten las esquinas a coordenadas de la pantalla
    private static void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        Matrix4f pose = g.pose().last().pose();
        Vector3f a = pose.transformPosition(new Vector3f(x0, y0, 0)), b = pose.transformPosition(new Vector3f(x1, y1, 0));
        g.enableScissor(Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y));
    }
}
