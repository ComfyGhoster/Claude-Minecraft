package com.comfyghoster.comfysworkshop.menu;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MenuType;

// El menú de la mesa ES el menú de crafteo normal de Minecraft (hereda de él): la cuadrícula, el resultado, las recetas de
// otros mods y los eventos de crafteo funcionan igual. Solo cambia el tipo (para que el cliente abra NUESTRA pantalla)
// y la comprobación de "sigues cerca de la mesa", que ahora mira nuestro bloque
public class WorkshopMenu extends CraftingMenu {
    private final ContainerLevelAccess workshopAccess;

    // Lo usa el cliente al abrir la pantalla (aún no sabe dónde está la mesa)
    public WorkshopMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public WorkshopMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(id, inventory, access);
        this.workshopAccess = access;
    }

    @Override
    public MenuType<?> getType() {
        return ComfysWorkshop.WORKSHOP_MENU.get();
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(workshopAccess, player, ComfysWorkshop.WORKBENCH.get());
    }
}
