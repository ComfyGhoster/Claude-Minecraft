package com.comfyghoster.comfystimber;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LA TALA EN EL SERVIDOR: cuenta los hachazos de cada tronco, avisa a todos de cómo va la muesca, y al completarse tumba el árbol
public final class ServerTimber {
    static volatile boolean otherTimberMod;

    // El corte que lleva cada tronco
    private static final class Cut {
        int hits;
        int required;
        Direction face;
        long lastTick;
        ResourceKeyHolder dim;
    }

    private record ResourceKeyHolder(String id) {
    }

    private static final Map<Long, Cut> CUTS = new HashMap<>();
    private static final Map<UUID, Long> LAST_HIT = new HashMap<>();
    // Hachazos como mucho cada tantos ticks (el cliente los manda a su ritmo; esto evita trampas)
    private static final int MIN_HIT_TICKS = 4;
    // Un corte a medias se "cura" si se deja tanto tiempo (ticks)
    private static final int HEAL_TICKS = 600;

    private ServerTimber() {
    }

    static boolean active() {
        return Config.ENABLED.get() && !(otherTimberMod && Config.YIELD.get());
    }

    public static boolean isAxe(ItemStack stack) {
        return !stack.isEmpty() && stack.canPerformAction(ItemAbilities.AXE_DIG);
    }

