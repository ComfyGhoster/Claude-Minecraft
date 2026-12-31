package com.comfyghoster.comfyscombat;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El mazazo en picado (client.MaceDive), en el servidor: comprueba que de verdad cae con el mazo mirando abajo y tiene a alguien debajo, da el
// golpe aplastante de Minecraft y, si acierta, le manda el rebote (maceDiveBounce bloques). Con Ráfaga de viento manda el encantamiento, que
// sube más: no se suman. Si llega al suelo sin haber dado a nadie, el mazo golpea el suelo (land); y si caía desde muy alto y le dio tiempo a ponerse cabeza
// abajo con el mazo por delante (turn), el mazo amortigua la caída entera (cushion). La caída del rebote no duele, porque el propio golpe de Minecraft perdona la caída hasta la altura del golpe
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class MaceBounce {
    // Algo más que el mínimo de Minecraft (1,5): el servidor va un poco por detrás de la pantalla del jugador
    public static final float MIN_FALL = 1.75f;
    // Grados que se puede levantar la mirada sin perder el picado
    public static final double LOOK_SLACK = 15.0;
    private static final double RADIUS = 1.0;
    private static final double DEPTH = 3.0;
    // Lo que puede durar un picado (algo más que en el cliente) y la onda del golpe contra el suelo (bloques)
    private static final int MAX_TICKS = 240;
    private static final double GROUND_WAVE = 2.0;
    // Lo que tarda en ponerse cabeza abajo (lo mismo que la animación del cliente) y lo que se perdona por el retraso de la red
    public static final int TURN_TICKS = 10;
    private static final int TURN_SLACK = 2;
    // La onda al amortiguar: crece con los bloques caídos, entre estos dos radios. Desde GREAT_FALL es una caída enorme
    private static final double WAVE_BASE = 2.5;
    private static final double WAVE_PER_BLOCK = 0.12;
    private static final double WAVE_MIN = 3.0;
    private static final double WAVE_MAX = 8.0;
    public static final double GREAT_FALL = 25.0;
    // Durabilidad que gasta: 2 y uno más cada tantos bloques, con tope
    private static final int WEAR_BASE = 2;
    private static final double WEAR_BLOCKS = 15.0;
    private static final int WEAR_MAX = 8;
    // El aviso del cliente de que llegó al suelo viene un poco después de la caída
    private static final int CUSHION_MEMORY = 20;

    private MaceBounce() {
    }

    static boolean canDive(ServerPlayer player) {
        return Config.MACE_DIVE.get() && Weapons.isMaceWeapon(player.getMainHandItem()) && !player.isSpectator() && player.isAlive()
                && !player.onGround() && FightState.of(player).maceBounces < Config.MACE_DIVE_MAX_BOUNCES.get() && !player.isInWater() && !player.isPassenger() && !player.isFallFlying()
                && !player.hasEffect(ModEffects.STUNNED) && !Downed.isDowned(player);
    }

    // Empieza el picado: hay que estar mirando abajo. Desde aquí ya no importa a dónde mire, cae hasta dar con algo
    static boolean start(ServerPlayer player) {
        if (!canDive(player) || player.getXRot() < Config.PLUNGE_DEGREES.get() - LOOK_SLACK - 5.0) {
            return false;
        }
        FightState fight = FightState.of(player);
        fight.maceDiveStart = player.server.getTickCount();
        fight.maceDiveTurn = null;
        fight.maceDiveFrom = player.getY();
        return true;
    }

    // Empieza a ponerse cabeza abajo
    static boolean turn(ServerPlayer player) {
        FightState fight = FightState.of(player);
        if (!Config.MACE_DIVE_CUSHION.get() || fight.maceDiveStart == null || fight.maceDiveTurn != null || !canDive(player)) {
            return false;
        }
        fight.maceDiveTurn = player.server.getTickCount();
        return true;
    }

    // El cliente dejó el picado a medias (cambió de objeto, se agarró a algo...)
    static void cancel(ServerPlayer player) {
        FightState fight = FightState.of(player);
        fight.maceDiveStart = null;
        fight.maceDiveTurn = null;
    }

    // ¿Le dio tiempo a ponerse cabeza abajo con el mazo por delante?
    private static boolean braced(ServerPlayer player, FightState fight) {
        int now = player.server.getTickCount();
        return fight.maceDiveStart != null && now - fight.maceDiveStart <= MAX_TICKS && fight.maceDiveTurn != null
                && now - fight.maceDiveTurn >= TURN_TICKS - TURN_SLACK && Config.MACE_DIVE.get() && Config.MACE_DIVE_CUSHION.get() && able(player);
    }

    private static boolean able(ServerPlayer player) {
        return Weapons.isMaceWeapon(player.getMainHandItem()) && player.isAlive() && !player.isSpectator()
                && !player.hasEffect(ModEffects.STUNNED) && !Downed.isDowned(player);
    }

    // Al caer (llega antes que el aviso del cliente): si iba con el mazo por delante, sin daño. Va el primero y lo cancela, así tampoco sale la
    // caída fuerte de Comfy's Movements
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FightState fight = FightState.peek(player);
            if (fight != null && braced(player, fight)) {
                event.setCanceled(true);
                cushion(player, fight, event.getDistance());
            }
        }
    }

    private static void cushion(ServerPlayer player, FightState fight, double distance) {
        double fallen = Math.max(distance, fight.maceDiveFrom - player.getY());
        cancel(player);
        fight.maceCushioned = player.server.getTickCount();
        boolean great = fallen >= GREAT_FALL;
        MaceSlam.cushion(player, Math.clamp(WAVE_BASE + fallen * WAVE_PER_BLOCK, WAVE_MIN, WAVE_MAX), great);
        player.getMainHandItem().hurtAndBreak(Math.min(WEAR_MAX, WEAR_BASE + (int) (fallen / WEAR_BLOCKS)), player, EquipmentSlot.MAINHAND);
        ServerFists.broadcast(player, FistAction.MACE_DIVE_CUSHION, great ? 1 : 0, 0);
    }

    // ¿Hay un picado en marcha? (y lo da por acabado)
    private static boolean finish(ServerPlayer player) {
        Integer started = FightState.of(player).maceDiveStart;
        cancel(player);
        return started != null && player.server.getTickCount() - started <= MAX_TICKS;
    }

    // Llegó al suelo sin aplastar a nadie: el mazo golpea el suelo (onda pequeña, polvo y ruido, como el golpe al suelo del combo) y, si
    // tiene a alguien pegado, le da un golpe normal. Sin rebote, y la caída duele como siempre, salvo que el mazo ya la haya amortiguado (onFall)
    static boolean land(ServerPlayer player) {
        FightState fight = FightState.of(player);
        // (en creativo no hay caída que contar: se amortigua aquí)
        if (braced(player, fight)) {
            cushion(player, fight, 0.0);
        }
        boolean cushioned = fight.maceCushioned != null && player.server.getTickCount() - fight.maceCushioned <= CUSHION_MEMORY;
        fight.maceCushioned = null;
        if (!cushioned && !finish(player) || !Config.MACE_DIVE.get() || !able(player)) {
            return false;
        }
        List<LivingEntity> targets = below(player, RADIUS, 1.0);
        if (!targets.isEmpty()) {
            player.attack(targets.get(0));
        }
        if (cushioned) {
            return false;
        }
        MaceSlam.groundHit(player, GROUND_WAVE);
        return true;
    }

    // A quién tiene debajo, el más centrado primero
    public static List<LivingEntity> below(Player player, double radius, double depth) {
        List<LivingEntity> list = FistTargets.findBelow(player, radius, depth);
        list.sort(java.util.Comparator.comparingDouble(e -> {
            double dx = e.getX() - player.getX();
            double dz = e.getZ() - player.getZ();
            return dx * dx + dz * dz;
        }));
        return list;
    }

    static void hit(ServerPlayer player) {
        FightState fight = FightState.of(player);
        Integer started = fight.maceDiveStart;
        Integer turned = fight.maceDiveTurn;
        if (!strike(player)) {
            // (no dio a nadie: sigue cayendo con el mazo por delante)
            fight.maceDiveStart = started;
            fight.maceDiveTurn = turned;
        }
    }

    // ¿Acertó el golpe aplastante?
    private static boolean strike(ServerPlayer player) {
        if (!finish(player) || !canDive(player) || !MaceItem.canSmashAttack(player)) {
            return false;
        }
        List<LivingEntity> targets = below(player, RADIUS, DEPTH);
        if (targets.isEmpty()) {
            return false;
        }
        ItemStack mace = player.getMainHandItem();
        int windBurst = EnchantmentHelper.getItemEnchantmentLevel(
                player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.WIND_BURST), mace);
        player.attack(targets.get(0));
        // (el golpe aplastante, si acierta, pone a cero la caída: si no, lo bloquearon o no le hizo nada)
        boolean landed = !MaceItem.canSmashAttack(player);
        if (landed) {
            FightState.of(player).maceBounces++;
        }
        if (landed && windBurst <= 0 && Config.MACE_DIVE_BOUNCE.get() > 0.0) {
            PacketDistributor.sendToPlayer(player, new FistBouncePayload(0.0f, (float) speedFor(Config.MACE_DIVE_BOUNCE.get()), 0.0f));
        }
        return landed;
    }

    // Al tocar el suelo (o el agua, o trepar) se recuperan los rebotes
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && (player.onGround() || player.isInWater() || player.onClimbable())) {
            FightState fight = FightState.peek(player);
            if (fight != null) {
                fight.maceBounces = 0;
                // (en el agua o trepando se acaba el picado; en el suelo no: aún tiene que llegar el aviso del cliente)
                if (!player.onGround()) {
                    cancel(player);
                }
            }
        }
    }

    // La velocidad hacia arriba con la que se suben esos bloques (con la gravedad y el roce del aire de Minecraft)
    static double speedFor(double blocks) {
        double low = 0.0;
        double high = 4.0;
        for (int i = 0; i < 24; i++) {
            double mid = (low + high) / 2.0;
            double height = 0.0;
            for (double v = mid; v > 0.0; v = (v - 0.08) * 0.98) {
                height += v;
            }
            if (height < blocks) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return high;
    }
}
