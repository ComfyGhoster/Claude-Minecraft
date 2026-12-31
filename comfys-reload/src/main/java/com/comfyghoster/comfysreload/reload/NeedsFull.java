package com.comfyghoster.comfysreload.reload;

import net.minecraft.network.chat.Component;

// "Aquí no vale la recarga rápida": lleva el motivo (texto traducible + el archivo o paquete) para el aviso y el registro
final class NeedsFull extends Exception {
    final String key;
    final String detail;

    NeedsFull(String key, Object detail) {
        super(key + ": " + detail, null, false, false);
        this.key = key;
        this.detail = String.valueOf(detail);
    }

    // (en el aviso, la ruta más corta: "minecraft:textures/block/stone.png" → "block/stone.png")
    Component reason() {
        String shortDetail = detail.replace("minecraft:", "").replace("textures/", "");
        return Component.translatable(key, shortDetail);
    }
}
