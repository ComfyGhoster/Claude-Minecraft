package com.comfyghoster.comfysscarymonsters.horde;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

// La GRAN HORDA: de vez en cuando (no siempre), una horda nocturna es mucho más grande y peligrosa:
// - 24-40 zombis (opciones greatHordeMin/Max) en TRES OLEADAS, cada una desde una dirección distinta (te rodean), separadas por medio
//   minuto; cada oleada se anuncia con su rugido lejano, y al empezar sale un aviso en pantalla
// - más fuertes que los normales: más vida, más daño y algo más rápidos; algunos con armas o armadura de hierro y unos pocos BRUTOS
//   (más grandes, con mucha vida y que casi no retroceden al golpearlos, pero algo más lentos)
// - te cazan durante 5 minutos aunque no te vean
// Cuándo: cuando una noche toca horda nocturna, con probabilidad greatHordeChance es la gran horda, pero nunca antes de que pasen
// greatHordeMinNights noches desde la última de ese jugador (se guarda en el jugador, así sobrevive a cerrar el mundo)
public final class GreatHorde {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final ResourceLocation BOOST = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "great_horde");
    private static final String LAST_NIGHT_KEY = ComfysScaryMonsters.MODID + ":last_great_horde_night";
    private static final double MIN_DIST = 30.0;
    private static final double MAX_DIST = 46.0;
    private static final double SPREAD = 7.0;
    private static final int WAVE_GAP_TICKS = 20 * 30;
    private static final int HUNT_TICKS = 20 * 300;
    // Qué parte del total trae cada oleada
    private static final double[] WAVE_SHARE = { 0.45, 0.35, 0.20 };
    private static final float BRUTE_CHANCE = 0.1F;

    // Una oleada pendiente: cuándo sale, para quién, desde qué dirección (ángulo) y cuántos
    private record Wave(ServerLevel level, UUID player, long at, double angle, int count, int index) {
    }

    private static final List<Wave> WAVES = new ArrayList<>();

    private GreatHorde() {
    }

    // ¿Toca esta noche la gran horda (en vez de la normal)? Mira la probabilidad y que haya pasado el mínimo de noches
    static boolean rollTonight(ServerPlayer player, long night) {
        long last = lastNight(player);
        // (last > night: alguien retrasó el reloj del mundo; si no, no habría gran horda hasta alcanzar otra vez esa noche)
        return (last > night || night - last >= Config.GREAT_HORDE_MIN_NIGHTS.get()) && RANDOM.nextDouble() < Config.GREAT_HORDE_CHANCE.get();
    }

    // La noche de su última gran horda (-1000 = ninguna). Se guarda en la parte de los datos del jugador que NeoForge conserva al morir
    private static long lastNight(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.contains(LAST_NIGHT_KEY)) {
            return kept.getLong(LAST_NIGHT_KEY);
        }
        // (las versiones viejas lo guardaban fuera de esa parte)
        return data.contains(LAST_NIGHT_KEY) ? data.getLong(LAST_NIGHT_KEY) : -1000L;
    }

    private static void rememberNight(ServerPlayer player, long night) {
        CompoundTag data = player.getPersistentData();
        CompoundTag kept = data.getCompound(Player.PERSISTED_NBT_TAG);
        kept.putLong(LAST_NIGHT_KEY, night);
        data.put(Player.PERSISTED_NBT_TAG, kept);
        data.remove(LAST_NIGHT_KEY);
    }

    // Al cerrar el mundo
    static void clear() {
        WAVES.clear();
    }

    // Empieza la gran horda: programa las tres oleadas y avisa. Devuelve cuántos zombis vendrán en total
    public static int start(ServerLevel level, ServerPlayer player) {
        if (!HordeSpawner.allowed(level)) {
            return 0;
        }
        int min = Config.GREAT_HORDE_MIN.get();
        int max = Math.max(min, Config.GREAT_HORDE_MAX.get());
        int total = min + RANDOM.nextInt(max - min + 1);
        long now = level.getGameTime();
        double first = RANDOM.nextDouble() * Mth.TWO_PI;
        int left = total;
        for (int i = 0; i < WAVE_SHARE.length; i++) {
            int count = i == WAVE_SHARE.length - 1 ? left : (int) Math.round(total * WAVE_SHARE[i]);
            left -= count;
            // Cada oleada desde otro lado (a un tercio de vuelta de la anterior, más o menos)
            double angle = first + i * Mth.TWO_PI / 3.0 + (RANDOM.nextDouble() - 0.5) * 0.6;
            WAVES.add(new Wave(level, player.getUUID(), now + 40L + (long) i * WAVE_GAP_TICKS, angle, count, i));
        }
        rememberNight(player, level.getDayTime() / 24000L);
        player.displayClientMessage(Component.translatable("message.comfysscarymonsters.great_horde").withStyle(ChatFormatting.DARK_RED,
                ChatFormatting.BOLD), true);
        ComfysScaryMonsters.LOGGER.debug("A great horde of {} is coming for {}", total, player.getName().getString());
        return total;
    }

    // Cada tick del servidor: saca las oleadas a las que les toca
    static void tick(MinecraftServer server) {
        if (WAVES.isEmpty()) {
            return;
        }
        Iterator<Wave> iterator = WAVES.iterator();
        List<Wave> due = new ArrayList<>();
        while (iterator.hasNext()) {
            Wave wave = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(wave.player());
            // (si el jugador se fue o cambió de dimensión, la oleada no llega)
            if (player == null || player.serverLevel() != wave.level()) {
                iterator.remove();
                continue;
            }
            if (wave.level().getGameTime() >= wave.at()) {
                iterator.remove();
                due.add(wave);
            }
        }
        for (Wave wave : due) {
            ServerPlayer player = server.getPlayerList().getPlayer(wave.player());
            if (player != null) {
                spawnWave(wave, player);
            }
        }
    }

    private static void spawnWave(Wave wave, ServerPlayer player) {
        ServerLevel level = wave.level();
        if (!HordeSpawner.allowed(level)) {
            return;
        }
        EntityType<?> leaderType = HordeSpawner.pickType(level, player.blockPosition(), RANDOM);
        // (como la horda nocturna, no hace falta que no se vea: a 30-46 bloques y de noche, apenas se ve; en campo abierto no habría sitio)
        BlockPos camp = HordeSpawner.findSpotToward(level, leaderType, player.position(), wave.angle(), 0.5, MIN_DIST, MAX_DIST, null, RANDOM);
        if (camp == null) {
            // (por ese lado no hay sitio: desde cualquier otro)
            camp = HordeSpawner.findSpot(level, leaderType, player.position(), MIN_DIST, MAX_DIST, null, RANDOM);
        }
        if (camp == null) {
            return;
        }
        Vec3 center = Vec3.atBottomCenterOf(camp);
        // La gran horda puede pasar del tope normal de zombis cerca (pero no sin límite)
        int cap = Math.max(Config.MAX_NEARBY_ZOMBIES.get(), Config.GREAT_HORDE_MAX.get() + 15);
        int count = Math.min(wave.count(), HordeSpawner.room(level, center, cap));
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            EntityType<?> type = HordeSpawner.pickType(level, camp, RANDOM);
            BlockPos spot = i == 0 ? camp : HordeSpawner.findSpot(level, type, center, 0.0, SPREAD, null, RANDOM);
            Mob mob = spot == null ? null : HordeSpawner.spawn(level, i == 0 ? leaderType : type, spot, RANDOM);
            if (mob != null) {
                empower(mob, RANDOM.nextFloat() < BRUTE_CHANCE);
                // Casi todos van directos a por ti; algunos tardan un poco en reaccionar
                HordeHunt.hunt(mob, player, HUNT_TICKS, RANDOM.nextFloat() < 0.2F ? 20 + RANDOM.nextInt(60) : -1);
                spawned++;
            }
        }
        if (spawned > 0) {
            // El rugido de la oleada, a lo lejos (más grave cuanto más avanzada la horda)
            level.playSound(null, center.x, center.y + 1.0, center.z, ModSounds.ZOMBIE_ROAR.get(), SoundSource.HOSTILE, 7.0F,
                    0.8F - wave.index() * 0.08F);
        }
    }

    // Más fuerte: vida, daño y velocidad; algunos con armas o armadura; los brutos, grandes y duros pero más lentos
    private static void empower(Mob mob, boolean brute) {
        boost(mob, Attributes.MAX_HEALTH, brute ? 2.0 : 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        boost(mob, Attributes.ATTACK_DAMAGE, brute ? 0.9 : 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        boost(mob, Attributes.MOVEMENT_SPEED, brute ? -0.1 : 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        boost(mob, Attributes.FOLLOW_RANGE, 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        if (brute) {
            boost(mob, Attributes.SCALE, 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            boost(mob, Attributes.KNOCKBACK_RESISTANCE, 0.7, AttributeModifier.Operation.ADD_VALUE);
        }
        mob.setHealth(mob.getMaxHealth());
        if (mob.isBaby()) {
            return;
        }
        // Armas y armadura de hierro, a veces (casi nunca las sueltan)
        if (mob.getMainHandItem().isEmpty() && RANDOM.nextFloat() < (brute ? 0.7F : 0.3F)) {
            Item weapon = switch (RANDOM.nextInt(3)) {
                case 0 -> Items.IRON_SWORD;
                case 1 -> Items.IRON_AXE;
                default -> Items.IRON_SHOVEL;
            };
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
            mob.setDropChance(EquipmentSlot.MAINHAND, 0.04F);
        }
        if (mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && RANDOM.nextFloat() < (brute ? 0.6F : 0.2F)) {
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(RANDOM.nextBoolean() ? Items.IRON_HELMET : Items.CHAINMAIL_HELMET));
            mob.setDropChance(EquipmentSlot.HEAD, 0.04F);
        }
        if (mob.getItemBySlot(EquipmentSlot.CHEST).isEmpty() && RANDOM.nextFloat() < (brute ? 0.5F : 0.15F)) {
            mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(RANDOM.nextBoolean() ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE));
            mob.setDropChance(EquipmentSlot.CHEST, 0.04F);
        }
    }

    private static void boost(Mob mob, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.addOrReplacePermanentModifier(new AttributeModifier(BOOST, amount, operation));
        }
    }
}
