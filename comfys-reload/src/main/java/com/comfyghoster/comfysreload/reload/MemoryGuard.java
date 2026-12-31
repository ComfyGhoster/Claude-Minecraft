package com.comfyghoster.comfysreload.reload;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;

import com.comfyghoster.comfysreload.ComfysReload;
import com.comfyghoster.comfysreload.Config;
import com.sun.management.GarbageCollectionNotificationInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// LA GUARDIA DE MEMORIA. Una recarga completa necesita varios GB de memoria LIBRE (tiene lo viejo y lo nuevo a la vez). Dentro de una
// partida con muchos mods casi toda la memoria ya está ocupada por el mundo, así que la recarga se queda sin memoria y el juego se
// cierra (OutOfMemoryError). Aquí, ANTES de empezar una recarga completa desde la pantalla de paquetes, se mira si cabe:
//  - "Ocupada de verdad" = el heap justo después de la última recolección de basura (GC): lo que queda cuando Java ya tiró lo que
//    no sirve. Lo avisa Java en cada GC (notificaciones), sin coste.
//  - "Lo que necesita una recarga completa" = se APRENDE midiendo cada recarga completa que termina bien (la del arranque, F3+T...):
//    lo más alto que llegó lo ocupado de verdad, menos lo que había al empezar. Se guarda en config/comfysreload-memoria.txt.
//    Si aún no se ha medido ninguna, se supone el 45 % de la memoria máxima.
// Si no cabe, NO se recarga (el juego no se cierra): se avisa, y como Minecraft ya guardó la lista de paquetes nueva en options.txt,
// el cambio se aplica solo al volver a abrir el juego, o al salir al menú principal si entonces ya cabe.
public final class MemoryGuard {
    private static final long MB = 1024L * 1024L;
    private static final double DEFAULT_NEED_FRACTION = 0.45;
    private static final double MARGIN_FRACTION = 0.05;
    private static final String FILE = "comfysreload-memoria.txt";

    // (las pruebas de desarrollo lo suben para probar el aviso sin quedarse sin memoria de verdad)
    public static volatile long testNeedBytes = -1;

    private static final Set<String> HEAP_POOLS = new HashSet<>();
    private static volatile long lastAfterGc = -1;
    private static volatile boolean watching;
    private static volatile long watchBase;
    private static volatile long watchMax;
    private static volatile long learnedNeed = -1;

    // Un cambio de paquetes que se dejó para después
    private static boolean pending;
    private static boolean pendingAtTitleTold;
    private static int titleTicks;

    private MemoryGuard() {
    }

