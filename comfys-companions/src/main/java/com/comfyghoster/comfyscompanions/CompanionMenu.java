package com.comfyghoster.comfyscompanions;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// La pantalla de equipo de la compañera: 4 piezas de armadura, mano principal y mano secundaria, más tu inventario.
// Lo que pones en cada hueco se equipa directamente en la compañera (ver EquipmentContainer)
public class CompanionMenu extends AbstractContainerMenu {
    public static final int WIDTH = 176;
    // Dos paneles separados: el de Asha (83 de figura y equipo + 10 del rótulo "Bolsa" + 18 de su bolsa + 6 de borde
    // inferior = 117) y, tras un hueco de 6, el tuyo (7 de borde superior + 83 de inventario y barra de objetos = 90)
    public static final int BAG_LABEL_HEIGHT = 10;
    public static final int BAG_ROW_TOP = 83 + BAG_LABEL_HEIGHT;
    public static final int ASHA_PANEL_HEIGHT = BAG_ROW_TOP + 18 + 6;
    public static final int PANEL_GAP = 6;
    public static final int PLAYER_PANEL_TOP = ASHA_PANEL_HEIGHT + PANEL_GAP;
    public static final int HEIGHT = PLAYER_PANEL_TOP + 90;
    public static final int EQUIPMENT_SLOTS = 6;
    // Hasta aquí (sin incluirlo) están los huecos de Asha: 6 de equipo + 9 de bolsa. Después va tu inventario
    public static final int ASHA_SLOTS = EQUIPMENT_SLOTS + CompanionEntity.BAG_SIZE;

