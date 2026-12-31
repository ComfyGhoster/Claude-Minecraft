package com.comfyghoster.comfysvegetation;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: quién está planeando con la hoja o flotando con pétalos. El movimiento lo hace el cliente de cada jugador (como al
// andar); el servidor solo comprueba que pueda hacerlo (que lleve una hoja), anula el daño de caída, gasta la hoja y avisa a los demás
// jugadores para que vean la animación y la hoja sobre su cabeza
@EventBusSubscriber(modid = ComfysVegetation.MODID)
public final class Glide {
    public static final int NONE = 0;
    public static final int LEAF = 1;
    public static final int PETALS = 2;

    private static final Map<UUID, Integer> MODES = new ConcurrentHashMap<>();
    // Cuántos ticks lleva en ese modo (para gastar la hoja y para no acabar al instante tras el lanzamiento)
    private static final Map<UUID, Integer> TICKS = new ConcurrentHashMap<>();
    // Hasta qué tick (del mundo) no cuenta el daño de caída tras dejar de planear (por si toca el suelo justo al acabar)
    private static final Map<UUID, Long> SAFE_UNTIL = new ConcurrentHashMap<>();

    private Glide() {
    }

    public static int mode(Player player) {
        return MODES.getOrDefault(player.getUUID(), NONE);
    }

    // La hoja que puede usar: primero la de su hueco de accesorios (Curios), si no, cualquiera de su inventario
    public static ItemStack findGlider(Player player) {
        if (ModList.get().isLoaded("curios")) {
            ItemStack curio = CuriosCompat.findGlider(player);
            if (!curio.isEmpty()) {
                return curio;
            }
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof VegItems.GreatLeaf) {
                return stack;
            }
        }
        ItemStack off = player.getOffhandItem();
        return off.getItem() instanceof VegItems.GreatLeaf ? off : ItemStack.EMPTY;
    }

    // Para la prueba automática: la hoja en su hueco (Curios) o, si no hay, en el inventario
    public static void giveForTest(ServerPlayer player, ItemStack stack) {
        if (ModList.get().isLoaded("curios") && CuriosCompat.equip(player, stack)) {
            return;
        }
        player.getInventory().add(stack);
    }

    // Para la prueba automática: qué hueco tiene la hoja
    public static String whereForTest(Player player) {
        if (ModList.get().isLoaded("curios") && !CuriosCompat.findGlider(player).isEmpty()) {
            return "hueco Planeador (Curios)";
        }
        return findGlider(player).isEmpty() ? "ninguno" : "inventario";
    }

    // Lo pide el cliente al pulsar G (o al acabar)
    static void request(ServerPlayer player, int mode) {
        if (mode == LEAF) {
            if (!Config.GLIDING.get() || player.onGround() || player.isInWater() || player.isPassenger() || findGlider(player).isEmpty()) {
                // No puede: se le dice cómo está de verdad (por si su cliente ya había empezado)
                PacketDistributor.sendToPlayer(player, new Payloads.GlideSync(player.getId(), mode(player)));
                return;
            }
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BIG_DRIPLEAF_TILT_DOWN, SoundSource.PLAYERS,
                    0.9f, 0.8f);
        } else if (mode == PETALS) {
            // Flotar con pétalos solo lo da una flor lanzadora (Blossoms); el cliente no puede pedirlo por su cuenta
            return;
        }
        set(player, mode);
    }

    static void set(ServerPlayer player, int mode) {
        int old = mode(player);
        if (old == mode) {
            return;
        }
        if (mode == NONE) {
            MODES.remove(player.getUUID());
            SAFE_UNTIL.put(player.getUUID(), player.level().getGameTime() + 10L);
        } else {
            MODES.put(player.getUUID(), mode);
        }
        TICKS.put(player.getUUID(), 0);
        player.fallDistance = 0.0f;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Payloads.GlideSync(player.getId(), mode));
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Blossoms.tick(player);
        int mode = mode(player);
        if (mode == NONE) {
            return;
        }
        int ticks = TICKS.merge(player.getUUID(), 1, Integer::sum);
        player.fallDistance = 0.0f;
        boolean landed = (player.onGround() && ticks > 6) || player.isInWater() || player.isInLava() || player.isPassenger()
                || player.isFallFlying() || player.isSpectator() || !player.isAlive();
        if (mode == LEAF) {
            ItemStack leaf = findGlider(player);
            if (leaf.isEmpty() || !Config.GLIDING.get()) {
                landed = true;
            } else if (Config.LEAF_WEAR.get() && !player.getAbilities().instabuild && ticks % 20 == 0) {
                leaf.hurtAndBreak(1, player.serverLevel(), player, item -> {
                });
            }
        } else if (mode == PETALS && ticks > 12000) {
            // (por si acaso: los pétalos aguantan hasta el suelo, pero nadie flota más de 10 minutos)
            landed = true;
        }
        if (landed) {
            set(player, NONE);
        }
    }

    // Planeando (o justo al acabar) no hay daño de caída
    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Long safe = SAFE_UNTIL.get(player.getUUID());
        if (mode(player) != NONE || (safe != null && player.level().getGameTime() <= safe)) {
            event.setDistance(0.0f);
            event.setDamageMultiplier(0.0f);
        }
    }

    // Alguien empieza a ver a un jugador que planea: se le cuenta
    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher && mode(target) != NONE) {
            PacketDistributor.sendToPlayer(watcher, new Payloads.GlideSync(target.getId(), mode(target)));
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MODES.remove(event.getEntity().getUUID());
        TICKS.remove(event.getEntity().getUUID());
        SAFE_UNTIL.remove(event.getEntity().getUUID());
    }
}
