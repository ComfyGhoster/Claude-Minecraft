package com.comfyghoster.comfysreload.reload;

import com.comfyghoster.comfysreload.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

// El aviso breve (una "tostada" arriba a la derecha) tras cambiar paquetes. Varias líneas si el texto es largo (el motivo de una
// recarga completa suele llevar la ruta de un archivo)
final class ReloadNotice {
    private static final SystemToast.SystemToastId ID = new SystemToast.SystemToastId(6000L);

    private ReloadNotice() {
    }

    static void show(Minecraft mc, Component message) {
        if (!Config.showNotice()) {
            return;
        }
        SystemToast.forceHide(mc.getToasts(), ID);
        mc.getToasts().addToast(SystemToast.multiline(mc, ID, Component.translatable("comfysreload.notice.title"), message));
    }
}
