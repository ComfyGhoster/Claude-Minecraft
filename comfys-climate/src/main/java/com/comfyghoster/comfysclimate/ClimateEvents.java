package com.comfyghoster.comfysclimate;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.component.DataComponents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// Los eventos del servidor: el clima de cada jugador se calcula una vez por segundo; la comida y la bebida calientan o refrescan; al
// entrar al mundo o cambiar de dimensión se le vuelve a mandar su temperatura
@EventBusSubscriber(modid = ComfysClimate.MODID)
public final class ClimateEvents {
    private ClimateEvents() {
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        // (repartidos: cada jugador en un tick distinto del segundo)
        if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % 20 == 0) {
            Climate.tick(player);
        }
    }

    // Lo que se come o se bebe: el agua refresca mucho, la leche templa, las sopas y guisos calientan un buen rato, la miel algo, la
    // sandía refresca un poco
    @SubscribeEvent
    static void onUseItem(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !Config.ENABLED.get()) {
            return;
        }
        ItemStack stack = event.getItem();
        Climate.State state = Climate.state(player);
        long now = player.serverLevel().getGameTime();
        float body = Climate.body(player);
        if (stack.is(Items.POTION)) {
            PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
            if (potion != null && potion.is(Potions.WATER)) {
                if (body > 0.0f) {
                    Climate.setBody(player, Math.max(0.0f, body - 25.0f));
                }
                state.coolUntil = now + 20L * 45L;
            }
        } else if (stack.is(Items.MILK_BUCKET)) {
            Climate.setBody(player, body * 0.7f);
        } else if (stack.is(Items.MUSHROOM_STEW) || stack.is(Items.RABBIT_STEW) || stack.is(Items.BEETROOT_SOUP) || stack.is(Items.SUSPICIOUS_STEW)) {
            if (body < 0.0f) {
                Climate.setBody(player, Math.min(0.0f, body + 25.0f));
            }
            state.warmUntil = now + 20L * 90L;
        } else if (stack.is(Items.HONEY_BOTTLE)) {
            if (body < 0.0f) {
                Climate.setBody(player, Math.min(0.0f, body + 8.0f));
            }
        } else if (stack.is(Items.MELON_SLICE)) {
            if (body > 0.0f) {
                Climate.setBody(player, Math.max(0.0f, body - 10.0f));
            }
        } else {
            return;
        }
        Climate.resync(player);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Climate.resync(player);
        }
    }

    @SubscribeEvent
    static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Climate.resync(player);
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Climate.state(player).wet = 0.0f;
            Climate.resync(player);
        }
    }

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        ClimateCommand.register(event.getDispatcher());
    }
}
