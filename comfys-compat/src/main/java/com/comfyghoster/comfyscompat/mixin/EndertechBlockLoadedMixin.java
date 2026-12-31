package com.comfyghoster.comfyscompat.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// ARREGLO FORGEENDERTECH / ADVANCED CHIMNEYS (congelones del servidor de 17-44 s).
// Advanced Chimneys busca, para cada fuente de humo (hornos, hogueras...), los bloques de chimenea/multibloque que la rodean
// (WorldSearch$TileNeighbors). Antes de leer cada bloque pregunta a GameWorld.isBlockLoaded si su chunk está cargado, y esa función
// usa level.hasChunk(), que en el servidor solo mira si el chunk "tiene billete" (ticket) para estar cargado, NO si ya terminó de
// cargarse o generarse. Si el chunk aún se está generando, la búsqueda lo lee igualmente y Minecraft PARA el hilo del servidor
// hasta que termine de generarse (ServerChunkCache.getChunk espera): de ahí los tirones enormes al explorar o al entrar al mundo.
// Aquí, en el hilo del servidor, se exige además que el chunk esté YA cargado del todo (getChunkNow). Si no lo está, se responde
// "no cargado" y la búsqueda se salta ese bloque; cuando el chunk termine de cargar, ForgeEndertech avisa (ChunkFullyLoadedEvent)
// y Advanced Chimneys vuelve a buscar, así que el humo sigue funcionando.
// @Pseudo: si ForgeEndertech no está instalado, este arreglo simplemente no se aplica.
@Pseudo
@Mixin(targets = "com.endertech.minecraft.forge.world.GameWorld")
public abstract class EndertechBlockLoadedMixin {

    @Inject(method = "isBlockLoaded", at = @At("HEAD"), cancellable = true, require = 0)
    private static void comfyscompat$onlyReallyLoaded(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        // Solo en el servidor y desde su propio hilo: getChunkNow devuelve null en otros hilos (la búsqueda de bombas de
        // ForgeEndertech corre aparte), y ahí se deja el comportamiento original
        if (level instanceof ServerLevel server && server.getServer().isSameThread()) {
            int cx = SectionPos.blockToSectionCoord(pos.getX());
            int cz = SectionPos.blockToSectionCoord(pos.getZ());
            if (server.getChunkSource().getChunkNow(cx, cz) == null) {
                cir.setReturnValue(false);
            }
            // Si está cargado, sigue la comprobación original (que además descarta los chunks recién cargados)
        }
    }
}
