package com.comfyghoster.comfystales.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.brigadier.arguments.StringArgumentType;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

// El comando /comfystales panorama <menu|race>: saca con el propio Minecraft las 6 caras de un panorama desde donde estás
// mirando (las ve tal como lo ve tu juego: tus shaders, tu resource pack, tus construcciones) y las deja en
// <carpeta del juego>/comfystales/panoramas/<nombre>/panorama_0..5.png. Esas imágenes pasan a ser el fondo de la pantalla
// de ese nombre ("menu" = menú principal) la próxima vez que se abra. Para volver al fondo del mod,
// basta borrar esa carpeta.
public final class PanoramaCapture {
    private static final int SIZE = 1024;
    // Ticks que se espera tras girar la cámara a cada cara, para que el juego (y los shaders, que mezclan fotogramas) la dibuje bien
    private static final int SETTLE_TICKS = 8;

    private static String pending;
    private static int face;
    private static int wait;
    private static float yaw;
    private static float pitch;
    private static boolean oldHideGui;
    private static int oldFov;
    private static net.minecraft.client.CameraType oldCamera;
    private static Path target;
    private static int saved;

    private PanoramaCapture() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("comfystales")
                .then(Commands.literal("panorama")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    builder.suggest("menu");
                                    return builder.buildFuture();
                                })
                                .executes(context -> start(StringArgumentType.getString(context, "name"))))));
    }

    static int start(String name) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!name.equals("menu")) {
            say("usage");
            return 0;
        }
        if (minecraft.player == null) {
            return 0;
        }
        if (pending != null) {
            say("busy");
            return 0;
        }
        pending = name;
        face = 0;
        saved = 0;
        wait = SETTLE_TICKS;
        yaw = minecraft.player.getYRot();
        pitch = minecraft.player.getXRot();
        oldHideGui = minecraft.options.hideGui;
        oldFov = minecraft.options.fov().get();
        oldCamera = minecraft.options.getCameraType();
        target = new File(minecraft.gameDirectory, "comfystales/panoramas/" + name).toPath();
        // Las capturas son de tu pantalla normal (con tus shaders): campo de visión de 90°, sin interfaz y en primera persona
        say("start", name);
        minecraft.options.hideGui = true;
        minecraft.options.fov().set(90);
        minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        aim(minecraft, 0);
        return 1;
    }

    // Las 6 direcciones, en el orden de Minecraft: delante, derecha, atrás, izquierda, arriba, abajo
    private static void aim(Minecraft minecraft, int index) {
        var player = minecraft.player;
        float y = switch (index) {
            case 1 -> (yaw + 90.0f) % 360.0f;
            case 2 -> (yaw + 180.0f) % 360.0f;
            case 3 -> (yaw - 90.0f) % 360.0f;
            default -> yaw;
        };
        float x = index == 4 ? -90.0f : index == 5 ? 90.0f : 0.0f;
        player.setYRot(y);
        player.yRotO = y;
        player.setXRot(x);
        player.xRotO = x;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (pending == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            finish(minecraft, "interrupted");
            return;
        }
        // Mantiene la cámara apuntando a la cara actual (por si se toca el ratón)
        aim(minecraft, face);
        // (con una pantalla abierta, se espera: saldría en la foto)
        if (minecraft.screen != null) {
            wait = SETTLE_TICKS;
            return;
        }
        if (--wait > 0) {
            return;
        }
        // La imagen que hay ahora en pantalla es la de esta cara: se recorta a cuadrado (el campo de visión de 90° es el de la
        // altura) y se guarda
        try (NativeImage screen = Screenshot.takeScreenshot(minecraft.getMainRenderTarget());
                NativeImage square = new NativeImage(SIZE, SIZE, false)) {
            int side = Math.min(screen.getWidth(), screen.getHeight());
            screen.resizeSubRectTo((screen.getWidth() - side) / 2, (screen.getHeight() - side) / 2, side, side, square);
            Files.createDirectories(target);
            square.writeToFile(target.resolve("panorama_" + face + ".png"));
            saved++;
        } catch (IOException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Could not save the panorama face {}", face, e);
        }
        face++;
        if (face >= 6) {
            finish(minecraft, saved == 6 ? "saved" : "partial", saved == 6 ? pending : saved);
            return;
        }
        aim(minecraft, face);
        wait = SETTLE_TICKS;
    }

    private static void finish(Minecraft minecraft, String message, Object... args) {
        String name = pending;
        pending = null;
        minecraft.options.hideGui = oldHideGui;
        minecraft.options.fov().set(oldFov);
        minecraft.options.setCameraType(oldCamera);
        if (minecraft.player != null) {
            minecraft.player.setYRot(yaw);
            minecraft.player.yRotO = yaw;
            minecraft.player.setXRot(pitch);
            minecraft.player.xRotO = pitch;
        }
        ComfysTales.LOGGER.info("Panorama '{}': {}", name, message);
        say(message, args);
        // El menú lo coge ya (si no, no se veía hasta reiniciar el juego)
        if ("menu".equals(name)) {
            PanoramaBackdrop.reloadMenu();
        }
    }

    // Un mensaje en el chat (textos: command.comfystales.panorama.<key>)
    private static void say(String key, Object... args) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.translatable("command.comfystales.panorama." + key, args), false);
        }
    }
}
