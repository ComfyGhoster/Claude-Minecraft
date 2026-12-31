package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

// Puente con Comfy's Tales (por reflexión: sin él no hay barra de ropa ni botón de ropa): la ropa que llevas puesta y los huecos para
// ponértela (comfys-tales/client/ClothingBar). Si cambian los nombres en Tales, hay que cambiarlos aquí
final class TalesBridge {
    private static boolean resolved;
    private static Method count;
    private static Method worn;
    private static Method fits;
    private static Method isGarment;
    private static Method drawEmptyIcon;
    private static Method emptyTooltip;
    private static Method icon;
    private static Method click;
    private static Method wearFromSlot;

    private TalesBridge() {
    }

    // ¿Hay huecos de ropa ahora? (en un servidor sin Tales no hay ninguno: ni barra ni botón)
    static boolean available() {
        return count() > 0;
    }

    private static boolean found() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfystales")) {
                try {
                    Class<?> bar = Class.forName("com.comfyghoster.comfystales.client.ClothingBar");
                    count = bar.getMethod("count");
                    worn = bar.getMethod("worn", int.class);
                    fits = bar.getMethod("fits", int.class, ItemStack.class);
                    isGarment = bar.getMethod("isGarment", ItemStack.class);
                    drawEmptyIcon = bar.getMethod("drawEmptyIcon", GuiGraphics.class, int.class, int.class, int.class);
                    emptyTooltip = bar.getMethod("emptyTooltip", int.class);
                    icon = bar.getMethod("icon");
                    click = bar.getMethod("click", int.class, boolean.class);
                    wearFromSlot = bar.getMethod("wearFromSlot", int.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    com.comfyghoster.comfyshud.ComfysHud.LOGGER.warn("Comfy's Tales is installed but its clothing bar was not found (old version?)", e);
                    count = null;
                }
            }
        }
        return count != null;
    }

    private static Object call(Method method, Object... args) {
        if (!found()) {
            return null;
        }
        try {
            return method.invoke(null, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            com.comfyghoster.comfyshud.ComfysHud.LOGGER.warn("Comfy's Tales clothing bar failed", e);
            count = null;
            return null;
        }
    }

    static int count() {
        Object result = found() ? call(count) : null;
        return result instanceof Integer n ? n : 0;
    }

    static ItemStack worn(int index) {
        Object result = call(worn, index);
        return result instanceof ItemStack stack ? stack : ItemStack.EMPTY;
    }

    static boolean fits(int index, ItemStack stack) {
        return Boolean.TRUE.equals(call(fits, index, stack));
    }

    static boolean isGarment(ItemStack stack) {
        return Boolean.TRUE.equals(call(isGarment, stack));
    }

    static void drawEmptyIcon(GuiGraphics graphics, int index, int x, int y) {
        call(drawEmptyIcon, graphics, index, x, y);
    }

    @SuppressWarnings("unchecked")
    static List<Component> emptyTooltip(int index) {
        Object result = call(emptyTooltip, index);
        return result instanceof List<?> list ? (List<Component>) list : List.of();
    }

    static ItemStack icon() {
        Object result = call(icon);
        return result instanceof ItemStack stack ? stack : ItemStack.EMPTY;
    }

    static void click(int index, boolean shift) {
        call(click, index, shift);
    }

    static void wearFromSlot(int menuSlot) {
        call(wearFromSlot, menuSlot);
    }
}
