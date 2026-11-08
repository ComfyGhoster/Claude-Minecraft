package com.comfyghoster.comfyscompanions;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Eventos del servidor que mueven a las compañeras
@EventBusSubscriber(modid = ComfysCompanions.MODID)
public class ServerEvents {
    private ServerEvents() {
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CompanionManager.onLogin(player);
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        CompanionManager.tick(event.getServer());
        CompanionVoice.tick(event.getServer());
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        CompanionManager.reset();
    }

    // El jugador va a cruzar un portal: su compañera, si está cerca, se guarda para reaparecer a su lado al otro lado
    @SubscribeEvent
    static void onTravel(EntityTravelToDimensionEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer player) {
            CompanionManager.beforeDimensionChange(player);
        }
    }

    // El jugador rompe un bloque de paja: Asha, si puede, le ayuda con la de alrededor
    @SubscribeEvent
    static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && !(player instanceof FakePlayer) && CompanionEntity.isHay(event.getState())) {
            CompanionManager.onOwnerCutHay(player, event.getPos());
        }
    }

    // El jugador rompe una mena: si Asha se la había señalado, lo celebra
    @SubscribeEvent
    static void onOreBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && !(player instanceof FakePlayer) && event.getState().is(Tags.Blocks.ORES)) {
            CompanionManager.onOwnerBrokeOre(player, event.getPos());
        }
    }

    // El jugador recoge algo del suelo: si se lo había tirado Asha (madera, comida), ella lo nota
    @SubscribeEvent
    static void onPickup(ItemEntityPickupEvent.Post event) {
        if (event.getPlayer() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            CompanionManager.onOwnerPickedUp(player, event.getItemEntity(), event.getOriginalStack());
        }
    }

    // El jugador termina de comer algo
    @SubscribeEvent
    static void onUseItemFinish(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && event.getItem().has(DataComponents.FOOD)) {
            CompanionManager.onOwnerAte(player);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CompanionManager.afterDimensionChange(player);
        }
    }
}
