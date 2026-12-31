package com.comfyghoster.comfysscarymonsters.door;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// La "vida" de las puertas de madera que aporrean los zombis. Cada golpe: sonido de golpe en la puerta, astillas de la
// madera y grietas (las mismas de cuando picas un bloque) que crecen con el daño. Varios zombis suman sus golpes, así que
// la rompen antes. Si nadie la golpea durante un rato, la puerta "se recupera" poco a poco y las grietas desaparecen.
// No se guarda en el mundo: al salir y volver, las puertas están enteras
public final class DoorBreaking {
    // Tras este tiempo sin golpes empieza a recuperarse (30 s), a este ritmo (1 golpe cada 5 s)
    private static final int HEAL_DELAY_TICKS = 600;
    private static final float HEAL_PER_SECOND = 0.2F;

    private static final class DoorDamage {
        float damage;
        long lastHit;
        int shownStage = -1;
    }

    // Por puerta (la mitad de abajo), en cualquier dimensión
    private static final Map<GlobalPos, DoorDamage> DOORS = new HashMap<>();

    private DoorBreaking() {
    }

    // Al cerrar el mundo
    public static void clear() {
        DOORS.clear();
    }

    // ¿Hay aquí una puerta de madera cerrada? Devuelve la posición de su mitad de abajo, o null
    public static BlockPos closedWoodenDoor(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.OPEN)) {
            return null;
        }
        return state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    // Un golpe de un zombi a la puerta (pos = mitad de abajo)
    public static void hit(ServerLevel level, BlockPos pos, Mob zombie) {
        BlockState state = level.getBlockState(pos);
        if (!DoorBlock.isWoodenDoor(state)) {
            return;
        }
        GlobalPos key = GlobalPos.of(level.dimension(), pos.immutable());
        DoorDamage door = DOORS.computeIfAbsent(key, k -> new DoorDamage());
        // (en luna zombie, cada golpe cuenta más: ver zombieMoonDoorDamage)
        door.damage += com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.doorDamage(level);
        door.lastHit = level.getGameTime();
        // Golpe de zombi en puerta de madera (el sonido vanilla, con su tono al azar)
        level.levelEvent(1019, pos, 0);
        // Astillas: partículas del propio bloque de la puerta, a media altura
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                10, 0.25, 0.5, 0.25, 0.15);
        int health = Config.DOOR_HEALTH.get();
        if (door.damage >= health) {
            // Los mods de protección (parcelas, aldeas...) pueden prohibirlo, como con las puertas que rompe Minecraft: se queda a punto de romperse
            if (EventHooks.onEntityDestroyBlock(zombie, pos, state)) {
                breakDoor(level, pos, state, key);
            } else {
                door.damage = health * 0.95F;
                showCracks(level, pos, door, health);
            }
        } else {
            showCracks(level, pos, door, health);
        }
    }

    // Cada tick del servidor (cada segundo de verdad): recupera las puertas que nadie golpea y olvida las que ya no existen
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (DOORS.isEmpty() || server.getTickCount() % 20 != 0) {
            return;
        }
        int health = Config.DOOR_HEALTH.get();
        Iterator<Map.Entry<GlobalPos, DoorDamage>> it = DOORS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<GlobalPos, DoorDamage> entry = it.next();
            ServerLevel level = server.getLevel(entry.getKey().dimension());
            BlockPos pos = entry.getKey().pos();
            DoorDamage door = entry.getValue();
            if (level == null || !level.isLoaded(pos) || !DoorBlock.isWoodenDoor(level.getBlockState(pos))) {
                if (level != null) {
                    clearCracks(level, pos);
                }
                it.remove();
                continue;
            }
            if (level.getGameTime() - door.lastHit > HEAL_DELAY_TICKS) {
                door.damage -= HEAL_PER_SECOND;
                if (door.damage <= 0.0F) {
                    clearCracks(level, pos);
                    it.remove();
                    continue;
                }
                showCracks(level, pos, door, health);
            }
        }
    }

    private static void breakDoor(ServerLevel level, BlockPos pos, BlockState state, GlobalPos key) {
        clearCracks(level, pos);
        DOORS.remove(key);
        // Quitar la mitad de abajo hace que la de arriba desaparezca sola (sin soltar nada)
        level.removeBlock(pos, false);
        // Sonido de puerta rota y la "explosión" de trozos del bloque (lo mismo que hace vanilla)
        level.levelEvent(1021, pos, 0);
        level.levelEvent(2001, pos, Block.getId(state));
        if (Config.DOOR_DROPS.get()) {
            Block.popResource(level, pos, new ItemStack(state.getBlock()));
        }
    }

    // Grietas en las dos mitades de la puerta, de 0 (pocas) a 9 (a punto de romperse)
    private static void showCracks(ServerLevel level, BlockPos pos, DoorDamage door, int health) {
        int stage = Mth.clamp((int) (door.damage / health * 10.0F), 0, 9);
        if (stage != door.shownStage) {
            door.shownStage = stage;
            level.destroyBlockProgress(crackId(pos), pos, stage);
            level.destroyBlockProgress(crackId(pos.above()), pos.above(), stage);
        }
    }

    private static void clearCracks(ServerLevel level, BlockPos pos) {
        level.destroyBlockProgress(crackId(pos), pos, -1);
        level.destroyBlockProgress(crackId(pos.above()), pos.above(), -1);
    }

    // Las grietas van asociadas a "quién rompe": usamos un número propio por posición (negativo, para no coincidir con
    // ningún jugador o mob, cuyos números son positivos)
    private static int crackId(BlockPos pos) {
        // (con las tres coordenadas: dos puertas juntas no pueden compartir número, o sus grietas parpadearían)
        return -1 - ((pos.getX() * 73856093 ^ pos.getY() * 19349663 ^ pos.getZ() * 83492791) & 0x3FFFFFFF);
    }
}
