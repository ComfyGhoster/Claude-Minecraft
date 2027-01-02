package com.comfyghoster.comfysatlas.client;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.map.BlockColorCache;
import com.comfyghoster.comfysatlas.client.map.HandMap;
import com.comfyghoster.comfysatlas.client.map.MapScanner;
import com.comfyghoster.comfysatlas.client.map.DeathMarks;
import com.comfyghoster.comfysatlas.client.map.MapStore;
import com.comfyghoster.comfysatlas.client.screen.AtlasScreen;
import com.comfyghoster.comfysatlas.death.DeathPoints;
import com.comfyghoster.comfysatlas.network.AtlasNetwork;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

// La parte de CLIENTE de Comfy's Atlas (solo se carga en el juego, no en un servidor): la tecla M, el dibujante del mapa, el libro en la
// mano, la pantalla grande y los avisos de misiones
@Mod(value = ComfysAtlas.MODID, dist = Dist.CLIENT)
public class ComfysAtlasClient {
    private static boolean deathRecorded;
    // ¿Se le ha visto vivo desde que entró en este mundo?
    private static boolean seenAlive;

    public ComfysAtlasClient(IEventBus modEventBus, ModContainer container) {
        // Botón de ajustes en la lista de mods (la pantalla de opciones de NeoForge, con los textos traducidos)
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        ComfysAtlas.openAtlasHook = () -> BookReading.open(Minecraft.getInstance());
        AtlasNetwork.onReading = BookReading::onPayload;
        AtlasNetwork.onSync = ClientQuests::onSync;
        AtlasNetwork.onFeats = ClientFeats::onPayload;
        AtlasNetwork.onNotify = ClientQuests::onNotify;

        modEventBus.addListener((RegisterKeyMappingsEvent event) -> event.register(AtlasKeys.OPEN));
        modEventBus.addListener((RegisterClientExtensionsEvent event) -> event.registerItem(new IClientItemExtensions() {
            private AtlasItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new AtlasItemRenderer();
                }
                return renderer;
            }

            // Tercera persona: los dos brazos sujetan el libro (si la otra mano está libre)
            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                if (hand == InteractionHand.MAIN_HAND && entity.getOffhandItem().isEmpty()) {
                    return AtlasArmPose.get();
                }
                return HumanoidModel.ArmPose.ITEM;
            }
        }, ComfysAtlas.ATLAS.get()));
        // El mapa en la pantalla (en tercera persona)
        modEventBus.addListener(com.comfyghoster.comfysatlas.client.map.MapHud::registerLayer);
        // Las misiones activas, en el centro a la izquierda
        modEventBus.addListener(QuestHud::registerLayer);
        // Al recargar los paquetes de recursos, los colores de los bloques pueden cambiar
        modEventBus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(
                (ResourceManagerReloadListener) manager -> {
                    BlockColorCache.clear();
                    com.comfyghoster.comfysatlas.client.map.MobIcons.clear();
                }));

        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, HandBook::onRenderHand);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre.class, HandBook::onGuiLayer);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre.class, BookReading::onMouse);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, event -> BookHold.checkSwitch(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, BookLife::onFrame);
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel().isClientSide()) {
                MapScanner.enqueue(event.getChunk().getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            MapStore.close();
            ClientQuests.clear();
            BookReading.clear();
        });

        // Solo al probar desde el proyecto: las pruebas automáticas (src/dev/java, no van en el jar publicado)
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfysatlas.client.DevAtlasTest").getMethod("init").invoke(null);
            } catch (ClassNotFoundException e) {
                // (sin las pruebas: nada que hacer)
            } catch (ReflectiveOperationException | LinkageError e) {
                ComfysAtlas.LOGGER.warn("Could not start the dev tests", e);
            }
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        BookSkin.prepare();
        MapStore.tick(mc);
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            seenAlive = false;
            return;
        }
        MapScanner.tick(mc);
        BookHold.checkSwitch(mc);
        BookHold.tick(mc);
        BookReading.tickMine(mc, player);
        if (mc.screen == null) {
            AtlasScreen.prepare(mc);
        }
        // La tecla M
        while (AtlasKeys.OPEN.consumeClick()) {
            if (mc.screen == null) {
                // (al morir se cae el Atlas: quien puede viajar a su punto de muerte abre el mapa sin él)
                if (!Config.REQUIRE_BOOK.get() || hasAtlas(player) || DeathPoints.canTeleport(player) && MapStore.lastDeath() != null) {
                    BookReading.open(mc);
                } else {
                    player.displayClientMessage(Component.translatable("comfysatlas.need_book"), true);
                }
            }
        }
        // El mapa de las páginas, solo si llevas el libro en la mano
        if (HandBook.isAtlas(player.getMainHandItem()) || HandBook.isAtlas(player.getOffhandItem())) {
            HandMap.update(mc, Config.MAP_IN_HAND.get());
        }
        // Punto de muerte
        if (player.isDeadOrDying()) {
            if (!deathRecorded) {
                deathRecorded = true;
                String dimension = mc.level.dimension().location().toString();
                // (al volver a un mundo del que saliste muerto, esa muerte ya está apuntada, con su hora buena)
                MapStore.Marker last = MapStore.lastDeath();
                boolean known = !seenAlive && last != null && last.dimension().equals(dimension) && last.x() == player.getBlockX()
                        && last.y() == player.getBlockY() && last.z() == player.getBlockZ();
                if (!known) {
                    MapStore.addMarker(new MapStore.Marker("death", dimension, player.getBlockX(), player.getBlockY(), player.getBlockZ(), "",
                            System.currentTimeMillis()));
                }
            }
        } else {
            deathRecorded = false;
            seenAlive = true;
            DeathMarks.tick(player);
        }
    }

    // (en creativo no hace falta llevarlo encima)
    public static boolean hasAtlas(LocalPlayer player) {
        return player.isCreative() || player.getInventory().contains(stack -> HandBook.isAtlas(stack));
    }
}
