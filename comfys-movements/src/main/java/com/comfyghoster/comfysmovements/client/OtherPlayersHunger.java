package com.comfyghoster.comfysmovements.client;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

// En el cliente: qué OTROS jugadores tienen hambre, según avisa el servidor (HungerSync -> HungerPayload). Minecraft solo manda a cada
// cliente su propia hambre. Lo usa la cojera por hambre de Comfy's Animations (a través de MovementsClientApi.isHungry)
public final class OtherPlayersHunger {
    // Ids de entidad de los jugadores con hambre (en el mundo actual)
    private static final Set<Integer> HUNGRY = new HashSet<>();
    private static Object level;

    private OtherPlayersHunger() {
    }

    public static void set(int entityId, boolean hungry) {
        forgetOnWorldChange();
        if (hungry) {
            HUNGRY.add(entityId);
        } else {
            HUNGRY.remove(entityId);
        }
    }

    static boolean isHungry(Player player) {
        forgetOnWorldChange();
        return HUNGRY.contains(player.getId());
    }

    // Los ids son de cada mundo: al cambiar de mundo (o salir) se olvidan
    private static void forgetOnWorldChange() {
        Object now = Minecraft.getInstance().level;
        if (now != level) {
            level = now;
            HUNGRY.clear();
        }
    }
}
