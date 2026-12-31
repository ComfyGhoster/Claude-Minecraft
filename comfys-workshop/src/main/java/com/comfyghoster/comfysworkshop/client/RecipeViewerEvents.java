package com.comfyghoster.comfysworkshop.client;

import com.comfyghoster.comfysworkshop.ComfysWorkshopClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// Engancha el visor de recetas con las pantallas del juego: R sobre un objeto de cualquier inventario, cofre o del propio libro abre cómo
// se hace; U, para qué sirve. (En el juego, sin pantalla, R enseña la receta del objeto que llevas en la mano: ver ComfysWorkshopClient)
public final class RecipeViewerEvents {
    private RecipeViewerEvents() {
    }

    // Cuando llegan recetas o etiquetas nuevas (al entrar a un mundo, con /reload...), el índice de recetas se vuelve a hacer
    @SubscribeEvent
    public static void onRecipesUpdated(net.neoforged.neoforge.client.event.RecipesUpdatedEvent event) {
        RecipeIndex.invalidate();
    }

    @SubscribeEvent
    public static void onTagsUpdated(net.neoforged.neoforge.event.TagsUpdatedEvent event) {
        RecipeIndex.invalidate();
    }

    // Prioridad alta: así la tecla es nuestra aunque la pantalla sea de otro mod
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKey(ScreenEvent.KeyPressed.Pre event) {
        Screen screen = event.getScreen();
        if (screen instanceof RecipePopupScreen) {
            return;
        }
        boolean recipes = ComfysWorkshopClient.RECIPES_KEY.matches(event.getKeyCode(), event.getScanCode());
        boolean uses = ComfysWorkshopClient.USES_KEY.matches(event.getKeyCode(), event.getScanCode());
        if (!recipes && !uses) {
            return;
        }
        // Escribiendo en un buscador (el del libro, el del creativo...): la R o la U son letras
        if (screen.getFocused() instanceof EditBox box && box.isFocused()) {
            return;
        }
        // (los buscadores de nuestros dos libros no son "hijos" de la pantalla: se pregunta a cada libro si se está escribiendo)
        if ((screen instanceof WorkshopScreen workshop && workshop.isTyping()) || (screen instanceof RecipeBookScreen book && book.isTyping())) {
            return;
        }
        // Solo en tu inventario, en el libro de recetas y en las mesas de trabajo (en cofres, hornos... la R no hace nada)
        if (!allowed(screen)) {
            return;
        }
        ItemStack stack = hoveredStack(screen);
        if (!stack.isEmpty()) {
            event.setCanceled(true);
            RecipePopupScreen.open(screen, stack, uses);
        }
    }

    // ¿Vale R / U en esta pantalla? Tu inventario (el normal, el de Comfy's HUD, el de Curios y el creativo), el libro de recetas y las
    // mesas de trabajo (la de Comfy's Workshop y la de Minecraft)
    private static boolean allowed(Screen screen) {
        if (screen instanceof RecipeBookScreen || screen instanceof WorkshopScreen
                || screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
            return true;
        }
        if (screen instanceof AbstractContainerScreen<?> container) {
            net.minecraft.world.inventory.AbstractContainerMenu menu = container.getMenu();
            if (menu instanceof net.minecraft.world.inventory.InventoryMenu || menu instanceof net.minecraft.world.inventory.CraftingMenu) {
                return true;
            }
            // La pantalla de Curios (los accesorios) también es parte de tu inventario
            String name = screen.getClass().getSimpleName();
            return name.contains("Curios");
        }
        return false;
    }

    // El objeto que hay bajo el ratón en esta pantalla
    private static ItemStack hoveredStack(Screen screen) {
        if (screen instanceof RecipeBookScreen book) {
            return book.hoveredStack();
        }
        // En la mesa: la receta o el ingrediente señalado en su libro (si no hay, la casilla del crafteo libre)
        if (screen instanceof WorkshopScreen workshop && !workshop.hoveredStack().isEmpty()) {
            return workshop.hoveredStack();
        }
        if (screen instanceof AbstractContainerScreen<?> container) {
            Slot slot = container.getSlotUnderMouse();
            return slot == null || !slot.hasItem() ? ItemStack.EMPTY : slot.getItem();
        }
        return ItemStack.EMPTY;
    }

    static ItemStack heldItem() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
    }
}