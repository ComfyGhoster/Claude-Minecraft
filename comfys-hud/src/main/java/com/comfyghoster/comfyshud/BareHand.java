package com.comfyghoster.comfyshud;

// La MANO LIBRE: la casilla de más a la derecha de la hotbar, donde nunca hay nada. No es un hueco del inventario, es un ESTADO: mientras
// está puesto, la mano principal cuenta como vacía aunque la casilla elegida (Inventory.selected) tenga un objeto, que se queda donde está.
// Esta interfaz se la añade InventoryMixin al inventario del jugador, así que cualquier Inventory se puede tratar como un BareHand.
// El cliente lo decide (client/FreeHand) y se lo cuenta al servidor con BareHandPayload
public interface BareHand {
    boolean comfyshud$isBare();

    void comfyshud$setBare(boolean bare);

    static boolean is(net.minecraft.world.entity.player.Player player) {
        return ((BareHand) player.getInventory()).comfyshud$isBare();
    }

    static void set(net.minecraft.world.entity.player.Player player, boolean bare) {
        ((BareHand) player.getInventory()).comfyshud$setBare(bare);
    }
}
