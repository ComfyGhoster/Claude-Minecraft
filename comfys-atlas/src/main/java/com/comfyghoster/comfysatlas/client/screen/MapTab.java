package com.comfyghoster.comfysatlas.client.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.client.ClientQuests;
import com.comfyghoster.comfysatlas.client.map.MapClouds;
import com.comfyghoster.comfysatlas.client.map.MapEntities;
import com.comfyghoster.comfysatlas.client.map.MapFar;
import com.comfyghoster.comfysatlas.client.map.MapRegion;
import com.comfyghoster.comfysatlas.client.map.MapStore;
import com.comfyghoster.comfysatlas.death.DeathPoints;
import com.comfyghoster.comfysatlas.network.DeathTeleportPayload;
import com.comfyghoster.comfysatlas.network.MapTeleportPayload;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

// LA SECCIÓN DEL MAPA: el mapa ocupa las dos páginas, como dibujado en el papel. Se arrastra con el ratón, la rueda acerca y aleja
// (hacia donde apunta el ratón), "C" o el botón de la brújula lo centran en ti, y el clic derecho abre un menú (MapMenu):
// poner o quitar una chincheta, o viajar a un punto de muerte o a cualquier lugar explorado. Encima: las criaturas cercanas (MapEntities), tu flecha, los lugares de las misiones (banderitas), los puntos de muerte (calaveras) y tus chinchetas
public class MapTab implements AtlasScreen.Tab {
    private final AtlasScreen screen;
    // Centro de la vista (coordenadas del mundo) y zoom (píxeles de pantalla por bloque)
    private double camX, camZ;
    // Lo más que se puede alejar: unos 13.000 bloques de lado a lado
    private static final float FARTHEST = 0.03f;
    private boolean zoomed;
    private float zoom = com.comfyghoster.comfysatlas.Config.SCREEN_ZOOM.get().floatValue();
    private boolean follow = true;
    private boolean dragging;
    private double dragDist;
    // El menú del clic derecho, o null si está cerrado
    @Nullable
    private MapMenu menu;

    public MapTab(AtlasScreen screen) {
        this.screen = screen;
    }

    @Override
    public Component name() {
        return Component.translatable("comfysatlas.tab.map");
    }

    @Override
    public int color() {
        return 0xB0382C;
    }

    // El rectángulo del mapa (sobre las dos páginas)
    private int x0() {
        return screen.leftX + 5;
    }

    private int x1() {
        return screen.rightX + screen.pageW - 5;
    }

    private int y0() {
        return screen.pageY + 5;
    }

    private int y1() {
        return screen.pageY + screen.pageH - 16;
    }

    // El botón de centrar, a la izquierda de la mata de la esquina
    private int centerX() {
        return x1() - 44;
    }

    private double cx() {
        return (x0() + x1()) / 2.0;
    }

    private double cy() {
        return (y0() + y1()) / 2.0;
    }

    public void centerOn(double x, double z) {
        camX = x;
        camZ = z;
        follow = false;
    }

