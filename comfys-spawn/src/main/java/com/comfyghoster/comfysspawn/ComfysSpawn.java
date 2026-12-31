package com.comfyghoster.comfysspawn;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Clase principal de Comfy's Spawn: la ZONA DE INICIO (como en Hytale). En un mundo nuevo el jugador aparece dentro de una gran cúpula
// de piedra con musgo y raíces, con un cofre de regalo, y sale por una PUERTA GIGANTE que se abre con una animación de cine.
// Es de AMBOS lados: el servidor construye la cúpula y guarda si la puerta está abierta; el cliente dibuja y anima la puerta
// (lo que es solo del cliente está en ComfysSpawnClient)
@Mod(ComfysSpawn.MODID)
public class ComfysSpawn {
    public static final String MODID = "comfysspawn";
    public static final Logger LOGGER = LogUtils.getLogger();

    // Los "registros diferidos": listas de cosas nuevas (bloques, objetos...) que NeoForge añade al juego en el momento adecuado
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MODID);

    // El NÚCLEO de la gran puerta: el bloque de abajo en el centro. Guarda si está abierta y desde cuándo (su BlockEntity), y el
    // cliente dibuja desde él las dos hojas de 2,5 x 7 bloques
    public static final DeferredBlock<GranPuertaBlock> GRAN_PUERTA = BLOCKS.register("gran_puerta",
            () -> new GranPuertaBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(8.0f, 1200.0f)
                    .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK)));
    // El HUECO: bloques invisibles y sólidos que tapan el resto del vano mientras la puerta está cerrada (se quitan al abrirse)
    public static final DeferredBlock<HuecoBlock> HUECO = BLOCKS.register("gran_puerta_hueco",
            () -> new HuecoBlock(BlockBehaviour.Properties.of().strength(-1.0f, 3600000.0f).noLootTable().noOcclusion()
                    .sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, p, e) -> false)));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> GRAN_PUERTA_ITEM = ITEMS.registerSimpleBlockItem(GRAN_PUERTA);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GranPuertaBlockEntity>> GRAN_PUERTA_ENTITY = BLOCK_ENTITIES
            .register("gran_puerta", () -> BlockEntityType.Builder.of(GranPuertaBlockEntity::new, GRAN_PUERTA.get()).build(null));

    public ComfysSpawn(IEventBus modEventBus, ModContainer container) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITIES.register(modEventBus);
        // Crea config/comfysspawn-common.toml (COMMON: vale para el servidor integrado y para uno dedicado)
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modEventBus.addListener(ComfysSpawn::addToCreativeTab);
        // Los eventos del juego (servidor arrancado, jugador que entra o reaparece) los atiende SpawnZone
        NeoForge.EVENT_BUS.register(SpawnZone.class);
    }

    // La puerta también se puede colocar a mano en creativo (pestaña de bloques funcionales)
    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(GRAN_PUERTA_ITEM.get());
        }
    }
}
