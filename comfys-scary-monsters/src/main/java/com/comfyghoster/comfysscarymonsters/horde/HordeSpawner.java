package com.comfyghoster.comfysscarymonsters.horde;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

// Herramientas para hacer aparecer zombis de grupos y hordas, con las mismas reglas que un zombi normal:
// - posición válida para un zombi (suelo firme, sitio libre, sin líquido) y lo bastante OSCURA (de noche o en cuevas)
// - nada en Pacífico ni con la regla doMobSpawning apagada
// - el tipo de zombi sale del bioma (en el desierto, momificados; en el resto, zombis y algún aldeano zombi)
// - nunca más de maxNearbyZombies a 64 bloques
public final class HordeSpawner {
    private static final double CAP_RADIUS = 64.0;
    private static final int ATTEMPTS_PER_ZOMBIE = 12;

    private HordeSpawner() {
    }

    // ¿Se pueden añadir zombis aquí ahora?
    public static boolean allowed(ServerLevel level) {
        return level.getDifficulty() != Difficulty.PEACEFUL && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }

    // Cuántos zombis más caben alrededor de este punto con otro tope (la gran horda)
    public static int room(ServerLevel level, Vec3 around, int cap) {
        int nearby = level.getEntitiesOfClass(Mob.class, new AABB(around, around).inflate(CAP_RADIUS),
                mob -> mob.isAlive() && Config.isScaryZombie(mob.getType())).size();
        return Math.max(0, cap - nearby);
    }

    // Cuántos zombis más caben alrededor de este punto
    public static int room(ServerLevel level, Vec3 around) {
        int nearby = level.getEntitiesOfClass(Mob.class, new AABB(around, around).inflate(CAP_RADIUS),
                mob -> mob.isAlive() && Config.isScaryZombie(mob.getType())).size();
        return Math.max(0, Config.MAX_NEARBY_ZOMBIES.get() - nearby);
    }

    // Qué zombi toca aquí según el bioma (de los que aparecen en él y son del mod). Si el bioma no tiene ninguno, zombi normal
    public static EntityType<?> pickType(ServerLevel level, BlockPos pos, RandomSource random) {
        List<MobSpawnSettings.SpawnerData> options = new ArrayList<>();
        int total = 0;
        for (MobSpawnSettings.SpawnerData data : level.getBiome(pos).value().getMobSettings().getMobs(MobCategory.MONSTER).unwrap()) {
            if (Config.isScaryZombie(data.type)) {
                options.add(data);
                total += data.getWeight().asInt();
            }
        }
        if (total <= 0) {
            return EntityType.ZOMBIE;
        }
        int roll = random.nextInt(total);
        for (MobSpawnSettings.SpawnerData data : options) {
            roll -= data.getWeight().asInt();
            if (roll < 0) {
                return data.type;
            }
        }
        return options.get(0).type;
    }

    // Busca un sitio donde pueda aparecer un zombi, a entre minDist y maxDist (en horizontal) de center, a ±8 bloques de
    // altura. Si hidden no es null, que ese jugador no lo vea aparecer. Devuelve null si no encuentra
    public static BlockPos findSpot(ServerLevel level, EntityType<?> type, Vec3 center, double minDist, double maxDist,
            Player hidden, RandomSource random) {
        for (int attempt = 0; attempt < ATTEMPTS_PER_ZOMBIE; attempt++) {
            double angle = random.nextDouble() * Mth.TWO_PI;
            double dist = minDist + random.nextDouble() * (maxDist - minDist);
            int x = Mth.floor(center.x + Math.cos(angle) * dist);
            int z = Mth.floor(center.z + Math.sin(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                continue;
            }
            BlockPos spot = findFloor(level, type, x, Mth.floor(center.y), z, random);
            if (spot != null && (hidden == null || !canSee(hidden, spot))) {
                return spot;
            }
        }
        return null;
    }

    // Igual que findSpot, pero hacia una dirección (ángulo en radianes, ±spread): las oleadas de la gran horda llegan cada una por su lado
    public static BlockPos findSpotToward(ServerLevel level, EntityType<?> type, Vec3 center, double angle, double spread, double minDist,
            double maxDist, Player hidden, RandomSource random) {
        for (int attempt = 0; attempt < ATTEMPTS_PER_ZOMBIE * 2; attempt++) {
            double a = angle + (random.nextDouble() - 0.5) * 2.0 * spread;
            double dist = minDist + random.nextDouble() * (maxDist - minDist);
            int x = Mth.floor(center.x + Math.cos(a) * dist);
            int z = Mth.floor(center.z + Math.sin(a) * dist);
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                continue;
            }
            BlockPos spot = findFloor(level, type, x, Mth.floor(center.y), z, random);
            if (spot != null && (hidden == null || !canSee(hidden, spot))) {
                return spot;
            }
        }
        return null;
    }

    // De arriba abajo, el primer hueco válido para el zombi entre y+8 e y-8
    private static BlockPos findFloor(ServerLevel level, EntityType<?> type, int x, int y, int z, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 8; dy >= -8; dy--) {
            pos.set(x, y + dy, z);
            if (SpawnPlacements.isSpawnPositionOk(type, level, pos)
                    && level.noCollision(type.getSpawnAABB(x + 0.5, pos.getY(), z + 0.5))
                    && Monster.isDarkEnoughToSpawn(level, pos, random)) {
                return pos.immutable();
            }
        }
        return null;
    }

    private static boolean canSee(Player player, BlockPos spot) {
        Vec3 eyes = player.getEyePosition();
        Vec3 target = new Vec3(spot.getX() + 0.5, spot.getY() + 1.5, spot.getZ() + 0.5);
        return player.level().clip(new ClipContext(eyes, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    // Hace aparecer un zombi en ese sitio, como uno normal (con su equipo al azar, bebés, jinetes de gallina...)
    public static Mob spawn(ServerLevel level, EntityType<?> type, BlockPos spot, RandomSource random) {
        Entity entity = type.create(level);
        if (!(entity instanceof Mob mob)) {
            return null;
        }
        mob.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null);
        level.addFreshEntityWithPassengers(mob);
        return mob;
    }
}
