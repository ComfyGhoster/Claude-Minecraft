package com.comfyghoster.comfystales;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

// Los bloques del mod
public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ComfysTales.MODID);

    // El guardarropa: un armario de madera de dos bloques de alto (ver WardrobeBlock)
    public static final DeferredBlock<WardrobeBlock> WARDROBE = BLOCKS.register("wardrobe",
            () -> new WardrobeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .instrument(NoteBlockInstrument.BASS)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
                    .ignitedByLava()
                    .pushReaction(PushReaction.BLOCK)));

    private ModBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
