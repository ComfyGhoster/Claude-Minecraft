package com.comfyghoster.comfyscinematics;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

// Qué se dibuja de tu personaje durante las cinemáticas: entero, nada (con la cámara dentro de su cabeza) o, en las que vives desde tus ojos, solo los
// brazos. Mientras se dibujan así, para los demás mods es una primera persona (FirstPersonMode): no ponen pelo, caras ni sombreros
final class ArmsOnly {
    private static boolean drawing;

    private ArmsOnly() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, event -> {
            if (event.getEntity() != Minecraft.getInstance().player) {
                return;
            }
            if (CinematicDirector.hidesPlayer()) {
                event.setCanceled(true);
            } else if (CinematicDirector.showsArms()) {
                drawing = true;
                FirstPersonMode.setFirstPersonPass(true);
                // (Minecraft acaba de decidir qué piezas se ven: se dejan solo los brazos, con sus mangas si las lleva)
                PlayerModel<AbstractClientPlayer> model = event.getRenderer().getModel();
                boolean right = model.rightSleeve.visible;
                boolean left = model.leftSleeve.visible;
                model.setAllVisible(false);
                model.rightArm.visible = model.leftArm.visible = true;
                model.rightSleeve.visible = right;
                model.leftSleeve.visible = left;
            }
        });
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, event -> end());
        // (por si otro mod cortó el dibujo a medias)
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, event -> end());
    }

    private static void end() {
        if (drawing) {
            drawing = false;
            FirstPersonMode.setFirstPersonPass(false);
        }
    }
}
