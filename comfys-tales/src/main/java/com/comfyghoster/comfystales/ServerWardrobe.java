package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La ropa en el servidor:
// - ponerse y quitarse prendas (son objetos normales del inventario: ver "La ropa es un objeto normal")
// - contarle a cada jugador su guardarropa, y a todos lo que lleva puesto cada uno (para dibujarlo)
// - los zombis aparecen a veces con una prenda puesta (o vestidos como Steve, Alex... ver Garments.OUTFITS), que sueltan siempre al morir
// - el elfo aprende y se pone su capa al ser elfo
// - el abrigo: sin ropa se pasa más frío y cada prenda abriga (solo con Cold Sweat instalado: ver updateWarmth)
public final class ServerWardrobe {
    // Probabilidad de que un zombi aparezca con una prenda, y de que lleve una segunda
    private static final float ZOMBIE_GARMENT_CHANCE = 0.3f;
    private static final float ZOMBIE_SECOND_CHANCE = 0.25f;
    // De los zombis con ropa, cuántos llevan el conjunto entero de un personaje de los de siempre (Garments.OUTFITS)
    private static final float ZOMBIE_OUTFIT_CHANCE = 0.12f;

    // ---- Cold Sweat (por sus atributos, sin depender de él para compilar). Unidades de temperatura de Cold Sweat ("MC"):
    // 0,1 = 2,5 °C. Por defecto se está a gusto entre 0,4 y 1,51 (10 °C y 38 °C)
    // - freezing_point: la temperatura por debajo de la cual se pasa frío. En ropa interior sube NAKED_CHILL (3 °C más
    //   friolero); cada punto de abrigo la baja WARMTH_PER_POINT (1,5 °C). Con todo lo más abrigado puesto (9), unos 10 °C menos
    // - cold_dampening: lo deprisa que se enfría (negativo = más rápido). En ropa interior, -0,15; cada punto de abrigo, +0,05
    private static final ResourceLocation FREEZING_POINT = ResourceLocation.fromNamespaceAndPath("cold_sweat", "freezing_point");
    private static final ResourceLocation COLD_DAMPENING = ResourceLocation.fromNamespaceAndPath("cold_sweat", "cold_dampening");
    private static final ResourceLocation WARMTH_MODIFIER = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "garment_warmth");
    private static final double NAKED_CHILL = 0.12;
    private static final double WARMTH_PER_POINT = 0.06;
    private static final double NAKED_DAMPENING = -0.15;
    private static final double DAMPENING_PER_POINT = 0.05;
    // Cada cuántos ticks se vuelve a poner el abrigo (por si algo lo quitó)
    private static final int WARMTH_REFRESH_TICKS = 100;

    // La marca que se guarda en cada zombi al que ya se le ha echado a suertes la ropa
    private static final String ROLLED_TAG = ComfysTales.MODID + "_garment_rolled";

    private ServerWardrobe() {
    }

    public static WardrobeData dataOf(ServerPlayer player) {
        return player.getData(ModAttachments.WARDROBE);
    }

    // Aprende una prenda. Con "announce", un aviso y un sonido (y si ya la conocía, solo el aviso de que ya la tenía)
    public static void learn(ServerPlayer player, Garments.Garment garment, boolean announce) {
        WardrobeData data = dataOf(player);
        Component name = Component.translatable(garment.nameKey()).withStyle(ChatFormatting.GOLD);
        if (data.knows(garment.id())) {
            if (announce) {
                player.displayClientMessage(Component.translatable("wardrobe.comfystales.already", name)
                        .withStyle(ChatFormatting.GRAY), true);
            }
            return;
        }
        player.setData(ModAttachments.WARDROBE, data.learn(garment.id()));
        sync(player);
        if (announce) {
            player.displayClientMessage(Component.translatable("wardrobe.comfystales.learned", name), true);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                    SoundSource.PLAYERS, 0.8f, 1.1f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.4f, 1.4f);
        }
    }

    // El cliente pide ponerse (o quitarse) una prenda: solo si la conoce
    public static void toggle(ServerPlayer player, String garmentId) {
        Garments.Garment garment = Garments.byId(garmentId);
        WardrobeData data = dataOf(player);
        if (garment == null || !data.knows(garmentId)) {
            return;
        }
        player.setData(ModAttachments.WARDROBE, data.toggle(garment));
        sync(player);
        updateWarmth(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                SoundSource.PLAYERS, 0.7f, 1.0f);
    }

    // Le cuenta a él su guardarropa y a todos los que le ven (y a él) lo que lleva puesto
    public static void sync(ServerPlayer player) {
        WardrobeData data = dataOf(player);
        PacketDistributor.sendToPlayer(player, new WardrobePayloads.Mine(data.learned(), data.equippedList()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new WardrobePayloads.Worn(player.getId(), data.equippedList()));
    }

    // Antes el elfo recibía la capa puesta al ser elfo (se apuntaba en "learned"). Ahora el Manto élfico es una prenda que se fabrica: a quien
    // la llevaba de regalo se le quita UNA vez (se apunta con RACIAL_MANTLE_REMOVED para no volver a quitársela si luego fabrica una)
    private static final String RACIAL_MANTLE_REMOVED = "racial_mantle_removed";

    public static void removeRacialMantle(ServerPlayer player) {
        WardrobeData data = dataOf(player);
        if (!data.knows(Garments.ELF_MANTLE.id()) || data.knows(RACIAL_MANTLE_REMOVED)) {
            return;
        }
        if (data.wears(Garments.ELF_MANTLE.id())) {
            data = data.takeOff(Garments.ELF_MANTLE.slot());
        }
        player.setData(ModAttachments.WARDROBE, data.learn(RACIAL_MANTLE_REMOVED));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            migrate(player);
            removeRacialMantle(player);
            sync(player);
            updateWarmth(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
            updateWarmth(player);
        }
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    // Quien empieza a ver a otro jugador se entera de lo que lleva puesto
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, new WardrobePayloads.Worn(target.getId(), dataOf(target).equippedList()));
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % WARMTH_REFRESH_TICKS == 0) {
            updateWarmth(player);
        }
    }

    // ---- Zombis con ropa: al aparecer (no al cargarse del disco), a veces llevan una prenda (o dos), en un hueco de su equipo
    // que esté libre. La sueltan siempre al morir (probabilidad > 1: entera, sin desgastar)
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof Zombie zombie)
                || zombie instanceof ZombifiedPiglin) {
            return;
        }
        // Una sola vez por zombi (al cruzar un portal vuelve a "aparecer": sin esto, cada viaje le daba otra oportunidad de llevar ropa)
        if (zombie.getPersistentData().getBoolean(ROLLED_TAG)) {
            return;
        }
        zombie.getPersistentData().putBoolean(ROLLED_TAG, true);
        var random = zombie.getRandom();
        if (random.nextFloat() >= ZOMBIE_GARMENT_CHANCE) {
            return;
        }
        // A veces va vestido entero como uno de los personajes de siempre (Steve, Alex...): torso, piernas y pies
        if (random.nextFloat() < ZOMBIE_OUTFIT_CHANCE) {
            Garments.Outfit outfit = Garments.OUTFITS.get(random.nextInt(Garments.OUTFITS.size()));
            for (Garments.Garment garment : outfit.pieces()) {
                EquipmentSlot slot = garment.zombieSlot();
                if (slot != null && zombie.getItemBySlot(slot).isEmpty()) {
                    zombie.setItemSlot(slot, new ItemStack(garment.item().get()));
                    zombie.setDropChance(slot, 2.0f);
                }
            }
            return;
        }
        int count = random.nextFloat() < ZOMBIE_SECOND_CHANCE ? 2 : 1;
        List<Garments.Garment> options = new ArrayList<>(Garments.fromZombies());
        for (int i = 0; i < count && !options.isEmpty(); i++) {
            Garments.Garment garment = options.remove(random.nextInt(options.size()));
            EquipmentSlot slot = garment.zombieSlot();
            if (slot == null || !zombie.getItemBySlot(slot).isEmpty()) {
                continue;
            }
            zombie.setItemSlot(slot, new ItemStack(garment.item().get()));
            zombie.setDropChance(slot, 2.0f);
            // Las demás prendas que van en el mismo hueco ya no valen
            options.removeIf(other -> other.zombieSlot() == slot);
        }
    }

    // ---- La ropa es un objeto normal: se recoge al inventario, se guarda en cofres y se pone o se quita en la barra de ropa del inventario
    // (junto al personaje, en Comfy's HUD), con clic derecho teniéndola en la mano o con mayúsculas + clic en el inventario

    // Se pone la prenda de este objeto (que se gasta). Devuelve la prenda que llevaba en ese hueco, como objeto (o vacío). Si el objeto no
    // es una prenda, no hace nada y devuelve null
    private static ItemStack wear(ServerPlayer player, ItemStack stack) {
        Garments.Garment garment = Garments.byItem(stack.getItem());
        if (garment == null) {
            return null;
        }
        WardrobeData data = dataOf(player);
        String old = data.inSlot(garment.slot());
        player.setData(ModAttachments.WARDROBE, data.wear(garment));
        stack.shrink(1);
        Garments.Garment oldGarment = old == null ? null : Garments.byId(old);
        return oldGarment == null ? ItemStack.EMPTY : new ItemStack(oldGarment.item().get());
    }

    private static void changed(ServerPlayer player, boolean on) {
        sync(player);
        updateWarmth(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                SoundSource.PLAYERS, 0.7f, on ? 1.0f : 0.85f);
    }

    // Clic derecho con la prenda en la mano: se la pone, y lo que llevaba en ese hueco pasa a la mano (como las armaduras). Devuelve lo
    // que queda en la mano
    public static ItemStack wearFromHand(ServerPlayer player, ItemStack hand) {
        ItemStack old = wear(player, hand);
        if (old == null) {
            return hand;
        }
        changed(player, true);
        return old;
    }

    // Clic en un hueco de la barra de ropa (index = Garments.Slot). Con una prenda en el cursor, se la pone (si es de ese hueco) y lo que
    // llevaba pasa al cursor. Con el cursor vacío, se quita la prenda: al cursor o, con mayúsculas, al inventario
    public static void clickSlot(ServerPlayer player, int index, boolean shift) {
        if (index < 0 || index >= Garments.Slot.values().length || player.isSpectator() || !player.isAlive()) {
            return;
        }
        Garments.Slot slot = Garments.Slot.values()[index];
        AbstractContainerMenu menu = player.containerMenu;
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty()) {
            Garments.Garment garment = Garments.byItem(carried.getItem());
            if (garment == null || garment.slot() != slot) {
                // (no es ropa de ese hueco)
                player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.4f, 1.3f);
                return;
            }
            ItemStack old = wear(player, carried);
            menu.setCarried(carried.isEmpty() ? old : carried);
            if (!carried.isEmpty() && !old.isEmpty() && !player.getInventory().add(old)) {
                player.drop(old, false);
            }
            menu.broadcastChanges();
            changed(player, true);
            return;
        }
        Garments.Garment worn = Garments.byId(dataOf(player).inSlot(slot) == null ? "" : dataOf(player).inSlot(slot));
        if (worn == null) {
            return;
        }
        ItemStack off = new ItemStack(worn.item().get());
        if (shift) {
            if (!player.getInventory().add(off)) {
                // (inventario lleno: se la deja puesta)
                player.playNotifySound(SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.4f, 1.3f);
                return;
            }
        } else {
            menu.setCarried(off);
        }
        player.setData(ModAttachments.WARDROBE, dataOf(player).takeOff(slot));
        menu.broadcastChanges();
        changed(player, false);
    }

    // Mayúsculas + clic en una prenda del inventario: se la pone directamente (y la que llevaba en ese hueco ocupa su sitio)
    public static void wearFromMenuSlot(ServerPlayer player, int menuSlot) {
        AbstractContainerMenu menu = player.containerMenu;
        if (menuSlot < 0 || menuSlot >= menu.slots.size() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        Slot slot = menu.getSlot(menuSlot);
        // Solo huecos del propio inventario del jugador (no de un cofre, ni el resultado del crafteo)
        if (slot.container != player.getInventory() || !slot.mayPickup(player)) {
            return;
        }
        ItemStack stack = slot.getItem();
        if (!(stack.getItem() instanceof GarmentItem)) {
            return;
        }
        ItemStack old = wear(player, stack);
        if (old == null) {
            return;
        }
        slot.set(stack.isEmpty() ? old : stack);
        if (!stack.isEmpty() && !old.isEmpty() && !player.getInventory().add(old)) {
            player.drop(old, false);
        }
        slot.setChanged();
        menu.broadcastChanges();
        changed(player, true);
    }

    // Los jugadores de antes del cambio tenían prendas "aprendidas" que no llevaban puestas: ahora son objetos y se les dan una vez
    private static void migrate(ServerPlayer player) {
        WardrobeData data = dataOf(player);
        if (data.itemsGiven()) {
            return;
        }
        int given = 0;
        for (String id : data.learned()) {
            Garments.Garment garment = Garments.byId(id);
            if (garment == null || data.wears(id)) {
                continue;
            }
            ItemStack stack = new ItemStack(garment.item().get());
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            given++;
        }
        player.setData(ModAttachments.WARDROBE, data.markItemsGiven());
        if (given > 0) {
            player.displayClientMessage(Component.translatable("wardrobe.comfystales.moved_to_inventory").withStyle(ChatFormatting.GOLD),
                    false);
        }
    }

    // ---- El abrigo (Cold Sweat). Se ponen o se actualizan dos modificadores temporales en sus atributos
    public static void updateWarmth(ServerPlayer player) {
        if (!ModList.get().isLoaded("cold_sweat")) {
            return;
        }
        int warmth = Garments.warmthOf(dataOf(player));
        setModifier(player, FREEZING_POINT, NAKED_CHILL - warmth * WARMTH_PER_POINT);
        setModifier(player, COLD_DAMPENING, NAKED_DAMPENING + warmth * DAMPENING_PER_POINT);
    }

    private static void setModifier(ServerPlayer player, ResourceLocation attributeId, double amount) {
        Holder<Attribute> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(ResourceKey.create(Registries.ATTRIBUTE, attributeId))
                .orElse(null);
        if (attribute == null) {
            return;
        }
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier current = instance.getModifier(WARMTH_MODIFIER);
        if (current != null && current.amount() == amount) {
            return;
        }
        instance.addOrUpdateTransientModifier(new AttributeModifier(WARMTH_MODIFIER, amount, AttributeModifier.Operation.ADD_VALUE));
    }
}
