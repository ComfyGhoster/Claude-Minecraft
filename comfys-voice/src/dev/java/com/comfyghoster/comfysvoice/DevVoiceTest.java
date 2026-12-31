package com.comfyghoster.comfysvoice;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA AUTOMÁTICA (solo en el Minecraft de pruebas, con el archivo run/comfysvoice-pausa.txt): mundo plano.
//  1) un clic de atacar normal (sin menús): debe enviar UN aviso de ataque (control)
//  2) se abre el menú de pausa y se hace clic en "Volver al juego": NO debe enviar ningún aviso (era el fallo)
// Los clics se simulan llamando al mismo método del ratón que usa Minecraft (MouseHandler.onPress), así pasan por los
// mismos eventos (Pre y Post) que un clic de verdad. Los resultados quedan en el log ("[DevVoiceTest]")
public final class DevVoiceTest {
    private static final String WORLD = "comfysvoice-pausa";
    private static int ticks = -1;
    private static int before;

    private DevVoiceTest() {
    }

    static void init() {
        NeoForge.EVENT_BUS.addListener(DevVoiceTest::onTick);
    }

    private static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysvoice-pausa.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = player.getUUID();
        switch (t) {
            case 5 -> onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.getInventory().clearContent();
                p.serverLevel().setDayTime(6000L);
                // Mirando al cielo: así el clic no apunta a un bloque (eso cuenta como picar, sin voz)
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, -60.0f);
            });
            case 40 -> {
                if (mc.screen != null) {
                    mc.setScreen(null);
                }
            }
            case 60 -> {
                before = ClientEvents.sentCount;
                press(mc, GLFW.GLFW_PRESS);
            }
            case 62 -> press(mc, GLFW.GLFW_RELEASE);
            case 70 -> ComfysVoice.LOGGER.info("[DevVoiceTest] CONTROL clic normal: avisos enviados = {} (debe ser 1)",
                    ClientEvents.sentCount - before);
            case 80 -> mc.setScreen(new PauseScreen(true));
            case 90 -> {
                before = ClientEvents.sentCount;
                AbstractWidget back = findButton(mc, Component.translatable("menu.returnToGame").getString());
                if (back == null) {
                    ComfysVoice.LOGGER.warn("[DevVoiceTest] No se encontró el botón Volver al juego");
                } else {
                    moveCursor(mc, back.getX() + back.getWidth() / 2.0, back.getY() + back.getHeight() / 2.0);
                    press(mc, GLFW.GLFW_PRESS);
                    ComfysVoice.LOGGER.info("[DevVoiceTest] clic en Volver al juego; pantalla ahora = {}", mc.screen);
                }
            }
            case 93 -> press(mc, GLFW.GLFW_RELEASE);
            case 110 -> ComfysVoice.LOGGER.info("[DevVoiceTest] PAUSA clic en Volver al juego: avisos enviados = {} (debe ser 0)",
                    ClientEvents.sentCount - before);
            case 115 -> {
                before = ClientEvents.sentCount;
                press(mc, GLFW.GLFW_PRESS);
            }
            case 117 -> press(mc, GLFW.GLFW_RELEASE);
            case 125 -> ComfysVoice.LOGGER.info("[DevVoiceTest] DESPUÉS clic normal tras volver: avisos enviados = {} (debe ser 1)",
                    ClientEvents.sentCount - before);
            default -> {
            }
        }
        if (t == 135 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    private static AbstractWidget findButton(Minecraft mc, String text) {
        if (mc.screen == null) {
            return null;
        }
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof AbstractWidget w && w.getMessage().getString().equals(text)) {
                return w;
            }
        }
        return null;
    }

    // Pone el cursor (en coordenadas de la interfaz) donde se quiere hacer clic
    private static void moveCursor(Minecraft mc, double guiX, double guiY) {
        double scale = mc.getWindow().getGuiScale();
        try {
            Field x = MouseHandler.class.getDeclaredField("xpos");
            Field y = MouseHandler.class.getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, guiX * scale);
            y.setDouble(mc.mouseHandler, guiY * scale);
        } catch (ReflectiveOperationException e) {
            ComfysVoice.LOGGER.warn("[DevVoiceTest] No se pudo mover el cursor", e);
        }
    }

    // Un clic izquierdo "de verdad": el mismo método que llama la ventana al pulsar el ratón
    private static void press(Minecraft mc, int action) {
        try {
            Method onPress = MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
            onPress.setAccessible(true);
            onPress.invoke(mc.mouseHandler, mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT, action, 0);
        } catch (ReflectiveOperationException e) {
            ComfysVoice.LOGGER.warn("[DevVoiceTest] No se pudo simular el clic", e);
        }
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        if (server == null) {
            return;
        }
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) {
                action.accept(player);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }
}
