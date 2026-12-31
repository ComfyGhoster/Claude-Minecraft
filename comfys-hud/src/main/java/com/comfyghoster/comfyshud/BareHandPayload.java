package com.comfyghoster.comfyshud;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// Cliente -> servidor: el jugador pasa a la mano libre (o la deja). Canal opcional: en un servidor sin Comfy's HUD no hay mano libre
public record BareHandPayload(boolean bare) implements CustomPacketPayload {
    public static final Type<BareHandPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "bare_hand"));
    public static final StreamCodec<ByteBuf, BareHandPayload> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, BareHandPayload::bare,
            BareHandPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(BareHandPayload::register);
        // La F (cambiar de mano) no hace nada con la mano libre: metería en ella el objeto de la mano izquierda
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, LivingSwapItemsEvent.Hands.class, event -> {
            if (event.getEntity() instanceof Player player && BareHand.is(player)) {
                event.setCanceled(true);
            }
        });
    }

    private static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            Player player = context.player();
            // (como al cambiar de casilla: se deja de usar lo que se tenía en la mano principal)
            if (payload.bare() != BareHand.is(player) && player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND) {
                player.stopUsingItem();
            }
            BareHand.set(player, payload.bare());
        }));
    }
}