    static void onHit(ServerPlayer player, BlockPos pos, Direction face) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        ItemStack tool = player.getMainHandItem();
        boolean axe = isAxe(tool);
        if (!active() || !player.canInteractWithBlock(pos, 1.5) || player.isSpectator() || (!axe && Config.ONLY_WITH_AXE.get())) {
            plain(player, pos);
            return;
        }
        long now = level.getGameTime();
        Long last = LAST_HIT.get(player.getUUID());
        if (last != null && now - last < MIN_HIT_TICKS) {
            return;
        }
        PlacedLogs placed = PlacedLogs.of(level);
        Trees.Tree tree = Trees.find(level, pos, Config.MAX_LOGS.get(), placed::contains);
        if (tree == null) {
            plain(player, pos);
            return;
        }
        LAST_HIT.put(player.getUUID(), now);
        Cut cut = CUTS.computeIfAbsent(pos.asLong(), k -> new Cut());
        cut.required = requiredHits(level, pos, state, tool, axe, tree);
        cut.face = face;
        cut.lastTick = now;
        cut.dim = new ResourceKeyHolder(level.dimension().location().toString());
        cut.hits++;
        // El hachazo: sonido de madera mordida (con variación), astillas del lado del golpe, el brazo, el hacha se gasta un poco
        float pitch = 0.85f + level.random.nextFloat() * 0.3f;
        level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 0.9f, pitch);
        level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 1.0f, 0.7f + level.random.nextFloat() * 0.2f);
        Vec3 at = Vec3.atCenterOf(pos).add(face.getStepX() * 0.55, -0.05, face.getStepZ() * 0.55);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y, at.z, 10, 0.15, 0.12, 0.15, 0.12);
        player.swing(InteractionHand.MAIN_HAND);
        player.causeFoodExhaustion(0.05f);
        if (axe && level.random.nextBoolean()) {
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        if (cut.hits >= cut.required) {
            CUTS.remove(pos.asLong());
            send(level, pos, 0, face);
            fell(level, player, pos, tree, tool.copy());
        } else {
            int stage = Mth.clamp((int) Math.ceil(cut.hits * 4.0 / cut.required), 1, 4);
            send(level, pos, stage, face);
        }
    }

    // Hachazos necesarios: base × dureza de la madera × tamaño del árbol ÷ calidad del hacha
    static int requiredHits(Level level, BlockPos pos, BlockState state, ItemStack tool, boolean axe, Trees.Tree tree) {
        float hardness = Math.max(0.5f, state.getDestroySpeed(level, pos)) / 2.0f;
        float axePower = axe ? Mth.clamp(tool.getDestroySpeed(state) / 6.0f, 0.35f, 2.2f) : 0.25f;
        float size = 1.0f + Config.SIZE_MULTIPLIER.get().floatValue() * Math.min(tree.logs().size(), 200) / 60.0f;
        return Math.max(2, Math.round(Config.BASE_HITS.get() * hardness * size / axePower));
    }

    private static void plain(ServerPlayer player, BlockPos pos) {
        PacketDistributor.sendToPlayer(player, new ChopStatePayload(pos, -1, Direction.NORTH));
    }

    private static void send(ServerLevel level, BlockPos pos, int stage, Direction face) {
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(pos), new ChopStatePayload(pos, stage, face));
    }

    // TUMBAR EL ÁRBOL: cae hacia el lado contrario del jugador. Lo de arriba del corte se quita del mundo y lo lleva la entidad que cae; en
    // la base queda el tocón. Si el árbol es enorme (o la animación está apagada) se tala de golpe soltando todo
    static void fell(ServerLevel level, Player player, BlockPos cut, Trees.Tree tree, ItemStack tool) {
        Vec3 center = Vec3.atCenterOf(cut);
        Direction dir = Direction.getNearest(center.x - player.getX(), 0.0, center.z - player.getZ());
        if (dir.getAxis().isVertical()) {
            dir = player.getDirection();
        }
        boolean stumps = Config.STUMPS.get();
        List<BlockPos> falling = new ArrayList<>();
        for (BlockPos log : tree.logs()) {
            if (!(stumps && log.getY() == cut.getY())) {
                falling.add(log);
            }
        }
        List<FallingTreeEntity.Part> parts = new ArrayList<>();
        for (BlockPos p : falling) {
            parts.add(new FallingTreeEntity.Part(p.subtract(cut), level.getBlockState(p), true));
        }
        for (BlockPos p : tree.foliage()) {
            parts.add(new FallingTreeEntity.Part(p.subtract(cut), level.getBlockState(p), false));
        }
        boolean animate = Config.FALL_ANIMATION.get() && parts.size() <= Config.MAX_BLOCKS.get();
        level.playSound(null, cut, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.0f, 0.55f);
        level.playSound(null, cut, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.6f, 0.5f);
        if (!animate) {
            for (FallingTreeEntity.Part part : parts) {
                BlockPos p = cut.offset(part.offset());
                dropBlock(level, part.state(), p, part.log() ? player : null, part.log() ? tool : ItemStack.EMPTY);
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        } else {
            // Primero las hojas (sin avisar a los vecinos: así no se "deshojan" solas al desaparecer los troncos)
            for (int i = parts.size() - 1; i >= 0; i--) {
                level.setBlock(cut.offset(parts.get(i).offset()), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        PlacedLogs placed = PlacedLogs.of(level);
        for (BlockPos log : tree.logs()) {
            placed.remove(log);
        }
        if (stumps) {
            for (BlockPos base : tree.base()) {
                BlockState was = level.getBlockState(base);
                level.setBlock(base, ComfysTimber.STUMP.get().defaultBlockState(), Block.UPDATE_ALL);
                if (level.getBlockEntity(base) instanceof StumpBlockEntity stump) {
                    stump.setLog(was);
                }
            }
        }
        if (animate && !parts.isEmpty()) {
            // El eje de giro: el borde de la base que da hacia donde cae
            double reach = 0.0;
            for (BlockPos base : tree.base()) {
                reach = Math.max(reach, (base.getX() - cut.getX()) * dir.getStepX() + (base.getZ() - cut.getZ()) * dir.getStepZ());
            }
            double edge = reach + 0.5;
            // (con tocón, el árbol baja lo que le falta al tocón para ser un bloque entero: así se apoya en él)
            float shift = stumps ? StumpBlock.HEIGHT - 1.0f : 0.0f;
            Vec3 pivot = new Vec3(cut.getX() + 0.5 + dir.getStepX() * edge, cut.getY() + (stumps ? StumpBlock.HEIGHT : 0.0), cut.getZ() + 0.5
                    + dir.getStepZ() * edge);
            FallingTreeEntity entity = new FallingTreeEntity(level, cut, pivot, shift, dir, parts, player == null ? null : player.getUUID(), tool);
            level.addFreshEntity(entity);
        }
    }

    // Lo que suelta un bloque del árbol (sus botines normales: troncos con el hacha; las hojas, brotes, palos, manzanas...)
    static void dropBlock(ServerLevel level, BlockState state, BlockPos at, Player player, ItemStack tool) {
        BlockEntity be = null;
        Block.dropResources(state, level, at, be, player, tool);
    }

    // ---- Eventos

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof Player && event.getLevel() instanceof ServerLevel level && Trees.isLog(event.getPlacedBlock())) {
            PlacedLogs.of(level).add(event.getPos());
        }
    }

    @SubscribeEvent
    static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PlacedLogs.of(level).remove(event.getPos());
            if (CUTS.remove(event.getPos().asLong()) != null) {
                send(level, event.getPos(), 0, Direction.NORTH);
            }
        }
    }

    // Los cortes abandonados se curan
    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        long now = overworld.getGameTime();
        if (now % 40 != 0) {
            return;
        }
        Iterator<Map.Entry<Long, Cut>> it = CUTS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Cut> e = it.next();
            if (now - e.getValue().lastTick > HEAL_TICKS) {
                it.remove();
                for (ServerLevel level : event.getServer().getAllLevels()) {
                    if (level.dimension().location().toString().equals(e.getValue().dim.id())) {
                        send(level, BlockPos.of(e.getKey()), 0, e.getValue().face);
                    }
                }
            }
        }
    }
}