    @Override
    public void tick() {
        Player player = Minecraft.getInstance().player;
        if (follow && player != null) {
            camX = player.getX();
            camZ = player.getZ();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }
        if (follow) {
            camX = Mth.lerp(partialTick, player.xo, player.getX());
            camZ = Mth.lerp(partialTick, player.zo, player.getZ());
        }
        int x0 = x0(), x1 = x1(), y0 = y0(), y1 = y1();
        // --- Las regiones del mapa ---
        MapStore.uploadStill(screen.ticksOpen());
        AtlasScreen.clip(g, x0, y0, x1, y1);
        g.pose().pushPose();
        g.pose().translate(cx(), cy(), 0);
        g.pose().scale(zoom, zoom, 1);
        g.pose().translate(-camX, -camZ, 0);
        double halfW = (x1 - x0) / 2.0 / zoom, halfH = (y1 - y0) / 2.0 / zoom;
        int rx0 = Mth.floor((camX - halfW) / MapRegion.SIZE), rx1 = Mth.floor((camX + halfW) / MapRegion.SIZE);
        int rz0 = Mth.floor((camZ - halfH) / MapRegion.SIZE), rz1 = Mth.floor((camZ + halfH) / MapRegion.SIZE);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        // (un tono de tinta: el mapa se ve impreso, no pegado encima)
        AtlasScreen.tint(g, 1.0f, 0.97f, 0.92f, 1.0f);
        boolean fromAfar = zoom < MapFar.ZOOM;
        for (int rz = rz0; rz <= rz1 && !fromAfar; rz++) {
            for (int rx = rx0; rx <= rx1; rx++) {
                MapRegion region = MapStore.getForView(rx, rz);
                if (region != null) {
                    g.blit(region.textureId, rx * MapRegion.SIZE, rz * MapRegion.SIZE, 0, 0, MapRegion.SIZE, MapRegion.SIZE, MapRegion.SIZE,
                            MapRegion.SIZE);
                }
            }
        }
        AtlasScreen.tint(g, 1, 1, 1, 1);
        g.pose().popPose();
        // Nubes sobre lo que falta por explorar
        g.pose().pushPose();
        g.pose().translate(cx(), cy(), 0);
        g.pose().scale(zoom, zoom, 1);
        MapClouds.drawTab(g, camX, camZ, halfW, halfH, zoom);
        g.pose().popPose();
        if (fromAfar) {
            // Muy de lejos, el terreno va por encima de las nubes (cada bola taparía cientos de bloques) y con sus copias pequeñas: caben cientos
            g.pose().pushPose();
            g.pose().translate(cx(), cy(), 0);
            g.pose().scale(zoom, zoom, 1);
            g.pose().translate(-camX, -camZ, 0);
            AtlasScreen.tint(g, 1.0f, 0.97f, 0.92f, 1.0f);
            for (int rz = rz0; rz <= rz1; rz++) {
                for (int rx = rx0; rx <= rx1; rx++) {
                    MapFar.Piece far = MapFar.get(rx, rz);
                    if (far != null) {
                        g.blit(far.texture(), rx * MapRegion.SIZE, rz * MapRegion.SIZE, MapRegion.SIZE, MapRegion.SIZE, 0, 0, MapFar.SIZE, MapFar.SIZE, MapFar.SIZE,
                                MapFar.SIZE);
                    }
                }
            }
            AtlasScreen.tint(g, 1, 1, 1, 1);
            g.pose().popPose();
        }
        // El grano del papel por encima, muy suave
        AtlasScreen.tint(g, 1, 1, 1, 0.12f);
        BookArt.tile(g, BookArt.PAPER, x0, y0, x1 - x0, y1 - y0, 64);
        AtlasScreen.tint(g, 1, 1, 1, 1);
        // --- Las criaturas cercanas (debajo de las marcas) ---
        MapEntities.Dot[] pointed = new MapEntities.Dot[1];
        g.drawManaged(() -> MapEntities.forEach(mc, partialTick, dot -> {
            int[] p = toScreen(dot.x(), dot.z());
            if (p != null) {
                MapEntities.draw(g, p[0], p[1], dot, 12);
                if (Math.abs(mouseX - p[0]) < 7 && Math.abs(mouseY - p[1]) < 7) {
                    pointed[0] = dot;
                }
            }
        }));
        // --- Marcas ---
        String dim = mc.level.dimension().location().toString();
        List<Component> hover = new ArrayList<>();
        if (pointed[0] != null) {
            hover.add(pointed[0].mob().getDisplayName());
        }
        for (MapStore.Marker marker : MapStore.markers()) {
            if (!marker.dimension().equals(dim)) {
                continue;
            }
            int[] p = toScreen(marker.x() + 0.5, marker.z() + 0.5);
            if (p != null) {
                boolean death = marker.type().equals("death");
                BookArt.icon(g, p[0] - 8, p[1] - (death ? 8 : 14), death ? 32 : 48, 40, 16, 16);
                if (Math.abs(mouseX - p[0]) < 6 && Math.abs(mouseY - p[1] + (death ? 0 : 6)) < 7) {
                    if (death) {
                        // (varias muertes en el mismo sitio: salen todas, cada una con su hora, la más reciente arriba)
                        hover.add(0, Component.translatable("comfysatlas.map.death", marker.x(), marker.y(), marker.z()));
                        hover.add(1, (marker.time() == 0 ? Component.translatable("comfysatlas.map.death_unknown")
                                : Component.literal(DeathTime.full(marker.time()))).withStyle(net.minecraft.ChatFormatting.GRAY));
                    } else {
                        hover.add(Component.translatable("comfysatlas.map.pin", marker.x(), marker.z()));
                    }
                }
            }
        }
        for (ClientQuests.MapTarget target : ClientQuests.mapTargets(mc.level)) {
            int[] p = toScreen(target.pos().getX() + 0.5, target.pos().getZ() + 0.5);
            if (p != null) {
                BookArt.icon(g, p[0] - 4, p[1] - 15, 16, 40, 16, 16);
                if (Math.abs(mouseX - p[0] - 2) < 7 && Math.abs(mouseY - p[1] + 8) < 8) {
                    hover = new ArrayList<>(List.of(target.title()));
                }
            } else {
                // Fuera de la vista: una banderita en el borde, hacia donde está
                edgeHint(g, target.pos().getX() + 0.5, target.pos().getZ() + 0.5);
            }
        }
        // El jugador: flecha que gira con su mirada
        double ppx = Mth.lerp(partialTick, player.xo, player.getX()), ppz = Mth.lerp(partialTick, player.zo, player.getZ());
        int[] pp = toScreen(ppx, ppz);
        if (pp != null) {
            g.pose().pushPose();
            g.pose().translate(pp[0], pp[1], 0);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(player.getViewYRot(partialTick) + 180f));
            BookArt.icon(g, -8, -8, 0, 40, 16, 16);
            g.pose().popPose();
        }
        g.disableScissor();
        // Sombra del lomo sobre el mapa (el papel se curva hacia el centro)
        int spine = screen.bx + screen.bw / 2;
        for (int i = 0; i < 12; i++) {
            int a = (int) ((1 - i / 12f) * (1 - i / 12f) * 90);
            g.fill(spine - 1 - i, y0, spine - i, y1, a << 24 | 0x2A1A0A);
            g.fill(spine + i, y0, spine + i + 1, y1, a << 24 | 0x2A1A0A);
        }
        BookArt.mapFrame(g, screen.bx, screen.by, x0, y0, x1, y1);
        screen.renderFoliage(g);
        // --- Pie de página: coordenadas, zoom y botón de centrar ---
        int fy = y1 + 4;
        String coords;
        if (mouseX >= x0 && mouseX < x1 && mouseY >= y0 && mouseY < y1) {
            double wx = camX + (mouseX - cx()) / zoom, wz = camZ + (mouseY - cy()) / zoom;
            coords = String.format(Locale.ROOT, "X %d   Z %d", Mth.floor(wx), Mth.floor(wz));
        } else {
            coords = String.format(Locale.ROOT, "X %d   Z %d", player.getBlockX(), player.getBlockZ());
        }
        g.drawString(Minecraft.getInstance().font, coords, x0 + 2, fy, BookArt.INK_SOFT, false);
        Component hint = Component.translatable("comfysatlas.map.hint");
        int hw = Minecraft.getInstance().font.width(hint);
        g.drawString(Minecraft.getInstance().font, hint, centerX() - hw - 9, fy, BookArt.INK_FADED, false);
        // Botón de centrar (una pequeña rosa de los vientos dibujada)
        int bx = centerX(), by = fy + 3;
        boolean over = Math.abs(mouseX - bx) <= 6 && Math.abs(mouseY - by) <= 6;
        int c = over ? BookArt.INK_RED : (follow ? BookArt.INK_FADED : BookArt.INK);
        g.fill(bx - 5, by, bx + 6, by + 1, c);
        g.fill(bx, by - 5, bx + 1, by + 6, c);
        g.fill(bx - 1, by - 1, bx + 2, by + 2, c);
        g.fill(bx, by - 5, bx + 1, by - 2, BookArt.INK_RED);
        if (over) {
            hover = List.of(Component.translatable("comfysatlas.map.center"));
        }
        if (menu != null) {
            menu.render(g, mouseX, mouseY);
        } else if (!hover.isEmpty()) {
            g.renderComponentTooltip(Minecraft.getInstance().font, hover, mouseX, mouseY);
        }
    }

    // Una banderita pequeña en el borde del mapa apuntando a un lugar que está fuera de la vista
    private void edgeHint(GuiGraphics g, double wx, double wz) {
        double dx = (wx - camX) * zoom, dz = (wz - camZ) * zoom;
        double hw = (x1() - x0()) / 2.0 - 10, hh = (y1() - y0()) / 2.0 - 10;
        double k = Math.min(hw / Math.max(1e-3, Math.abs(dx)), hh / Math.max(1e-3, Math.abs(dz)));
        int x = (int) (cx() + dx * k), y = (int) (cy() + dz * k);
        AtlasScreen.tint(g, 1, 1, 1, 0.75f);
        BookArt.icon(g, x - 4, y - 12, 16, 40, 16, 16);
        AtlasScreen.tint(g, 1, 1, 1, 1);
    }

    @Nullable
    private int[] toScreen(double wx, double wz) {
        double sx = cx() + (wx - camX) * zoom, sy = cy() + (wz - camZ) * zoom;
        if (sx < x0() - 8 || sx > x1() + 8 || sy < y0() - 8 || sy > y1() + 8) {
            return null;
        }
        return new int[] { (int) Math.round(sx), (int) Math.round(sy) };
    }

    private boolean inside(double x, double y) {
        return x >= x0() && x < x1() && y >= y0() && y < y1();
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (menu != null) {
            boolean over = menu.contains(x, y);
            Runnable action = button == GLFW.GLFW_MOUSE_BUTTON_LEFT ? menu.actionAt(x, y) : null;
            if (action != null) {
                menu = null;
                action.run();
                return true;
            }
            if (over) {
                return true;
            }
            // Un clic fuera lo cierra (y el derecho lo abre en el sitio nuevo)
            menu = null;
            if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                return true;
            }
        }
        int bx = centerX(), by = y1() + 7;
        if (Math.abs(x - bx) <= 6 && Math.abs(y - by) <= 6) {
            follow = true;
            screen.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.3f, 0.4f);
            return true;
        }
        if (!inside(x, y)) {
            return false;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = true;
            dragDist = 0;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            openMenu(x, y);
            return true;
        }
        return false;
    }

    // La marca (muerte o chincheta) que hay bajo el ratón, o null. La última dibujada queda encima: se empieza por el final
    @Nullable
    private MapStore.Marker markerAt(double x, double y) {
        String dim = Minecraft.getInstance().level.dimension().location().toString();
        List<MapStore.Marker> markers = MapStore.markers();
        for (int i = markers.size() - 1; i >= 0; i--) {
            MapStore.Marker marker = markers.get(i);
            int[] p = marker.dimension().equals(dim) ? toScreen(marker.x() + 0.5, marker.z() + 0.5) : null;
            if (p != null && Math.abs(x - p[0]) < 7 && Math.abs(y - p[1] + (marker.type().equals("death") ? 0 : 6)) < 8) {
                return marker;
            }
        }
        return null;
    }

    // ---------- el menú del clic derecho ----------

    // Las opciones dependen de lo que haya debajo: un punto de muerte, una chincheta o el mapa vacío
    private void openMenu(double x, double y) {
        Minecraft mc = Minecraft.getInstance();
        String dim = mc.level.dimension().location().toString();
        List<MapMenu.Option> options = new ArrayList<>();
        MapStore.Marker marker = markerAt(x, y);
        boolean onDeath = marker != null && marker.type().equals("death");
        boolean canTeleport = DeathPoints.canTeleport(mc.player);
        if (onDeath) {
            if (canTeleport) {
                options.add(teleportOption(Component.translatable("comfysatlas.menu.teleport"), marker));
            }
            options.add(new MapMenu.Option(Component.translatable("comfysatlas.menu.remove_death"), () -> removeMarker(marker)));
        } else if (marker != null) {
            if (canTeleport) {
                options.add(mapTeleportOption(marker.x(), marker.z()));
            }
            options.add(new MapMenu.Option(Component.translatable("comfysatlas.menu.remove_pin"), () -> removeMarker(marker)));
        } else {
            int wx = Mth.floor(camX + (x - cx()) / zoom), wz = Mth.floor(camZ + (y - cy()) / zoom);
            if (canTeleport) {
                options.add(mapTeleportOption(wx, wz));
            }
            options.add(new MapMenu.Option(Component.translatable("comfysatlas.menu.add_pin"), () -> {
                int wy = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, wx, wz);
                MapStore.addMarker(new MapStore.Marker("pin", dim, wx, wy, wz, "", System.currentTimeMillis()));
                screen.play(SoundEvents.WOOD_PLACE, 1.6f, 0.5f);
            }));
        }
        // Tu última muerte, a mano (solo quien puede viajar): si fue en otra dimensión, su calavera no sale en este mapa
        MapStore.Marker last = MapStore.lastDeath();
        if (canTeleport && last != null && !last.equals(marker)) {
            options.add(teleportOption(last.dimension().equals(dim) ? Component.translatable("comfysatlas.menu.teleport_last")
                    : Component.translatable("comfysatlas.menu.teleport_last_in", dimensionName(last.dimension())), last));
        }
        options.add(new MapMenu.Option(Component.translatable("comfysatlas.map.center"), () -> follow = true));
        menu = new MapMenu(mc.font, options, (int) x, (int) y, x0(), y0(), x1(), y1());
        screen.play(SoundEvents.BOOK_PAGE_TURN, 1.5f, 0.5f);
    }

    private void removeMarker(MapStore.Marker marker) {
        MapStore.removeMarker(marker);
        screen.play(SoundEvents.BOOK_PAGE_TURN, 1.6f, 0.5f);
    }

    // El viaje lo hace el servidor: aquí solo se le pide. Si el servidor no tiene el mod, la opción sale apagada
    private MapMenu.Option teleportOption(Component label, MapStore.Marker death) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        ResourceLocation dimension = ResourceLocation.tryParse(death.dimension());
        if (connection == null || dimension == null || !connection.hasChannel(DeathTeleportPayload.TYPE)) {
            return new MapMenu.Option(label, null);
        }
        return new MapMenu.Option(label, () -> {
            PacketDistributor.sendToServer(new DeathTeleportPayload(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    new BlockPos(death.x(), death.y(), death.z()))));
            // (el punto se borra al llegar: DeathMarks)
            com.comfyghoster.comfysatlas.client.map.DeathMarks.travelling(death);
            screen.onClose();
        });
    }

    // Viajar a un lugar cualquiera del mapa. Lo que aún es papel en blanco (sin explorar) sale apagado
    private MapMenu.Option mapTeleportOption(int x, int z) {
        if (MapStore.sample(x, z) == 0) {
            return new MapMenu.Option(Component.translatable("comfysatlas.menu.teleport_unexplored"), null);
        }
        Component label = Component.translatable("comfysatlas.menu.teleport");
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || !connection.hasChannel(MapTeleportPayload.TYPE)) {
            return new MapMenu.Option(label, null);
        }
        return new MapMenu.Option(label, () -> {
            PacketDistributor.sendToServer(new MapTeleportPayload(x, z));
            screen.onClose();
        });
    }

    private static Component dimensionName(String dimension) {
        return switch (dimension) {
            case "minecraft:overworld" -> Component.translatable("comfysatlas.dimension.overworld");
            case "minecraft:the_nether" -> Component.translatable("comfysatlas.dimension.nether");
            case "minecraft:the_end" -> Component.translatable("comfysatlas.dimension.end");
            // (de otro mod: su nombre interno, sin el prefijo del mod)
            default -> Component.literal(dimension.substring(dimension.indexOf(':') + 1).replace('_', ' '));
        };
    }

    void closeMenu() {
        menu = null;
    }

    // (para las pruebas: dónde está en la pantalla un punto del mundo, y el centro de una opción del menú abierto)
    public int[] screenPos(double wx, double wz) {
        return toScreen(wx, wz);
    }

    public int[] menuOption(int index) {
        return menu == null ? null : menu.center(index);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        dragging = false;
        return false;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragDist += Math.abs(dx) + Math.abs(dy);
            if (dragDist > 2) {
                follow = false;
            }
            camX -= dx / zoom;
            camZ -= dy / zoom;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (!inside(x, y) || amount == 0) {
            return false;
        }
        menu = null;
        // Zoom hacia el ratón: el punto bajo el cursor se queda quieto
        double wx = camX + (x - cx()) / zoom, wz = camZ + (y - cy()) / zoom;
        float old = zoom;
        zoom = Mth.clamp(zoom * (amount > 0 ? 1.25f : 0.8f), FARTHEST, 8f);
        zoomed = true;
        if (zoom != old && !follow) {
            camX = wx - (x - cx()) / zoom;
            camZ = wz - (y - cy()) / zoom;
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && menu != null) {
            menu = null;
            return true;
        }
        if (key == GLFW.GLFW_KEY_C) {
            follow = true;
            return true;
        }
        return false;
    }

    // Al cerrar el libro: el zoom elegido con la rueda se recuerda para la próxima vez (es el ajuste "Zoom del mapa grande")
    @Override
    public void removed() {
        if (zoomed) {
            zoomed = false;
            com.comfyghoster.comfysatlas.Config.SCREEN_ZOOM.set((double) zoom);
            com.comfyghoster.comfysatlas.Config.SCREEN_ZOOM.save();
        }
    }

    // (para las pruebas)
    public void setZoom(float zoom) {
        this.zoom = zoom;
    }

    public float zoom() {
        return zoom;
    }
}
