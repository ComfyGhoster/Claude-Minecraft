package com.comfyghoster.comfyshud;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// LA PAPELERA del inventario (cliente -> servidor). Ya no destruye al momento: GUARDA el último objeto que se le echa (por jugador, en un
// attachment que sobrevive a cerrar el inventario y a reiniciar; al morir se pierde, salvo con keepInventory: entonces se conserva) y
// ese objeto solo se DESTRUYE cuando se echa OTRO distinto encima. Acciones:
//  - PUT_ALL (clic izquierdo con objeto): mismo objeto guardado -> se apila hasta el máximo (lo que no cabe se queda en el cursor);
//    distinto -> el guardado se destruye y entra el nuevo entero
//  - PUT_ONE (clic derecho con objeto): mete uno (se apila si es el mismo; si es otro, el guardado se destruye y entra uno del nuevo)
//  - TAKE (clic con el cursor vacío): recupera el guardado al cursor
// Todo se valida con lo que el SERVIDOR cree que lleva en el cursor (menu.getCarried()). Después se manda al jugador el contenido de la
// papelera (TrashSync) para que la dibuje. Canal opcional: un servidor sin Comfy's HUD deja entrar igual (entonces no hay papelera)
public record TrashPayload(int action) implements CustomPacketPayload {
    public static final int PUT_ALL = 0;
    public static final int PUT_ONE = 1;
    public static final int TAKE = 2;

    public static final Type<TrashPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "trash"));
    public static final StreamCodec<FriendlyByteBuf, TrashPayload> CODEC = StreamCodec.of((buf, p) -> buf.writeVarInt(p.action),
            buf -> new TrashPayload(buf.readVarInt()));

    // Lo que hay en la papelera de cada jugador
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES,
            ComfysHud.MODID);
    public static final Supplier<AttachmentType<ItemStack>> TRASH = ATTACHMENTS.register("trash",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC).build());

    // Servidor -> cliente: el contenido de la papelera (para dibujarla)
    public record Sync(ItemStack stack) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "trash_sync"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(ItemStack.OPTIONAL_STREAM_CODEC, Sync::stack,
                Sync::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // Lo que dibuja el cliente (lo pone el aviso del servidor; también se adelanta al hacer clic)
    public static ItemStack clientStack = ItemStack.EMPTY;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void init(IEventBus modEventBus) {
        // (el nombre antiguo del mod, igual que en PouchBag)
        ATTACHMENTS.addAlias(ResourceLocation.fromNamespaceAndPath("comfyspack", "trash"), ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "trash"));
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(TrashPayload::register);
        // Al morir con keepInventory (o siendo espectador) se conserva el inventario: lo de la papelera también
        NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, e -> {
            if (e.isWasDeath() && (e.getOriginal().isSpectator()
                    || e.getEntity().level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY))) {
                e.getEntity().setData(TRASH.get(), e.getOriginal().getData(TRASH.get()).copy());
            }
        });
        // Al entrar al mundo (y al reaparecer) se le cuenta qué tiene en la papelera
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> sync(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> sync(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> sync(e.getEntity()));
    }

    private static void sync(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer sp && sp.connection != null && sp.connection.hasChannel(Sync.TYPE)) {
            PacketDistributor.sendToPlayer(sp, new Sync(sp.getData(TRASH.get()).copy()));
        }
    }

    private static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2").optional();
        registrar.playToClient(Sync.TYPE, Sync.CODEC, (payload, context) -> context.enqueueWork(() -> clientStack = payload.stack()));
        registrar.playToServer(TYPE, CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                handle(player, payload.action());
            }
        }));
    }

    private static void handle(ServerPlayer player, int action) {
        // (muerto o de espectador no se toca nada: lo que saliera al cursor se perdería. Una acción desconocida se ignora)
        if (!player.isAlive() || player.isSpectator() || action < PUT_ALL || action > TAKE) {
            return;
        }
        AbstractContainerMenu menu = player.containerMenu;
        ItemStack carried = menu.getCarried();
        ItemStack stored = player.getData(TRASH.get());
        boolean destroyed = false;
        if (action == TAKE) {
            if (!carried.isEmpty() || stored.isEmpty()) {
                return;
            }
            menu.setCarried(stored.copy());
            stored = ItemStack.EMPTY;
        } else {
            if (carried.isEmpty()) {
                return;
            }
            int amount = action == PUT_ONE ? 1 : carried.getCount();
            if (!stored.isEmpty() && ItemStack.isSameItemSameComponents(stored, carried)) {
                // El mismo objeto: se apila (lo que no cabe se queda en el cursor)
                int room = stored.getMaxStackSize() - stored.getCount();
                int moved = Math.min(room, amount);
                if (moved <= 0) {
                    return;
                }
                stored = stored.copyWithCount(stored.getCount() + moved);
                carried.shrink(moved);
            } else {
                // Otro objeto (o vacía): el que había se destruye y entra el nuevo
                destroyed = !stored.isEmpty();
                stored = carried.copyWithCount(amount);
                carried.shrink(amount);
            }
            menu.setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
        }
        player.setData(TRASH.get(), stored);
        menu.broadcastChanges();
        sync(player);
        if (destroyed) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LAVA_EXTINGUISH, SoundSource.PLAYERS, 0.25f, 1.4f);
        }
    }

    // Solo para las pruebas: lo que guarda la papelera de ese jugador (en el servidor)
    public static ItemStack stored(ServerPlayer player) {
        return player.getData(TRASH.get());
    }
}
