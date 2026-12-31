package com.comfyghoster.comfystales.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

// Las hojas que siguen al elfo al correr (ElfLeafParticle). Cada ordenador las crea para los elfos que ve corriendo
// (también los de otros jugadores), así que no hace falta enviar nada por la red.
// - Al EMPEZAR a correr, un puñado de hojas se levanta del suelo alrededor de los pies, como arrastradas.
// - Mientras corre, va arrancando alguna más del suelo, hasta un máximo por jugador.
// Respeta la opción de partículas de Minecraft (en "mínimas" no salen; en "reducidas", la mitad).
final class ElfLeaves {
    private static final int MAX_PER_PLAYER = 32;
    private static final int START_BURST = 18;
    // Cada cuántos ticks arranca una hoja nueva mientras corre
    private static final int SPAWN_EVERY = 2;
    // Más lejos que esto de la cámara, no merece la pena
    private static final double MAX_DISTANCE = 64.0;
    // Cuántas son de azalea florida (con florecitas rosas) en vez de hojas normales del bioma
    private static final float FLOWER_CHANCE = 0.2f;

    // Hojas vivas de cada jugador (las propias partículas lo restan al desaparecer)
    private static final Map<AbstractClientPlayer, int[]> COUNTS = new WeakHashMap<>();

    private ElfLeaves() {
    }

    static void tick(AbstractClientPlayer player, boolean running, boolean startedRunning) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || player.distanceToSqr(minecraft.player) > MAX_DISTANCE * MAX_DISTANCE) {
            return;
        }
        ParticleStatus status = minecraft.options.particles().get();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        int max = status == ParticleStatus.DECREASED ? MAX_PER_PLAYER / 2 : MAX_PER_PLAYER;
        int[] count = COUNTS.computeIfAbsent(player, key -> new int[1]);
        if (startedRunning) {
            int burst = Math.min(START_BURST, max - count[0]);
            for (int i = 0; i < burst; i++) {
                spawn(minecraft, level, player, count, true);
            }
        } else if (running && player.tickCount % SPAWN_EVERY == 0 && count[0] < max) {
            spawn(minecraft, level, player, count, false);
        }
    }

    // Un puñado de hojas que se levanta de golpe alrededor de los pies (los barridos de pierna de Comfy's Combat). Como no está
    // corriendo, las hojas suben y luego caen revoloteando
    static void burst(AbstractClientPlayer player, int amount) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null || player.distanceToSqr(minecraft.player) > MAX_DISTANCE * MAX_DISTANCE) {
            return;
        }
        ParticleStatus status = minecraft.options.particles().get();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        int max = status == ParticleStatus.DECREASED ? MAX_PER_PLAYER / 2 : MAX_PER_PLAYER;
        int[] count = COUNTS.computeIfAbsent(player, key -> new int[1]);
        int toSpawn = Math.min(status == ParticleStatus.DECREASED ? amount / 2 : amount, max - count[0]);
        for (int i = 0; i < toSpawn; i++) {
            spawn(minecraft, level, player, count, true);
        }
    }

    // Una hoja que sale del suelo cerca de los pies (en el arranque, alrededor; corriendo, algo por detrás) y sube
    private static void spawn(Minecraft minecraft, ClientLevel level, AbstractClientPlayer player, int[] count, boolean burst) {
        RandomSource random = level.random;
        float angle = random.nextFloat() * Mth.TWO_PI;
        double distance = 0.3 + random.nextDouble() * (burst ? 0.9 : 0.6);
        double x = player.getX() + Mth.cos(angle) * distance - player.getDeltaMovement().x * (burst ? 0.0 : 3.0);
        double z = player.getZ() + Mth.sin(angle) * distance - player.getDeltaMovement().z * (burst ? 0.0 : 3.0);
        double y = player.getY() + 0.05;
        // Hacia arriba y algo hacia fuera, como si el paso las levantara
        double up = 0.12 + random.nextDouble() * (burst ? 0.2 : 0.12);
        double out = 0.04 + random.nextDouble() * 0.05;
        // Las "hojas" son trocitos del bloque que pisa (hierba, tierra, arena, piedra, nieve...); si no pisa nada sólido (aire,
        // agua), hojas normales del bioma, algunas de azalea florida
        // (en el aire, en una patada o un salto, se busca el bloque de debajo, hasta 12 más abajo)
        BlockPos ground = player.blockPosition().below();
        BlockState leaves = level.getBlockState(ground);
        for (int i = 0; i < 12 && (leaves.isAir() || !leaves.getFluidState().isEmpty()); i++) {
            ground = ground.below();
            leaves = level.getBlockState(ground);
        }
        BlockPos pos = ground;
        if (leaves.isAir() || !leaves.getFluidState().isEmpty() || leaves.getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE) {
            leaves = random.nextFloat() < FLOWER_CHANCE ? Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()
                    : Blocks.OAK_LEAVES.defaultBlockState();
            pos = BlockPos.containing(x, y, z);
        }
        // Sobre hierba, briznas verdes del color del bioma (la partícula del bloque de hierba es de tierra)
        if (leaves.is(Blocks.GRASS_BLOCK)) {
            leaves = Blocks.SHORT_GRASS.defaultBlockState();
        }
        TextureAtlasSprite sprite = minecraft.getBlockRenderer().getBlockModelShaper().getParticleIcon(leaves);
        // El tinte del bloque en este bioma
        int color = minecraft.getBlockColors().getColor(leaves, level, pos, 0);
        if (color == -1) {
            color = 0xFFFFFF;
        }
        minecraft.particleEngine.add(new ElfLeafParticle(level, x, y, z, Mth.cos(angle) * out, up, Mth.sin(angle) * out,
                player, sprite, color, count));
    }
}
