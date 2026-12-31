package com.comfyghoster.comfyscompat.mixin;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.loading.LoadingModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// ARREGLO OXIDE + DRAMATIC DOORS (el juego se cerraba al arrancar).
// Dramatic Doors añade a TODAS las puertas la propiedad "waterlogged" (que puedan tener agua dentro): la mete en la lista de propiedades
// de DoorBlock y, al crear cada puerta, la pone a "false". Pero la puerta oxidada de Oxide (RustableDoorBlock) escribe su propia lista
// SIN llamar a la de DoorBlock, así que la propiedad nunca llega a añadirse y, al ponerla a "false", Minecraft lanza un error.
// Aquí se la añadimos nosotros al final de la lista de Oxide (misma propiedad de Minecraft que usa Dramatic Doors).
// @Pseudo: Oxide puede no estar instalado; entonces este arreglo simplemente no se aplica.
@Pseudo
@Mixin(targets = "com.ordana.oxide.blocks.rusty.RustableDoorBlock")
public abstract class OxideDoorWaterloggedMixin {

    @Inject(method = "createBlockStateDefinition", at = @At("TAIL"), require = 0)
    private void comfyscompat$addWaterlogged(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        // Solo hace falta con Dramatic Doors instalado
        if (LoadingModList.get().getModFileById("dramaticdoors") == null) {
            return;
        }
        try {
            builder.add(BlockStateProperties.WATERLOGGED);
        } catch (IllegalArgumentException alreadyThere) {
            // Si algún día Oxide lo arregla y ya la tiene, no se añade dos veces
        }
    }
}
