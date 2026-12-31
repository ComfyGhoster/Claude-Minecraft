package com.comfyghoster.comfystales.client;

import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfystales.Race;
import com.comfyghoster.comfystales.RacePayloads;
import com.comfyghoster.comfystales.Races;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;

// Las habilidades activas en el cliente: la tecla (Ctrl+F por defecto, se puede cambiar en Controles), lo que le queda
// de recarga a cada una (lo dice el servidor) y el aviso si se pulsa antes de tiempo
public final class ClientAbilities {
    public static final KeyMapping USE_KEY = new KeyMapping("key.comfystales.ability", KeyConflictContext.IN_GAME,
            KeyModifier.CONTROL, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, "key.categories.comfystales");
    private static final int MAX = 8;
    // Ticks que le quedan de recarga, el total de esa recarga y un destello al quedar lista
    private static final int[] REMAINING = new int[MAX];
    private static final int[] TOTAL = new int[MAX];
    private static final int[] READY_FLASH = new int[MAX];
    // La activa elegida (cuando una raza tenga varias, se cambiará con Ctrl + rueda)
    private static int selected;

    private ClientAbilities() {
    }

    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(USE_KEY);
    }

    @Nullable
    static Race race() {
        return Races.byId(ClientRaces.race());
    }

    static int selectedIndex(List<Race.Ability> actives) {
        return Math.min(selected, actives.size() - 1);
    }

    static int remaining(int index) {
        return index >= 0 && index < MAX ? REMAINING[index] : 0;
    }

    static int total(int index) {
        return index >= 0 && index < MAX ? Math.max(1, TOTAL[index]) : 1;
    }

    static int readyFlash(int index) {
        return index >= 0 && index < MAX ? READY_FLASH[index] : 0;
    }

    public static void onCooldown(int index, int remaining, int total) {
        if (index >= 0 && index < MAX) {
            REMAINING[index] = remaining;
            TOTAL[index] = total;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if (!minecraft.isPaused()) {
            for (int i = 0; i < MAX; i++) {
                if (REMAINING[i] > 0) {
                    REMAINING[i]--;
                    if (REMAINING[i] == 0) {
                        READY_FLASH[i] = 20;
                    }
                } else if (READY_FLASH[i] > 0) {
                    READY_FLASH[i]--;
                }
            }
        }
        while (USE_KEY.consumeClick()) {
            tryUse(minecraft);
        }
    }

    static void tryUse(Minecraft minecraft) {
        Race race = race();
        if (race == null || race.actives().isEmpty()) {
            minecraft.player.displayClientMessage(Component.translatable("message.comfystales.no_ability").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        List<Race.Ability> actives = race.actives();
        int index = selectedIndex(actives);
        if (REMAINING[index] > 0) {
            int seconds = (REMAINING[index] + 19) / 20;
            minecraft.player.displayClientMessage(Component.translatable("message.comfystales.cooldown",
                    Component.translatable(race.abilityKey(actives.get(index))), seconds).withStyle(ChatFormatting.GRAY), true);
            return;
        }
        if (ClientWardrobe.serverHasTales()) {
            PacketDistributor.sendToServer(new RacePayloads.UseAbility(index));
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        for (int i = 0; i < MAX; i++) {
            REMAINING[i] = 0;
            READY_FLASH[i] = 0;
        }
        selected = 0;
    }
}
