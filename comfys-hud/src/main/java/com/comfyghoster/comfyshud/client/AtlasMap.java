package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// EL MAPA DEL ATLAS en el HUD (abajo en el centro, donde estaba la hotbar): solo en tercera persona y si llevas el Atlas en el inventario.
// Lo dibuja Comfy's Atlas (su clase client.map.MapHud, que se busca por su nombre: sin ese mod, no hay mapa); aquí solo se coloca. Al
// encontrarlo se le avisa (claim) de que lo colocamos nosotros, para que no lo dibuje también por su cuenta
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class AtlasMap {
    private static Method visible;
    private static Method render;
    private static int width;
    private static int height;

    private AtlasMap() {
    }

    // Al terminar de cargar los mods
    public static void link() {
        if (!ModList.get().isLoaded("comfysatlas")) {
            return;
        }
        try {
            Class<?> hud = Class.forName("com.comfyghoster.comfysatlas.client.map.MapHud");
            visible = hud.getMethod("visible");
            width = hud.getField("WIDTH").getInt(null);
            height = hud.getField("HEIGHT").getInt(null);
            hud.getMethod("claim").invoke(null);
            render = hud.getMethod("render", GuiGraphics.class, float.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysHud.LOGGER.warn("Comfy's Atlas is installed but its HUD map could not be used (old version?)", e);
            render = null;
        }
    }

    public static boolean available() {
        return render != null;
    }

    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "atlas_map"), AtlasMap::render);
    }

    // Los mensajes de encima de la hotbar ("Has dormido...", "Pulsa Mayús para bajar") suben para no quedar sobre el mapa. (Justo antes de
    // ellos, cuando los corazones de Minecraft ya se han dibujado: también usan esa altura)
    @SubscribeEvent
    static void raiseMessages(RenderGuiLayerEvent.Pre event) {
        if (render != null && event.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE) && HudLayout.shown(HudLayout.Element.MAP) != null) {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.leftHeight = Math.max(mc.gui.leftHeight, HudLayout.bottomCenterHeight());
        }
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (render == null || mc.player == null || mc.options.hideGui) {
            return;
        }
        try {
            if (!HudLayout.editing() && !(boolean) visible.invoke(null)) {
                return;
            }
            HudLayout.Box box = HudLayout.locate(g, HudLayout.Element.MAP, width, height, 1.0f);
            // Con la barra rápida o la vida de Minecraft en pantalla, el mapa sube para no taparlas
            box = HudLayout.aboveVanilla(g, box);
            HudLayout.begin(g, HudLayout.Element.MAP, box);
            try {
                render.invoke(null, g, delta.getGameTimeDeltaPartialTick(false));
            } finally {
                HudLayout.end(g);
            }
        } catch (ReflectiveOperationException e) {
            ComfysHud.LOGGER.warn("Drawing the map of Comfy's Atlas failed; hiding it", e);
            render = null;
        }
    }
}
