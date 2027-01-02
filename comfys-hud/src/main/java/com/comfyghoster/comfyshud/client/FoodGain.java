package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

// LO QUE HAS COMIDO: al comer sale en el aire, junto al jugador, el muslo del HUD con lo que ha rellenado, en muslos (+1, +2.5...). Cuenta lo que de
// verdad ha subido la barra: con un solo hueco, un filete da +1. El dibujo es de Comfy's Core (FloatingText); sin Core, no sale
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
final class FoodGain {
    private static final int COLOR = 0xFFD58A;
    // Cuánto se espera a que suba la barra después de tragar (en un servidor tarda un poco)
    private static final int AFTER_EATING = 10;

    private static LocalPlayer lastPlayer;
    private static int lastFood;
    private static int ateAt = -100;

    private FoodGain() {
    }

    @SubscribeEvent
    static void onFinish(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() == Minecraft.getInstance().player && event.getItem().has(DataComponents.FOOD)) {
            ateAt = event.getEntity().tickCount;
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            lastPlayer = null;
            return;
        }
        int food = player.getFoodData().getFoodLevel();
        // (al entrar o reaparecer la barra se rellena sola: eso no es comer)
        if (player != lastPlayer || player.tickCount < 40) {
            lastPlayer = player;
            lastFood = food;
            ateAt = -100;
            return;
        }
        int gain = food - lastFood;
        lastFood = food;
        // (la tarta no es un objeto que se trague: se nota porque sube 2 de golpe. De uno en uno también sube sola en modo pacífico)
        if (gain > 0 && (gain >= 2 || player.tickCount - ateAt <= AFTER_EATING) && Config.FOOD_GAIN.get() && ModList.get().isLoaded("comfyscore")) {
            Floating.show(player, gain);
        }
    }

    // Para las pruebas
    static void devShow(LocalPlayer player) {
        Floating.show(player, 3);
    }

    // (aparte: esta clase usa Core, y solo se carga si está)
    private static final class Floating {
        static void show(LocalPlayer player, int gain) {
            String text = gain % 2 == 0 ? "+" + gain / 2 : "+" + gain / 2 + ".5";
            com.comfyghoster.comfyscore.api.client.FloatingText.add(player.getId(), net.minecraft.network.chat.Component.literal(text), COLOR,
                    StatIcons.drumstick());
        }
    }
}
