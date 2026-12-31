package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.UseAnim;

// CORRER MIENTRAS SE TENSA EL ARCO (o se carga la ballesta). En Minecraft, usar un objeto te deja al 20 % de la velocidad y no deja empezar a
// correr. Aquí, tensando, se puede seguir corriendo o echar a correr como siempre (la tecla de correr o doble toque de W), y con ello también
// correr rápido (FastSprint). Andando sin correr, tensar frena igual que en Minecraft. Lo aplica LocalPlayerDrawSprintMixin
public final class DrawSprint {
    // Como en Minecraft: el segundo toque de W tiene que llegar en 7 ticks
    private static final int DOUBLE_TAP = 7;

    private static boolean wasForward;
    private static int tap;

    private DrawSprint() {
    }

    // ¿Está tensando un arco o cargando una ballesta (de Minecraft o de otro mod), y puede correr haciéndolo?
    public static boolean allows(LocalPlayer player) {
        if (!Config.DRAW_SPRINT.get() || !player.isUsingItem() || player.isPassenger()) {
            return false;
        }
        UseAnim anim = player.getUseItem().getUseAnimation();
        return anim == UseAnim.BOW || anim == UseAnim.CROSSBOW;
    }

    // Cada tick, tras leer las teclas: ¿ha tocado W dos veces seguidas? (Minecraft no lo cuenta mientras se usa un objeto)
    public static boolean doubleTap(LocalPlayer player) {
        boolean forward = player.input.up;
        boolean pressed = forward && !wasForward;
        wasForward = forward;
        if (pressed && tap > 0) {
            tap = 0;
            return true;
        }
        tap = pressed ? DOUBLE_TAP : Math.max(0, tap - 1);
        return false;
    }

    // ¿Corre o quiere correr? (entonces tensar no le frena)
    public static boolean runs(LocalPlayer player, boolean sprintKey, boolean canEat) {
        return player.input.hasForwardImpulse() && !player.isMovingSlowly()
                && (player.isSprinting() || sprintKey && canEat && !player.hasEffect(MobEffects.BLINDNESS));
    }
}
