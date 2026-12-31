package com.comfyghoster.comfystimber;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// COMFY'S TIMBER: tala de árboles realista. El tronco no se rompe de un golpe: cada hachazo le hace una muesca (que se ve) y, cuando el
// corte se completa, el árbol entero CAE de una pieza (una entidad que lleva sus bloques y gira sobre la base), se estrella contra el
// suelo, suelta sus troncos y hojas donde ha caído y deja un TOCÓN. Funciona con los árboles de otros mods (etiquetas de troncos y hojas)
@Mod(ComfysTimber.MODID)
public class ComfysTimber {
    public static final String MODID = "comfystimber";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MODID);

    // El tocón: guarda qué tronco era y se dibuja como ese tronco, bajito
    public static final DeferredBlock<StumpBlock> STUMP = BLOCKS.register("stump", () -> new StumpBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StumpBlockEntity>> STUMP_ENTITY = BLOCK_ENTITIES.register("stump",
            () -> BlockEntityType.Builder.of(StumpBlockEntity::new, STUMP.get()).build(null));
    // El árbol cayendo
    public static final DeferredHolder<EntityType<?>, EntityType<FallingTreeEntity>> FALLING_TREE = ENTITIES.register("falling_tree",
            () -> EntityType.Builder.<FallingTreeEntity>of(FallingTreeEntity::new, MobCategory.MISC).sized(1.0f, 1.0f)
                    .clientTrackingRange(12).updateInterval(1).noSummon().build("falling_tree"));

    public ComfysTimber(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        BLOCKS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        ENTITIES.register(modEventBus);
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(ComfysTimber::setup);
        NeoForge.EVENT_BUS.register(ServerTimber.class);
    }

    // Otros mods de tala: se avisa (pueden pelearse por el mismo tronco)
    private static void setup(FMLCommonSetupEvent event) {
        for (String other : new String[] { "timberfall", "immersive_tree_chop", "immersivetreechop", "treechop", "fallingtree",
                "timber", "veinminer" }) {
            if (ModList.get().isLoaded(other)) {
                LOGGER.warn("Comfy's Timber: también está '{}', otro mod de talar árboles. Pueden chocar en el mismo tronco: quita uno de los"
                        + " dos o activa yieldToOtherTimberMods para que Comfy's Timber se aparte", other);
                ServerTimber.otherTimberMod = true;
            }
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
