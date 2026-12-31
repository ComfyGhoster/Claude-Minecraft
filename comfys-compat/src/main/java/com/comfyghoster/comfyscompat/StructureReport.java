package com.comfyghoster.comfyscompat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

// EL DIAGNÓSTICO DE ESTRUCTURAS: /comfycompat estructuras (o "structures"). Con el mundo cargado, revisa todas las estructuras:
//  - en qué biomas pueden salir y cuántos de esos biomas genera DE VERDAD este mundo (en cualquier dimensión)
//  - en qué grupo (structure set) van y cada cuántos chunks (separación)
//  - y las clasifica: IMPOSIBLE (ninguno de sus biomas existe aquí), MUY RARA (1-2 biomas, o una separación enorme) u OK
// Escribe un informe en <juego>/comfyscompat/estructuras-<fecha>.txt y enseña un resumen en el chat
public final class StructureReport {
    // A partir de cuántos chunks de separación se considera "muy rara"
    private static final int HUGE_SPACING = 80;

    private StructureReport() {
    }

    static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        for (String word : new String[] { "estructuras", "structures" }) {
            d.register(Commands.literal("comfycompat").requires(s -> s.hasPermission(2))
                    .then(Commands.literal(word).executes(StructureReport::run)));
        }
    }

    private enum Status {
        IMPOSIBLE, MUY_RARA, OK
    }

    private record Row(String id, String mod, Status status, int possible, int total, String biomeSpec, String placement, String set,
            List<String> added, String reason) {
    }

    private static int run(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<Component> lines = new ArrayList<>();
        int n = generate(source.getServer(), lines);
        for (Component line : lines) {
            source.sendSuccess(() -> line, false);
        }
        return n;
    }

    // AL INICIAR EL MUNDO se genera solo el informe (opción autoReport) y su resumen se le enseña en el chat al primer jugador que
    // entra con permisos (o al dueño de la partida en un jugador). Así no hace falta escribir el comando
    private static List<Component> pendingSummary;

    static void onServerStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        if (!Config.AUTO_REPORT.get()) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        generate(event.getServer(), lines);
        // (y el de mobs: qué añadió el arreglo automático de apariciones)
        MobReport.generate(event.getServer(), lines);
        pendingSummary = lines;
    }

    static void onPlayerLoggedIn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (pendingSummary == null || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) {
            return;
        }
        MinecraftServer server = player.getServer();
        if (server == null || !(player.hasPermissions(2) || server.isSingleplayerOwner(player.getGameProfile()))) {
            return;
        }
        for (Component line : pendingSummary) {
            player.sendSystemMessage(line);
        }
        pendingSummary = null;
    }

    // Hace el informe; las líneas del resumen para el chat van a "out". Devuelve el número de estructuras
    static int generate(MinecraftServer server, List<Component> out) {
        // Los biomas posibles, de los mundos ya creados (aquí la fuente de biomas ya está completa, también con TerraBlender)
        Map<Holder<Biome>, BiomeMatch.Dim> possible = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            BiomeMatch.Dim dim = switch (level.dimension().location().toString()) {
                case "minecraft:overworld" -> BiomeMatch.Dim.OVERWORLD;
                case "minecraft:the_nether" -> BiomeMatch.Dim.NETHER;
                case "minecraft:the_end" -> BiomeMatch.Dim.END;
                default -> BiomeMatch.Dim.OTHER;
            };
            for (Holder<Biome> b : level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
                possible.putIfAbsent(b, dim);
            }
        }
        Registry<Biome> biomeRegistry = server.registryAccess().registryOrThrow(Registries.BIOME);
        BiomeMatch match = new BiomeMatch(biomeRegistry, possible);

        // En qué grupo va cada estructura y su separación
        Map<String, String> setOf = new HashMap<>();
        Map<String, String> placementOf = new HashMap<>();
        Map<String, Integer> spacingOf = new HashMap<>();
        Registry<StructureSet> sets = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        for (var entry : sets.entrySet()) {
            StructurePlacement placement = entry.getValue().placement();
            String desc;
            int spacing = 0;
            if (placement instanceof RandomSpreadStructurePlacement random) {
                spacing = random.spacing();
                desc = "cada " + random.spacing() + " chunks (mínimo " + random.separation() + ")";
            } else if (placement instanceof ConcentricRingsStructurePlacement rings) {
                desc = "anillos alrededor del origen (" + rings.count() + ")";
            } else {
                desc = placement.getClass().getSimpleName();
            }
            for (StructureSet.StructureSelectionEntry s : entry.getValue().structures()) {
                String sid = s.structure().unwrapKey().map(k -> k.location().toString()).orElse("?");
                setOf.put(sid, entry.getKey().location().toString());
                placementOf.put(sid, desc);
                spacingOf.put(sid, spacing);
            }
        }

        List<Row> rows = new ArrayList<>();
        Registry<Structure> structures = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var entry : structures.entrySet()) {
            String id = entry.getKey().location().toString();
            Structure structure = entry.getValue();
            List<Holder<Biome>> own = new ArrayList<>();
            structure.biomes().forEach(own::add);
            String spec = structure.biomes().unwrapKey().map(t -> "#" + t.location()).orElse(own.size() + " biomas en lista");
            int now = match.countPossible(own);
            List<String> added = AutoBiomes.ADDED.getOrDefault(id, List.of());
            Status status;
            String reason;
            int spacing = spacingOf.getOrDefault(id, 0);
            if (!setOf.containsKey(id)) {
                status = Status.MUY_RARA;
                reason = "no está en ningún grupo de generación (solo sale si otra estructura o un comando la crea)";
            } else if (now == 0) {
                status = Status.IMPOSIBLE;
                reason = "ninguno de sus biomas existe en este mundo";
            } else if (now <= 2) {
                status = Status.MUY_RARA;
                reason = "solo puede salir en " + now + " bioma(s)";
            } else if (spacing >= HUGE_SPACING) {
                status = Status.MUY_RARA;
                reason = "separación enorme (" + spacing + " chunks)";
            } else {
                status = Status.OK;
                reason = "";
            }
            rows.add(new Row(id, entry.getKey().location().getNamespace(), status, now, own.size(), spec,
                    placementOf.getOrDefault(id, "-"), setOf.getOrDefault(id, "-"), added, reason));
        }
        rows.sort((a, b) -> a.id.compareTo(b.id));

        Path file;
        try {
            file = write(rows, match);
        } catch (IOException e) {
            out.add(Component.literal("Comfy's Compat: no se pudo escribir el informe: " + e.getMessage()).withStyle(ChatFormatting.RED));
            return 0;
        }
        long impossible = rows.stream().filter(r -> r.status == Status.IMPOSIBLE).count();
        long rare = rows.stream().filter(r -> r.status == Status.MUY_RARA).count();
        long fixed = AutoBiomes.ADDED.size();
        out.add(Component.literal("Comfy's Compat · estructuras: ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal(rows.size() + " en total · ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(impossible + " imposibles").withStyle(ChatFormatting.RED))
                .append(Component.literal(" · ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal(rare + " muy raras").withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" · " + fixed + " ampliadas por el arreglo automático").withStyle(ChatFormatting.AQUA)));
        String path = file.toAbsolutePath().toString();
        MutableComponent link = Component.literal("[Abrir el informe]").withStyle(s -> s.withColor(ChatFormatting.YELLOW).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/comfycompat-abrir"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(path))));
        MutableComponent copy = Component.literal(" [Copiar ruta]").withStyle(s -> s.withColor(ChatFormatting.GRAY)
                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, path)));
        out.add(link.append(copy));
        return rows.size();
    }

    private static Path write(List<Row> rows, BiomeMatch match) throws IOException {
        Path dir = FMLPaths.GAMEDIR.get().resolve("comfyscompat");
        Files.createDirectories(dir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path file = dir.resolve("estructuras-" + stamp + ".txt");
        StringBuilder sb = new StringBuilder();
        sb.append("=============================================================\n");
        sb.append(" COMFY'S COMPAT · INFORME DE ESTRUCTURAS\n");
        sb.append("=============================================================\n");
        sb.append("Fecha: ").append(stamp).append("\n");
        sb.append("Biomas que este mundo puede generar: ").append(match.possible().size()).append("\n");
        sb.append("Arreglo automático de biomas: ").append(Config.AUTO_BIOME_COMPAT.get() ? "ACTIVADO" : "apagado")
                .append(" (amplía las estructuras con menos de ").append(Config.MIN_POSSIBLE_BIOMES.get()).append(" biomas posibles)\n\n");
        sb.append("CÓMO LEERLO: cada estructura dice en qué biomas puede salir. Si ninguno de esos biomas existe en tu mundo (porque un mod\n");
        sb.append("de biomas los ha sustituido), la estructura es IMPOSIBLE. MUY RARA = solo 1-2 biomas, o una separación enorme.\n");
        sb.append("Los números (x/y) son: biomas que tu mundo puede generar / biomas que pide la estructura.\n\n");

        // Resumen por mod
        Map<String, int[]> byMod = new TreeMap<>();
        for (Row r : rows) {
            int[] c = byMod.computeIfAbsent(r.mod, k -> new int[4]);
            c[r.status.ordinal()]++;
            c[3]++;
        }
        sb.append("== RESUMEN POR MOD ==\n");
        sb.append(String.format("%-32s %6s %10s %10s %6s%n", "Mod", "Total", "Imposible", "Muy rara", "OK"));
        for (var e : byMod.entrySet()) {
            int[] c = e.getValue();
            sb.append(String.format("%-32s %6d %10d %10d %6d%n", e.getKey(), c[3], c[0], c[1], c[2]));
        }

        // Lo que hizo el arreglo automático
        sb.append("\n== AMPLIADAS POR EL ARREGLO AUTOMÁTICO (en este arranque) ==\n");
        if (AutoBiomes.ADDED.isEmpty()) {
            sb.append("(ninguna)\n");
        }
        for (var e : AutoBiomes.ADDED.entrySet()) {
            sb.append("· ").append(e.getKey()).append(" (tenía ").append(AutoBiomes.POSSIBLE_BEFORE.getOrDefault(e.getKey(), 0))
                    .append(" biomas posibles) + ").append(e.getValue().size()).append(": ").append(String.join(", ", e.getValue())).append("\n");
        }

        for (Status st : new Status[] { Status.IMPOSIBLE, Status.MUY_RARA }) {
            sb.append("\n== ").append(st == Status.IMPOSIBLE ? "IMPOSIBLES" : "MUY RARAS").append(" ==\n");
            boolean any = false;
            for (Row r : rows) {
                if (r.status != st) {
                    continue;
                }
                any = true;
                sb.append("· ").append(r.id).append("  (").append(r.possible).append("/").append(r.total).append(")  ").append(r.reason)
                        .append("\n");
                sb.append("    pide: ").append(r.biomeSpec).append(" · grupo: ").append(r.set).append(" · ").append(r.placement).append("\n");
                // Sugerencia: los biomas equivalentes que sí existen
                List<Holder<Biome>> own = new ArrayList<>();
                var key = net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE, net.minecraft.resources.ResourceLocation.parse(r.id));
                var holder = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().registryAccess()
                        .registryOrThrow(Registries.STRUCTURE).getHolder(key);
                if (holder.isPresent()) {
                    holder.get().value().biomes().forEach(own::add);
                }
                if (!own.isEmpty()) {
                    List<String> sig = BiomeMatch.signature(own);
                    List<Holder<Biome>> eq = match.equivalents(own, false);
                    sb.append("    tipo de bioma: ").append(sig.isEmpty() ? "(sin etiquetas: por clima)" : String.join(", ", sig)).append("\n");
                    if (!eq.isEmpty()) {
                        List<String> names = new ArrayList<>();
                        for (int i = 0; i < eq.size() && i < 12; i++) {
                            names.add(BiomeMatch.name(eq.get(i)));
                        }
                        sb.append("    biomas equivalentes que sí hay: ").append(String.join(", ", names)).append(eq.size() > 12 ? " …" : "")
                                .append("\n");
                    }
                }
                if (!r.added.isEmpty()) {
                    sb.append("    (el arreglo automático ya le añadió ").append(r.added.size()).append(" biomas)\n");
                }
            }
            if (!any) {
                sb.append("(ninguna)\n");
            }
        }

        sb.append("\n== TODAS ==\n");
        for (Row r : rows) {
            sb.append(String.format("%-10s %-55s %4d/%-4d %s%n", r.status == Status.OK ? "OK" : r.status == Status.IMPOSIBLE ? "IMPOSIBLE" : "MUY RARA",
                    r.id, r.possible, r.total, r.placement));
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        return file;
    }
}
