package com.comfyghoster.comfyscompat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

// EL INFORME DE MOBS: /comfycompat mobs. Por cada bioma que genera el mundo: cuántos mobs puede tener (por categoría) antes y después del
// arreglo automático (AutoSpawns), qué se le añadió y de qué biomas se copió; y la lista de biomas que SIGUEN con pocos mobs de mods.
// Escribe <juego>/comfyscompat/mobs-<fecha>.txt (se genera solo al iniciar el mundo, con el de estructuras, si autoReport está activado)
public final class MobReport {
    private MobReport() {
    }

    static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("comfycompat").requires(s -> s.hasPermission(2))
                .then(Commands.literal("mobs").executes(MobReport::run)));
    }

    private static int run(CommandContext<CommandSourceStack> ctx) {
        List<Component> lines = new ArrayList<>();
        int n = generate(ctx.getSource().getServer(), lines);
        for (Component line : lines) {
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return n;
    }

    private static String cat(MobCategory c) {
        return switch (c) {
            case MONSTER -> "monstruos";
            case CREATURE -> "animales";
            case AMBIENT -> "ambiente";
            default -> c.getName();
        };
    }

    // Hace el informe; las líneas del resumen para el chat van a "out". Devuelve cuántos biomas recibieron mobs
    static int generate(MinecraftServer server, List<Component> out) {
        var registry = server.registryAccess().registryOrThrow(Registries.BIOME);
        StringBuilder sb = new StringBuilder();
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        int biomesChanged = 0;
        int entriesAdded = 0;
        Map<String, Integer> byMod = new TreeMap<>();
        List<String> stillEmpty = new ArrayList<>();
        StringBuilder detail = new StringBuilder();
        for (AutoSpawns.BiomeLog log : AutoSpawns.LOG.values()) {
            var holder = registry.getHolder(ResourceKey.create(Registries.BIOME, ResourceLocation.parse(log.id)));
            if (holder.isEmpty()) {
                continue;
            }
            Holder<Biome> h = holder.get();
            MobSpawnSettings now = h.value().getMobSettings();
            boolean land = BiomeMatch.kindOf(h) == BiomeMatch.Kind.LAND;
            if (!log.added.isEmpty()) {
                biomesChanged++;
                entriesAdded += log.added.size();
                for (AutoSpawns.Added a : log.added) {
                    byMod.merge(a.entity().substring(0, a.entity().indexOf(':')), 1, Integer::sum);
                }
            }
            int[] creaturesNow = AutoSpawns.stats(now.getMobs(MobCategory.CREATURE).unwrap(), MobCategory.CREATURE);
            int[] monstersNow = AutoSpawns.stats(now.getMobs(MobCategory.MONSTER).unwrap(), MobCategory.MONSTER);
            if (land && (creaturesNow[1] + monstersNow[1] <= 2)) {
                stillEmpty.add(log.id + "  (mobs de mods: " + monstersNow[1] + " monstruos, " + creaturesNow[1] + " animales · tipo: "
                        + (BiomeMatch.signature(List.of(h)).isEmpty() ? "sin etiquetas" : String.join(", ", BiomeMatch.signature(List.of(h))))
                        + (log.sources.isEmpty() ? " · sin biomas equivalentes)" : " · equivalentes: " + log.sources.size() + ")"));
            }
            if (log.added.isEmpty() && log.boosted.isEmpty()) {
                continue;
            }
            detail.append("\n· ").append(log.id).append("\n");
            for (MobCategory c : AutoSpawns.CATEGORIES) {
                int[] b = log.before.getOrDefault(c, new int[3]);
                int[] a = AutoSpawns.stats(now.getMobs(c).unwrap(), c);
                if (b[0] != a[0] || b[2] != a[2]) {
                    detail.append(String.format("    %-10s antes %2d mobs (%2d de mods, peso %4d) → ahora %2d mobs (%2d de mods, peso %4d)%n",
                            cat(c), b[0], b[1], b[2], a[0], a[1], a[2]));
                }
            }
            for (AutoSpawns.Added a : log.added) {
                detail.append(String.format("    + %-40s %-10s peso %3d, grupos de %d-%d (está en %d de %d equivalentes)%n", a.entity(),
                        cat(a.category()), a.weight(), a.min(), a.max(), a.sources(), a.ofSources()));
            }
            if (!log.boosted.isEmpty()) {
                detail.append("    × peso subido: ").append(String.join(", ", log.boosted)).append("\n");
            }
            if (!log.added.isEmpty()) {
                List<String> src = log.sources.size() > 10 ? new ArrayList<>(log.sources.subList(0, 10)) : log.sources;
                detail.append("    copiado de: ").append(String.join(", ", src)).append(log.sources.size() > 10 ? " …" : "").append("\n");
            }
        }

        sb.append("=============================================================\n");
        sb.append(" COMFY'S COMPAT · INFORME DE MOBS POR BIOMA\n");
        sb.append("=============================================================\n");
        sb.append("Fecha: ").append(stamp).append("\n");
        sb.append("Biomas revisados (los que genera este mundo): ").append(AutoSpawns.LOG.size()).append("\n");
        sb.append("Arreglo automático de mobs: ").append(Config.AUTO_SPAWNS.get() ? "ACTIVADO" : "apagado").append(" (máx. ")
                .append(Config.MAX_ADDED_PER_CATEGORY.get()).append(" mobs nuevos por categoría; peso añadido ≤ ")
                .append(Config.MAX_ADDED_WEIGHT_RATIO.get()).append("× el que ya había; solo mobs de mods: ")
                .append(Config.ONLY_MODDED_MOBS.get() ? "sí" : "no").append(")\n");
        sb.append("Multiplicadores de peso: ").append(Config.SPAWN_WEIGHT_BOOSTS.get().isEmpty() ? "(ninguno)" : String.join(", ",
                Config.SPAWN_WEIGHT_BOOSTS.get())).append("\n\n");
        sb.append("CÓMO LEERLO: el 'peso' de un mob es cuántas papeletas tiene en el sorteo de qué mob aparece (los zombis tienen 95-100).\n");
        sb.append("Añadir mobs NO sube el número de mobs del mundo (eso lo fija el límite de Minecraft): solo cambia CUÁLES salen.\n");
        sb.append("Los animales salen sobre todo al generarse chunks NUEVOS: en zonas ya exploradas casi no cambiará nada.\n\n");
        sb.append("== RESUMEN ==\n");
        sb.append("Biomas que recibieron mobs: ").append(biomesChanged).append(" · entradas añadidas: ").append(entriesAdded).append("\n");
        for (var e : byMod.entrySet()) {
            sb.append(String.format("  %-28s %4d entradas%n", e.getKey(), e.getValue()));
        }
        sb.append("\n== BIOMAS DE TIERRA QUE SIGUEN CON POCOS MOBS DE MODS (0-2 entre monstruos y animales) ==\n");
        if (stillEmpty.isEmpty()) {
            sb.append("(ninguno)\n");
        }
        stillEmpty.sort(String::compareTo);
        for (String s : stillEmpty) {
            sb.append("· ").append(s).append("\n");
        }
        sb.append("\n== DETALLE POR BIOMA (solo los que cambiaron) ==");
        sb.append(detail.length() == 0 ? "\n(ninguno)\n" : detail);

        Path file;
        try {
            Path dir = FMLPaths.GAMEDIR.get().resolve("comfyscompat");
            Files.createDirectories(dir);
            file = dir.resolve("mobs-" + stamp + ".txt");
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            out.add(Component.literal("Comfy's Compat: no se pudo escribir el informe de mobs: " + e.getMessage()).withStyle(ChatFormatting.RED));
            return biomesChanged;
        }
        out.add(Component.literal("Comfy's Compat · mobs: ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(biomesChanged + " biomas con mobs nuevos · " + entriesAdded + " entradas añadidas · ")
                        .withStyle(ChatFormatting.WHITE))
                .append(Component.literal(stillEmpty.size() + " biomas aún con pocos mobs de mods").withStyle(ChatFormatting.GOLD)));
        String path = file.toAbsolutePath().toString();
        MutableComponent link = Component.literal("[Abrir el informe de mobs]").withStyle(s -> s.withColor(ChatFormatting.YELLOW)
                .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/comfycompat-abrir mobs"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(path))));
        MutableComponent copy = Component.literal(" [Copiar ruta]").withStyle(s -> s.withColor(ChatFormatting.GRAY)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, path)));
        out.add(link.append(copy));
        ComfysCompat.LOGGER.info("Comfy's Compat: informe de mobs en {} ({} biomas con mobs nuevos, {} entradas)", path, biomesChanged,
                entriesAdded);
        return biomesChanged;
    }
}
