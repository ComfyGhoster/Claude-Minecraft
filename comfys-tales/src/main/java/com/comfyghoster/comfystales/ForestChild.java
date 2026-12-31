package com.comfyghoster.comfystales;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.MossBlock;
import net.minecraft.world.level.block.NyliumBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// "Hijo del bosque" (pasiva del Elfo):
// - De día, pisando suelo de bosque (hierba, musgo, hojas, podzol... etiqueta comfystales:forest_ground), recupera medio
//   corazón cada 4 s, si no tiene hambre (al menos 3 muslos).
// - No pisotea los cultivos.
// - Quieto y agachado, cada 1,5 s una planta cercana (a 3 bloques) crece un poco, con las partículas y el sonido del
//   polvo de hueso. No vale para la hierba, el musgo ni el nylium (se extenderían por todas partes)
public final class ForestChild {
    public static final TagKey<Block> FOREST_GROUND = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "forest_ground"));
    private static final int REGEN_EVERY = 80;
    private static final float REGEN_AMOUNT = 1.0f;
    private static final int MIN_FOOD = 6;
    private static final int GROW_EVERY = 30;
    private static final int GROW_RADIUS = 3;
    // Quieto: no se ha movido más de esto (bloques) desde la última vez
    private static final double STILL_DISTANCE = 0.3;

    private static final Map<UUID, Vec3> LAST_POSITION = new HashMap<>();
    private static List<BlockPos> offsets;

    private ForestChild() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !PlayerRaces.is(player, Races.ELF) || !player.isAlive()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (player.tickCount % REGEN_EVERY == 0 && level.isDay() && player.getHealth() < player.getMaxHealth()
                && player.getFoodData().getFoodLevel() >= MIN_FOOD && onForestGround(player)) {
            player.heal(REGEN_AMOUNT);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 0.8, player.getZ(), 3, 0.3, 0.4, 0.3, 0.0);
        }
        if (player.tickCount % GROW_EVERY == 0) {
            Vec3 last = LAST_POSITION.put(player.getUUID(), player.position());
            boolean still = last != null && last.distanceToSqr(player.position()) < STILL_DISTANCE * STILL_DISTANCE;
            if (still && player.isShiftKeyDown() && player.onGround()) {
                growNearbyPlant(level, player);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_POSITION.remove(event.getEntity().getUUID());
    }

    private static boolean onForestGround(ServerPlayer player) {
        return player.getBlockStateOn().is(FOREST_GROUND) || player.level().getBlockState(player.blockPosition()).is(FOREST_GROUND);
    }

    // Busca, en orden aleatorio, una planta que pueda crecer cerca y la hace crecer un poco
    private static void growNearbyPlant(ServerLevel level, ServerPlayer player) {
        List<BlockPos> shuffled = new ArrayList<>(offsets());
        Collections.shuffle(shuffled, new java.util.Random(level.random.nextLong()));
        BlockPos origin = player.blockPosition();
        for (BlockPos offset : shuffled) {
            BlockPos pos = origin.offset(offset);
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop) {
                if (!crop.isMaxAge(state)) {
                    level.setBlock(pos, crop.getStateForAge(crop.getAge(state) + 1), Block.UPDATE_CLIENTS);
                    level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, pos, 0);
                    return;
                }
                continue;
            }
            Block block = state.getBlock();
            if (block instanceof BonemealableBlock plant && !(block instanceof GrassBlock) && !(block instanceof MossBlock)
                    && !(block instanceof NyliumBlock) && plant.isValidBonemealTarget(level, pos, state)) {
                if (plant.isBonemealSuccess(level, level.random, pos, state)) {
                    plant.performBonemeal(level, level.random, pos, state);
                }
                level.levelEvent(LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, pos, 0);
                return;
            }
        }
    }

    private static List<BlockPos> offsets() {
        if (offsets == null) {
            List<BlockPos> list = new ArrayList<>();
            for (int x = -GROW_RADIUS; x <= GROW_RADIUS; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -GROW_RADIUS; z <= GROW_RADIUS; z++) {
                        list.add(new BlockPos(x, y, z));
                    }
                }
            }
            offsets = List.copyOf(list);
        }
        return offsets;
    }

    // No pisotea los cultivos
    @SubscribeEvent
    public static void onTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.player.Player player && PlayerRaces.is(player, Races.ELF)) {
            event.setCanceled(true);
        }
    }
}
