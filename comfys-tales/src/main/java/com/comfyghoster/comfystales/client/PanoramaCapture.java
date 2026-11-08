package com.comfyghoster.comfystales.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

// El comando /comfystales panorama <menu|race>: saca con el propio Minecraft las 6 caras de un panorama desde donde estás
// mirando (las ve tal como lo ve tu juego: tus shaders, tu resource pack, tus construcciones) y las deja en
// <carpeta del juego>/comfystales/panoramas/<nombre>/panorama_0..5.png. Esas imágenes pasan a ser el fondo de la pantalla
// de ese nombre ("menu" = menú principal, "race" = elegir raza) la próxima vez que se abra. Para volver al fondo del mod,
// basta borrar esa carpeta.
public final class PanoramaCapture {
    private static final int SIZE = 1024;
    // Ticks que se espera tras sacar las caras para que Minecraft termine de guardarlas
    private static final int SAVE_WAIT_TICKS = 50;

    private static String pending;
    private static int wait;

    private PanoramaCapture() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("comfystales")
                .then(Commands.literal("panorama")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    builder.suggest("menu");
                                    builder.suggest("race");
                                    return builder.buildFuture();
                                })
                                .executes(context -> start(StringArgumentType.getString(context, "name"))))));
    }

    private static int start(String name) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!name.equals("menu") && !name.equals("race")) {
            say("Usa: /comfystales panorama menu  o  /comfystales panorama race");
            return 0;
        }
        if (minecraft.player == null) {
            return 0;
        }
        if (pending != null) {
            say("Ya se está sacando un panorama, espera un momento.");
            return 0;
        }
        pending = name;
        wait = SAVE_WAIT_TICKS;
        // Mira a tu alrededor: se sacan las 6 direcciones. Sin tocar nada hasta que termine
        say("Sacando el panorama '" + name + "'... no muevas la cámara.");
        minecraft.grabPanoramixScreenshot(minecraft.gameDirectory, SIZE, SIZE);
        return 1;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (pending == null || --wait > 0) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        // Minecraft deja las 6 caras sueltas en la carpeta screenshots (panorama_0.png ... panorama_5.png)
        Path from = new File(minecraft.gameDirectory, "screenshots").toPath();
        Path to = new File(minecraft.gameDirectory, "comfystales/panoramas/" + pending).toPath();
        String name = pending;
        pending = null;
        try {
            Files.createDirectories(to);
            int moved = 0;
            for (int i = 0; i < 6; i++) {
                Path file = from.resolve("panorama_" + i + ".png");
                if (Files.exists(file)) {
                    Files.move(file, to.resolve("panorama_" + i + ".png"), StandardCopyOption.REPLACE_EXISTING);
                    moved++;
                }
            }
            if (moved == 6) {
                say("Panorama '" + name + "' guardado. Se verá la próxima vez que abras esa pantalla.");
            } else {
                say("Solo se pudieron guardar " + moved + " de 6 imágenes del panorama.");
            }
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not save the panorama '{}'", name, e);
            say("No se pudo guardar el panorama (mira el registro).");
        }
    }

    private static void say(String text) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.player.displayClientMessage(Component.literal(text), false);
        }
    }
}
