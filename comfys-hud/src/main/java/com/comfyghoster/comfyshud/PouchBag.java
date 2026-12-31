package com.comfyghoster.comfyshud;

import java.util.function.Supplier;

import com.comfyghoster.comfyshud.mixin.MenuAccessor;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// LA MOCHILA DE LA CADERA (2026-12-29, pedido del usuario): la bolsita de cuero guarda 9 objetos (3 x 3), que salen al lado del inventario.
//
//  - Dónde se guardan: en un "attachment" (un dato propio que NeoForge pega al jugador y guarda con él en su archivo). Va con el jugador al
//    cambiar de dimensión y al morir con keepInventory; sin keepInventory, los objetos caen al suelo como los demás (PlayerPouchMixin)
//  - Cómo se mueven: son 9 huecos DE VERDAD, añadidos al final del menú del jugador (InventoryMenu, tras el 45). Así Minecraft se encarga
//    de los clics, repartir arrastrando, mayúsculas + clic, las teclas 1-9... y de que el servidor lo compruebe todo
//  - Solo se añaden si los DOS lados tienen esta versión de Comfy's HUD: el canal de red hace de contraseña. Si no, los huecos no
//    coincidirían entre el juego y el servidor (y sin el mod en el servidor no hay dónde guardar nada)
public final class PouchBag extends SimpleContainer implements INBTSerializable<CompoundTag> {
    public static final int SIZE = 9;
    public static final int COLUMNS = 3;

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES,
            ComfysHud.MODID);
    public static final Supplier<AttachmentType<PouchBag>> BAG = ATTACHMENTS.register("pouch",
            () -> AttachmentType.serializable(PouchBag::new).copyOnDeath().build());

    // Solo cuenta en el cliente: ¿la pantalla abierta dibuja la mochila? En las demás (el inventario clásico...) sus huecos no existen
    public static boolean shown;

    // ¿Tiene este jugador la mochila a la vista? (lo avisa su juego con Open; no se guarda). Solo entonces mayúsculas + clic mete cosas en
    // ella: con el inventario clásico abierto, los objetos parecerían desaparecer
    public boolean open;

    public PouchBag() {
        super(SIZE);
    }

    public static PouchBag of(Player player) {
        return player.getData(BAG.get());
    }

    public static void init(IEventBus modEventBus) {
        // (el mod se llamaba "comfyspack": así las mochilas guardadas en mundos de entonces no se pierden)
        ATTACHMENTS.addAlias(ResourceLocation.fromNamespaceAndPath("comfyspack", "pouch"), ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "pouch"));
        ATTACHMENTS.register(modEventBus);
        modEventBus.addListener(PouchBag::register);
    }

    // ---------------------------------------------------------------- guardar y cargar

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        return ContainerHelper.saveAllItems(new CompoundTag(), getItems(), provider);
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        NonNullList<ItemStack> items = getItems();
        items.clear();
        ContainerHelper.loadAllItems(tag, items, provider);
    }

    // ---------------------------------------------------------------- los huecos

    // Un hueco de la mochila. Su x/y no es un sitio de verdad: cada pantalla sabe dónde dibujarlo (son números que no usa ningún otro hueco)
    public static final class PouchSlot extends Slot {
        public PouchSlot(PouchBag bag, int index) {
            super(bag, index, 5000 + index % COLUMNS * 18, 5000 + index / COLUMNS * 18);
        }

        @Override
        public boolean isActive() {
            return shown;
        }
    }

    // Añade los 9 huecos al menú del jugador (una sola vez)
    public static void addSlots(Player player) {
        InventoryMenu menu = player.inventoryMenu;
        if (firstSlot(menu) >= 0) {
            return;
        }
        PouchBag bag = of(player);
        for (int i = 0; i < SIZE; i++) {
            ((MenuAccessor) menu).comfyshud$addSlot(new PouchSlot(bag, i));
        }
    }

    // El número del primer hueco de la mochila en el menú del jugador (-1 si no la tiene)
    public static int firstSlot(InventoryMenu menu) {
        for (int i = 46; i < menu.slots.size(); i++) {
            if (menu.slots.get(i) instanceof PouchSlot) {
                return i;
            }
        }
        return -1;
    }

    // ---------------------------------------------------------------- creativo

    // En creativo el juego le dice al servidor "en este hueco pon esto", pero el servidor solo acepta los huecos de siempre (1 a 45). Este es el
    // mismo aviso para los de la mochila, con las mismas comprobaciones
    public record CreativeSet(int index, ItemStack stack) implements CustomPacketPayload {
        public static final Type<CreativeSet> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "pouch_creative"));
        public static final StreamCodec<RegistryFriendlyByteBuf, CreativeSet> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT,
                CreativeSet::index, ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_STREAM_CODEC), CreativeSet::stack, CreativeSet::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // El cliente avisa de que la pantalla abierta enseña la mochila (o de que ya no)
    public record Open(boolean open) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "pouch_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Open::open, Open::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(Open.TYPE, Open.CODEC,
                (payload, context) -> context.enqueueWork(() -> of(context.player()).open = payload.open()));
        event.registrar("1").optional().playToServer(CreativeSet.TYPE, CreativeSet.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                set(player, payload.index(), payload.stack());
            }
        }));
    }

    private static void set(ServerPlayer player, int index, ItemStack stack) {
        int first = firstSlot(player.inventoryMenu);
        if (!player.gameMode.isCreative() || first < 0 || index < 0 || index >= SIZE || !stack.isItemEnabled(player.level().enabledFeatures())
                || stack.getCount() > stack.getMaxStackSize()) {
            return;
        }
        player.inventoryMenu.getSlot(first + index).setByPlayer(stack);
        player.inventoryMenu.broadcastChanges();
    }
}
