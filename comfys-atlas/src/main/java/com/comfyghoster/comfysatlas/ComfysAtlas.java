package com.comfyghoster.comfysatlas;

import org.slf4j.Logger;

import com.comfyghoster.comfysatlas.item.AtlasItem;
import com.comfyghoster.comfysatlas.network.AtlasNetwork;
import com.comfyghoster.comfysatlas.quest.QuestCommand;
import com.comfyghoster.comfysatlas.quest.QuestLoader;
import com.comfyghoster.comfysatlas.quest.QuestManager;
import com.comfyghoster.comfysatlas.quest.QuestProgress;
import com.mojang.logging.LogUtils;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// Clase principal de Comfy's Atlas. El Atlas es un LIBRO DE MAPA: en la mano se ve el mapa en vivo en sus dos páginas, con la tecla M se
// abre en grande, y trae la sección de MISIONES para los futuros NPC. Esta clase registra lo que existe en los dos lados (cliente y
// servidor): el objeto, los datos de misiones guardados en cada jugador, los mensajes de red y el comando. Todo lo que se dibuja está en
// client/ (ComfysAtlasClient)
@Mod(ComfysAtlas.MODID)
public class ComfysAtlas {
    public static final String MODID = "comfysatlas";
    public static final Logger LOGGER = LogUtils.getLogger();

    // Un DeferredRegister es una "lista de cosas por registrar": se apuntan aquí y NeoForge las registra en el momento correcto
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<AtlasItem> ATLAS = ITEMS.register("atlas",
            () -> new AtlasItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    // Los "attachments" son datos extra pegados a algo del juego (aquí, a cada jugador): sus misiones. Se guardan con el mundo y
    // se conservan al morir (copyOnDeath)
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<QuestProgress>> QUESTS = ATTACHMENTS.register("quests",
            () -> AttachmentType.serializable(QuestProgress::new).copyOnDeath().build());

    // Lo pone el cliente al arrancar: abre el libro en grande (así el objeto no toca clases de cliente en un servidor)
    public static Runnable openAtlasHook = () -> {
    };

    public ComfysAtlas(IEventBus modEventBus, ModContainer container) {
        ITEMS.register(modEventBus);
        ATTACHMENTS.register(modEventBus);
        // Opciones de cliente (config/comfysatlas-client.toml) y comunes (config/comfysatlas-common.toml)
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerConfig(ModConfig.Type.COMMON, CommonConfig.SPEC);
        modEventBus.addListener(AtlasNetwork::register);
        // Quién está leyendo su Atlas: se cuenta a quien empieza a verlo, y se olvida al salir
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer watcher && event.getTarget() instanceof net.minecraft.server.level.ServerPlayer seen) {
                com.comfyghoster.comfysatlas.network.ReadingPayload.onSeen(watcher, seen);
            }
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) ->
                com.comfyghoster.comfysatlas.network.ReadingPayload.forget(event.getEntity().getUUID()));
        // El Atlas en la pestaña creativa de herramientas
        modEventBus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                event.accept(ATLAS.get());
            }
        });
        // Las misiones de los datapacks (data/<mod>/comfysatlas_quests/*.json) se leen al cargar el mundo y con /reload
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent event) -> event.addListener(new QuestLoader()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> QuestCommand.register(event.getDispatcher()));
        QuestManager.init();
    }
}