    public static void init() {
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP) {
                HEAP_POOLS.add(pool.getName());
            }
        }
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (gc instanceof NotificationEmitter emitter) {
                emitter.addNotificationListener((notification, handback) -> {
                    if (GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(notification.getType())) {
                        onGc(GarbageCollectionNotificationInfo.from((CompositeData) notification.getUserData()));
                    }
                }, null, null);
            }
        }
        learnedNeed = load();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void onGc(GarbageCollectionNotificationInfo info) {
        long used = 0;
        for (Map.Entry<String, MemoryUsage> entry : info.getGcInfo().getMemoryUsageAfterGc().entrySet()) {
            if (HEAP_POOLS.contains(entry.getKey())) {
                used += entry.getValue().getUsed();
            }
        }
        if (used <= 0) {
            return;
        }
        lastAfterGc = used;
        if (watching && used > watchMax) {
            watchMax = used;
        }
    }

    // Lo ocupado de verdad ahora (si aún no hubo ningún GC, lo usado sin más, que es más)
    static long live() {
        long value = lastAfterGc;
        return value > 0 ? value : MemoryProbe.used();
    }

    static long need() {
        if (testNeedBytes > 0) {
            return testNeedBytes;
        }
        long max = Runtime.getRuntime().maxMemory();
        long learned = learnedNeed;
        return learned > 0 ? learned : (long) (max * DEFAULT_NEED_FRACTION);
    }

    static boolean fits() {
        long max = Runtime.getRuntime().maxMemory();
        return live() + need() + (long) (max * MARGIN_FRACTION) <= max;
    }

    // ---------------------------------------------------------------- Aprender: cada recarga completa del cliente (parche en createReload)

    public static void watch(ReloadInstance instance) {
        if (instance == null || watching) {
            return;
        }
        // (una recarga completa aplica la lista de paquetes actual: lo pendiente queda hecho)
        pending = false;
        watching = true;
        watchBase = live();
        watchMax = watchBase;
        instance.done().whenComplete((ignored, error) -> {
            watching = false;
            long needed = watchMax - watchBase;
            if (error != null || needed <= 0) {
                return;
            }
            // (como mucho el 60 % del máximo: el "ocupado tras el GC" durante la recarga incluye algo de basura aún sin recoger)
            long capped = Math.min(needed, (long) (Runtime.getRuntime().maxMemory() * 0.60));
            learnedNeed = capped;
            save(capped);
            ComfysReload.LOGGER.info("[Comfy's Reload] A full reload needed about {} MB of free memory (from {} MB to {} MB in use)", capped / MB,
                    watchBase / MB, watchMax / MB);
        });
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }

    private static long load() {
        try {
            Path path = file();
            if (Files.exists(path)) {
                for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) {
                        return Long.parseLong(line) * MB;
                    }
                }
            }
        } catch (Exception e) {
            ComfysReload.LOGGER.warn("[Comfy's Reload] Could not read {}: {}", FILE, e.toString());
        }
        return -1;
    }

    private static void save(long bytes) {
        try {
            Files.writeString(file(), "# Comfy's Reload: memoria libre (MB) que necesitó la última recarga completa. Se mide sola.\n"
                    + (bytes / MB) + "\n", StandardCharsets.UTF_8);
        } catch (Exception e) {
            ComfysReload.LOGGER.warn("[Comfy's Reload] Could not write {}: {}", FILE, e.toString());
        }
    }

    // ---------------------------------------------------------------- Decidir antes de una recarga completa

    // true = NO hagas la recarga ahora (ya se avisó al jugador y queda pendiente)
    static boolean postpone(Minecraft mc, NeedsFull reason) {
        if (!Config.memoryGuard() || fits()) {
            return false;
        }
        long max = Runtime.getRuntime().maxMemory();
        long free = Math.max(0, max - live());
        long need = need();
        pending = true;
        pendingAtTitleTold = false;
        titleTicks = 0;
        ComfysReload.LOGGER.warn("[Comfy's Reload] Full reload POSTPONED: about {} MB free (in use {} of {} MB) but it needs about {} MB; reason: {}",
                free / MB, live() / MB, max / MB, need / MB, reason.getMessage());
        // (en el tic siguiente: la pantalla de paquetes aún se está cerrando y pondría encima la pantalla de antes)
        mc.tell(() -> {
            Screen back = mc.screen;
            boolean inWorld = mc.level != null;
            Component message = Component.translatable("comfysreload.guard.message", reason.reason(), free / MB, need / MB)
                    .append(" ")
                    .append(Component.translatable(inWorld ? "comfysreload.guard.later_world" : "comfysreload.guard.later_title"));
            mc.setScreen(new MemoryWarningScreen(message, () -> {
                mc.setScreen(back);
                ReloadNotice.show(mc, Component.translatable(inWorld ? "comfysreload.notice.postponed_world"
                        : "comfysreload.notice.postponed_title"));
            }, () -> {
                mc.setScreen(back);
                ComfysReload.LOGGER.warn("[Comfy's Reload] The player chose to reload anyway");
                pending = false;
                mc.reloadResourcePacks();
            }));
        });
        return true;
    }

    // En el menú principal (el mundo ya cerrado: mucha memoria libre), si hay un cambio pendiente y ahora cabe, se aplica
    private static void tick() {
        if (!pending) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null || !(mc.screen instanceof TitleScreen) || mc.getOverlay() != null) {
            titleTicks = 0;
            return;
        }
        // (unos segundos para que Java recoja lo que dejó el mundo)
        if (++titleTicks < 60 || titleTicks % 40 != 0) {
            return;
        }
        if (fits()) {
            pending = false;
            ComfysReload.LOGGER.info("[Comfy's Reload] Applying the postponed pack change now (main menu, {} MB in use)", live() / MB);
            mc.reloadResourcePacks();
        } else if (!pendingAtTitleTold) {
            pendingAtTitleTold = true;
            ComfysReload.LOGGER.info("[Comfy's Reload] Still not enough memory in the main menu ({} MB in use, needs about {} MB): applies on restart",
                    live() / MB, need() / MB);
            ReloadNotice.show(mc, Component.translatable("comfysreload.notice.postponed_title"));
        }
    }
}
