package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.GarmentItem;
import com.comfyghoster.comfystales.ModItems;
import com.comfyghoster.comfystales.WardrobePayloads;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// La barra de ropa del inventario, para Comfy's HUD (que la dibuja junto a tu personaje y la llama por reflexión: si cambian estos
// nombres, hay que cambiarlos también en comfys-hud/client/TalesBridge). Un hueco por parte del cuerpo, de la cabeza a los pies
// (Garments.Slot). Solo usa tipos de Minecraft, para que Pack no necesite conocer las clases de Tales
public final class ClothingBar {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/gui/wardrobe.png");

    private ClothingBar() {
    }

    // Cuántos huecos hay (ninguno en un servidor sin Comfy's Tales: allí no hay ropa que ponerse)
    public static int count() {
        return !ClientWardrobe.serverHasTales() ? 0 : Garments.Slot.values().length;
    }

    // Lo que llevas puesto en ese hueco (vacío si nada)
    public static ItemStack worn(int index) {
        Garments.Garment garment = ClientWardrobe.wornIn(slot(index));
        return garment == null ? ItemStack.EMPTY : new ItemStack(garment.item().get());
    }

    // ¿Se puede poner en ese hueco lo que llevas en el cursor?
    public static boolean fits(int index, ItemStack stack) {
        Garments.Garment garment = stack.isEmpty() ? null : Garments.byItem(stack.getItem());
        return garment != null && garment.slot() == slot(index);
    }

    // ¿Es ropa? (para mayúsculas + clic en el inventario)
    public static boolean isGarment(ItemStack stack) {
        return stack.getItem() instanceof GarmentItem;
    }

    // La silueta del hueco vacío (sombrero, bufanda, camisa, capa, pantalón, botas): los iconos del guardarropa, de 16x16
    public static void drawEmptyIcon(GuiGraphics graphics, int index, int x, int y) {
        graphics.blit(TEXTURE, x, y, 44 + index * 16, 200, 16, 16, 256, 288);
    }

    // El texto al pasar el ratón por un hueco vacío
    public static List<Component> emptyTooltip(int index) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(slot(index).nameKey()));
        lines.add(Component.translatable("wardrobe.comfystales.bar_hint").withStyle(ChatFormatting.GRAY));
        return lines;
    }

    // El icono del botón de la ropa (una camisa)
    public static ItemStack icon() {
        return new ItemStack(ModItems.LINEN_SHIRT.get());
    }

    // Clic en un hueco: el servidor pone o quita la prenda (con el objeto del cursor, o al cursor / al inventario con mayúsculas)
    public static void click(int index, boolean shift) {
        if (ClientWardrobe.serverHasTales()) {
            PacketDistributor.sendToServer(new WardrobePayloads.ClickSlot(index, shift));
        }
    }

    // Mayúsculas + clic en una prenda del inventario: ponérsela
    public static void wearFromSlot(int menuSlot) {
        if (ClientWardrobe.serverHasTales()) {
            PacketDistributor.sendToServer(new WardrobePayloads.WearFromSlot(menuSlot));
        }
    }

    private static Garments.Slot slot(int index) {
        Garments.Slot[] slots = Garments.Slot.values();
        return slots[Math.max(0, Math.min(slots.length - 1, index))];
    }
}
