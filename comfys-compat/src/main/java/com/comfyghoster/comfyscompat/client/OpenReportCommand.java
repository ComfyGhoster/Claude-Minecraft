package com.comfyghoster.comfyscompat.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

import com.comfyghoster.comfyscompat.ComfysCompat;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

// /comfycompat-abrir (solo en el cliente): abre el último informe de estructuras con el programa de textos del PC; con "mobs" detrás,
// el último informe de mobs. Es lo que hacen los enlaces [Abrir el informe] del chat (el servidor no puede abrir archivos en tu PC: lo
// hace tu propio juego)
@EventBusSubscriber(modid = ComfysCompat.MODID, value = Dist.CLIENT)
public final class OpenReportCommand {
    private OpenReportCommand() {
    }

    @SubscribeEvent
    static void onRegister(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("comfycompat-abrir").executes(ctx -> open(ctx, "estructuras-"))
                .then(Commands.literal("mobs").executes(ctx -> open(ctx, "mobs-"))));
    }

    private static int open(CommandContext<CommandSourceStack> ctx, String prefix) {
        Path dir = FMLPaths.GAMEDIR.get().resolve("comfyscompat");
        Optional<Path> last = Optional.empty();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                last = files.filter(p -> p.getFileName().toString().startsWith(prefix))
                        .max(Comparator.comparing(p -> p.getFileName().toString()));
            } catch (IOException ignored) {
                // (sin carpeta legible: se avisa abajo)
            }
        }
        if (last.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal("Comfy's Compat: aún no hay ningún informe (usa /comfycompat estructuras o mobs)"));
            return 0;
        }
        Util.getPlatform().openFile(last.get().toFile());
        return 1;
    }
}
