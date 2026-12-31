package com.comfyghoster.comfysvegetation.client;

import com.comfyghoster.comfysvegetation.ModBlocks;
import com.comfyghoster.comfysvegetation.TreeTypes;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.FoliageColor;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

// El color de las hojas de los arbolitos (la textura de las hojas de Minecraft es gris y se tiñe): según el bioma, como las
// hojas normales, o el color fijo de abetos y abedules. El cerezo no se tiñe
public final class ColorHandlers {
    private ColorHandlers() {
    }

    private static int fixed(TreeTypes type) {
        return switch (type.tint) {
            case EVERGREEN -> FoliageColor.getEvergreenColor();
            case BIRCH -> FoliageColor.getBirchColor();
            case BIOME -> FoliageColor.getDefaultColor();
            case NONE -> 0xFFFFFF;
        };
    }

    public static void registerBlocks(RegisterColorHandlersEvent.Block event) {
        for (TreeTypes type : TreeTypes.values()) {
            event.register((state, level, pos, tintIndex) -> {
                if (type.tint == TreeTypes.Tint.BIOME && level != null && pos != null) {
                    return BiomeColors.getAverageFoliageColor(level, pos);
                }
                return fixed(type);
            }, ModBlocks.SMALL_TREES.get(type).get());
        }
    }

    public static void registerItems(RegisterColorHandlersEvent.Item event) {
        for (TreeTypes type : TreeTypes.values()) {
            event.register((stack, tintIndex) -> fixed(type), ModBlocks.SMALL_TREE_ITEMS.get(type).get());
        }
    }
}