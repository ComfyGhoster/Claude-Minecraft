package com.comfyghoster.comfyscompat.mixin;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// ARREGLO FORGEENDERTECH (segunda parte): reparto del trabajo de los chunks recién cargados.
// Cada tick, GameWorld$WorldData.onLevelTick recorre TODOS los chunks que se acaban de cargar y, por cada uno, lanza
// ChunkFullyLoadedEvent; Advanced Chimneys responde revisando todos los bloques con datos (hornos, cofres...) de ese chunk y
// buscando chimeneas alrededor de cada fuente de humo. Al entrar al mundo o al explorar rápido llegan cientos de chunks a la vez
// y todo ese trabajo cae en un solo tick. Además, para decidir si el chunk está listo usa hasChunk() (que solo mira el "billete"
// del chunk) y luego getChunk(), que PARA el servidor si el chunk aún no ha terminado de cargarse.
// Aquí se cambia esa pregunta por:
//  1) ¿está el chunk cargado DE VERDAD? (getChunkNow): si no, se deja para el siguiente tick en vez de esperar;
//  2) ¿queda tiempo en este tick? Se dan como mucho BUDGET_NS (4 ms) por tick y nivel; el resto de chunks espera turno al tick
//     siguiente (siguen en la lista de ForgeEndertech, no se pierden).
// @Pseudo: si ForgeEndertech no está instalado, este arreglo simplemente no se aplica.
@Pseudo
@Mixin(targets = "com.endertech.minecraft.forge.world.GameWorld$WorldData")
public abstract class EndertechFreshChunksMixin {

    // Tiempo máximo por tick (en nanosegundos) para avisar de chunks recién cargados: 4 ms de los 50 ms que dura un tick
    @Unique
    private static final long comfyscompat$BUDGET_NS = 4_000_000L;

    // Qué nivel y qué tick se está contando, y cuándo empezó ese tick a avisar de chunks
    @Unique
    private static ServerLevel comfyscompat$budgetLevel;
    @Unique
    private static long comfyscompat$budgetTick = Long.MIN_VALUE;
    @Unique
    private static long comfyscompat$budgetStart;

    @Redirect(method = "onLevelTick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkSource;hasChunk(II)Z"),
            require = 0)
    private static boolean comfyscompat$readyAndInBudget(ChunkSource source, int x, int z) {
        if (!(source instanceof ServerChunkCache cache)) {
            return source.hasChunk(x, z);
        }
        ServerLevel level = cache.level;
        long tick = level.getGameTime();
        long now = System.nanoTime();
        // Primer chunk de este tick (en este nivel): empieza la cuenta
        if (level != comfyscompat$budgetLevel || tick != comfyscompat$budgetTick) {
            comfyscompat$budgetLevel = level;
            comfyscompat$budgetTick = tick;
            comfyscompat$budgetStart = now;
        } else if (now - comfyscompat$budgetStart > comfyscompat$BUDGET_NS) {
            // Ya se gastó el tiempo de este tick: este chunk espera al siguiente
            return false;
        }
        // Solo si el chunk ya está cargado del todo; si no, getChunk() pararía el servidor esperándolo
        return cache.getChunkNow(x, z) != null;
    }
}
