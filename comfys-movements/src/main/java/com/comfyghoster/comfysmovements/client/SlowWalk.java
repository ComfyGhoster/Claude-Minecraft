package com.comfyghoster.comfysmovements.client;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.PlayerStates;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// CAMINAR LENTO. Una tecla (Bloq Mayús, por defecto) alterna entre caminar lento y caminar normal, y SOLO cambia al pulsarla: se
// conserva aunque corras, saltes, caigas o te hagan daño. En modo lento puedes correr igual que siempre; al dejar de correr, vuelves a
// caminar lento.
//
// Cómo: en cada tick Minecraft convierte las teclas de moverse en "cuánto hacia delante" y "cuánto hacia el lado" (1 = andar normal).
// En modo lento, LocalPlayerSlowWalkMixin los multiplica por la velocidad lenta. Como el movimiento del jugador lo calcula su propio
// ordenador, el servidor (y los demás jugadores) lo ven andar más despacio
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class SlowWalk {
    public static final KeyMapping SLOW_WALK_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".slow_walk",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_CAPS_LOCK, "key.categories." + ComfysMovements.MODID);

    private static boolean slow;

    private SlowWalk() {
    }

    public static boolean isSlow() {
        return slow;
    }

    // (para las pruebas)
    public static void setSlow(boolean value) {
        slow = value;
    }

    // La tecla: cada pulsación cambia de modo (sin ningún mensaje en pantalla)
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (SLOW_WALK_KEY.consumeClick()) {
            if (!Config.SLOW_WALK.get() || mc.player == null) {
                continue;
            }
            slow = !slow;
        }
    }

    public static void apply(LocalPlayer player) {
        if (!slow || !Config.SLOW_WALK.get() || player != Minecraft.getInstance().player) {
            return;
        }
        // Corriendo se va a la velocidad normal. Agachado, gateando, usando un objeto (comer, tensar el arco...), nadando, volando o
        // montado tampoco se toca: cada cosa tiene ya su propia velocidad
        if (player.isSprinting() || player.isCrouching() || PlayerStates.isCrawling(player) || player.isVisuallyCrawling()
                || player.isUsingItem() || player.isSwimming() || player.isPassenger() || player.getAbilities().flying
                || player.isFallFlying()) {
            return;
        }
        float factor = Config.SLOW_WALK_SPEED.get().floatValue();
        player.xxa *= factor;
        player.zza *= factor;
    }
}
