package com.comfyghoster.comfysworkshop;

import com.comfyghoster.comfysworkshop.block.WorkbenchBlock;
import com.comfyghoster.comfysworkshop.menu.WorkshopMenu;
import com.comfyghoster.comfysworkshop.net.CraftRequest;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// Clase principal del mod (cliente y servidor). El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysWorkshop.MODID)
public class ComfysWorkshop {
    public static final String MODID = "comfysworkshop";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    // Un "registro" es la lista oficial donde Minecraft apunta bloques, objetos y menús. Aquí anotamos los nuestros
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredBlock<WorkbenchBlock> WORKBENCH = BLOCKS.register("workbench",
            () -> new WorkbenchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F)
                    .sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    public static final DeferredItem<BlockItem> WORKBENCH_ITEM = ITEMS.registerSimpleBlockItem("workbench", WORKBENCH);

    // El menú de la mesa (la lógica de crafteo que viaja entre servidor y cliente). Es el crafteo normal de Minecraft
    public static final DeferredHolder<MenuType<?>, MenuType<WorkshopMenu>> WORKSHOP_MENU = MENUS.register("workbench",
            () -> new MenuType<>(WorkshopMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public ComfysWorkshop(IEventBus modEventBus, ModContainer container) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        MENUS.register(modEventBus);
        // config/comfysworkshop-server.toml: reglas del mundo (p. ej. si la mesa de Minecraft sigue funcionando)
        container.registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC);
        // config/comfysworkshop-client.toml: lo de cada jugador (si el libro de la mesa enseña también lo que aún no puede fabricar)
        container.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        modEventBus.addListener(ComfysWorkshop::addToCreativeTab);
        modEventBus.addListener(ComfysWorkshop::registerPayloads);
        NeoForge.EVENT_BUS.register(VanillaTableBlocker.class);
    }

    // La mesa aparece en la pestaña "Bloques funcionales" del creativo, junto a la mesa normal
    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(WORKBENCH_ITEM.get());
        }
    }

    // Los "paquetes" son mensajes entre cliente y servidor. Este es el de "fabrícame esta receta"
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(CraftRequest.TYPE, CraftRequest.CODEC, CraftRequest::handle);
    }
}
