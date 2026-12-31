package com.comfyghoster.comfysvegetation;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Los bloques y objetos del mod: un arbolito por cada tipo de madera (TreeTypes)
public final class ModBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ComfysVegetation.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ComfysVegetation.MODID);

    public static final Map<TreeTypes, DeferredBlock<SmallTreeBlock>> SMALL_TREES = new EnumMap<>(TreeTypes.class);
    public static final Map<TreeTypes, DeferredItem<BlockItem>> SMALL_TREE_ITEMS = new EnumMap<>(TreeTypes.class);
    public static final Map<TreeTypes, DeferredBlock<SmallTrunkBlock>> TRUNKS = new EnumMap<>(TreeTypes.class);
    public static final Map<TreeTypes, DeferredItem<BlockItem>> TRUNK_ITEMS = new EnumMap<>(TreeTypes.class);

    static {
        for (TreeTypes type : TreeTypes.values()) {
            DeferredBlock<SmallTreeBlock> block = BLOCKS.register(type.blockName(), () -> new SmallTreeBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().strength(0.4f).sound(SoundType.GRASS)
                            .offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).ignitedByLava()));
            SMALL_TREES.put(type, block);
            SMALL_TREE_ITEMS.put(type, ITEMS.register(type.blockName(), () -> new BlockItem(block.get(), new Item.Properties())));
            DeferredBlock<SmallTrunkBlock> trunk = BLOCKS.register(type.trunkName(), () -> new SmallTrunkBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.6f).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
            TRUNKS.put(type, trunk);
            TRUNK_ITEMS.put(type, ITEMS.register(type.trunkName(), () -> new BlockItem(trunk.get(), new Item.Properties())));
        }
    }

    private ModBlocks() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        modEventBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
                for (DeferredItem<BlockItem> item : SMALL_TREE_ITEMS.values()) {
                    event.accept(item.get());
                }
                for (DeferredItem<BlockItem> item : TRUNK_ITEMS.values()) {
                    event.accept(item.get());
                }
            }
        });
    }
}