    // Orden de los huecos del menú
    private static final EquipmentSlot[] ORDER = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND };

    private final CompanionEntity companion;
    // Cómo estaba su equipo y cuánta comida llevaba en la bolsa al abrir el menú (para reaccionar al cerrarlo)
    private final ItemStack[] equipmentAtOpen = new ItemStack[EQUIPMENT_SLOTS];
    private final int foodAtOpen;

    public CompanionMenu(int containerId, Inventory inventory, CompanionEntity companion) {
        super(ModMenus.COMPANION.get(), containerId);
        this.companion = companion;
        for (int i = 0; i < EQUIPMENT_SLOTS; i++) {
            equipmentAtOpen[i] = companion.getItemBySlot(ORDER[i]).copy();
        }
        foodAtOpen = bagFood(companion);
        Container equipment = new EquipmentContainer(companion);

        // Mismas posiciones que el inventario de supervivencia de Minecraft: armadura a la izquierda de la figura
        // y la mano secundaria abajo a su derecha. La mano principal va justo encima de la secundaria
        addSlot(new EquipmentSlotWidget(equipment, 0, 8, 8, EquipmentSlot.HEAD, companion));
        addSlot(new EquipmentSlotWidget(equipment, 1, 8, 26, EquipmentSlot.CHEST, companion));
        addSlot(new EquipmentSlotWidget(equipment, 2, 8, 44, EquipmentSlot.LEGS, companion));
        addSlot(new EquipmentSlotWidget(equipment, 3, 8, 62, EquipmentSlot.FEET, companion));
        addSlot(new EquipmentSlotWidget(equipment, 4, 77, 43, EquipmentSlot.MAINHAND, companion));
        addSlot(new EquipmentSlotWidget(equipment, 5, 77, 62, EquipmentSlot.OFFHAND, companion));

        // La bolsa de Asha: una fila de 9 huecos debajo de la figura y del rótulo "Bolsa"
        for (int col = 0; col < CompanionEntity.BAG_SIZE; col++) {
            addSlot(new Slot(companion.bag(), col, 8 + col * 18, BAG_ROW_TOP + 1));
        }

        // Tu inventario (3 filas) y la barra de objetos, en su propio panel más abajo (8 y 66 píxeles bajo el borde de ese panel)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, PLAYER_PANEL_TOP + 8 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, PLAYER_PANEL_TOP + 66));
        }
    }

    // Constructor del lado del cliente: el servidor solo manda el número de la entidad
    public static CompanionMenu fromNetwork(int containerId, Inventory inventory, RegistryFriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        ComfysCompanions.LOGGER.info("Abriendo el menú de la compañera (entidad {})", entityId);
        if (inventory.player.level().getEntity(entityId) instanceof CompanionEntity companion) {
            return new CompanionMenu(containerId, inventory, companion);
        }
        throw new IllegalStateException("No se encontró a la compañera (entidad " + entityId + ") para abrir su menú");
    }

    public CompanionEntity companion() {
        return companion;
    }

    @Override
    public boolean stillValid(Player player) {
        return companion.isAlive() && !companion.isLost() && !companion.isDismissing() && player.distanceToSqr(companion) < 64.0;
    }

    // Cuántas unidades de comida lleva en la bolsa
    private static int bagFood(CompanionEntity companion) {
        int total = 0;
        for (int i = 0; i < companion.bag().getContainerSize(); i++) {
            ItemStack stack = companion.bag().getItem(i);
            if (stack.has(DataComponents.FOOD)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    // Al cerrar el menú, Asha comenta lo que le has cambiado: armadura nueva, arma nueva o comida en la bolsa (solo una
    // frase; si has hecho varias cosas, manda la armadura, luego el arma y luego la comida)
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!(player instanceof ServerPlayer) || !companion.isAlive()) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            ItemStack now = companion.getItemBySlot(ORDER[i]);
            if (!now.isEmpty() && !ItemStack.matches(now, equipmentAtOpen[i])) {
                companion.reactToGear(AshaLine.GEAR_ARMOR);
                return;
            }
        }
        ItemStack weapon = companion.getItemBySlot(EquipmentSlot.MAINHAND);
        if (!weapon.isEmpty() && !ItemStack.matches(weapon, equipmentAtOpen[4])) {
            companion.reactToGear(AshaLine.GEAR_WEAPON);
            return;
        }
        if (bagFood(companion) > foodAtOpen) {
            companion.reactToGear(AshaLine.GEAR_FOOD);
        }
    }

    // Mayús + clic: de la compañera a tu inventario, y de tu inventario a su hueco que corresponda
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < ASHA_SLOTS) {
            // De Asha (equipo o bolsa) a tu inventario
            if (!moveItemStackTo(stack, ASHA_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, EQUIPMENT_SLOTS, false) && !moveItemStackTo(stack, EQUIPMENT_SLOTS, ASHA_SLOTS, false)) {
            // De tu inventario: primero a su equipo si es una pieza que le sirve, y si no a su bolsa
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    // Un hueco de equipo: las piezas de armadura solo aceptan armadura de su tipo
    private static class EquipmentSlotWidget extends Slot {
        private final EquipmentSlot type;
        private final Mob owner;

        EquipmentSlotWidget(Container container, int index, int x, int y, EquipmentSlot type, Mob owner) {
            super(container, index, x, y);
            this.type = type;
            this.owner = owner;
            // El icono gris de cada hueco vacío (casco, peto...) sale del atlas de Minecraft, así que también cambia con resource packs
            switch (type) {
                case HEAD -> setBackground(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_HELMET);
                case CHEST -> setBackground(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE);
                case LEGS -> setBackground(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS);
                case FEET -> setBackground(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS);
                case OFFHAND -> setBackground(InventoryMenu.BLOCK_ATLAS, InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD);
                default -> {
                }
            }
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (type.isArmor()) {
                return owner.getEquipmentSlotForItem(stack) == type;
            }
            return true;
        }

        @Override
        public int getMaxStackSize() {
            return type.isArmor() ? 1 : super.getMaxStackSize();
        }
    }

    // Hace que los 6 huecos del menú sean directamente el equipo de la compañera
    private static class EquipmentContainer implements Container {
        private final CompanionEntity companion;

        EquipmentContainer(CompanionEntity companion) {
            this.companion = companion;
        }

        @Override
        public int getContainerSize() {
            return EQUIPMENT_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            for (EquipmentSlot slot : ORDER) {
                if (!companion.getItemBySlot(slot).isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public ItemStack getItem(int index) {
            return companion.getItemBySlot(ORDER[index]);
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            ItemStack current = getItem(index);
            if (current.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack removed = current.split(count);
            if (current.isEmpty()) {
                companion.setItemSlot(ORDER[index], ItemStack.EMPTY);
            }
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            ItemStack current = getItem(index);
            companion.setItemSlot(ORDER[index], ItemStack.EMPTY);
            return current;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            companion.setItemSlot(ORDER[index], stack);
        }

        @Override
        public void setChanged() {
        }

        @Override
        public boolean stillValid(Player player) {
            return companion.isAlive();
        }

        @Override
        public void clearContent() {
            for (EquipmentSlot slot : ORDER) {
                companion.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }
}
