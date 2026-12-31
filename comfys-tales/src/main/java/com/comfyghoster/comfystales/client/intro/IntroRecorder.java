package com.comfyghoster.comfystales.client.intro;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.client.PanoramaBackdrop;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// GRABAR TU PROPIA INTRO desde tu mundo, con tus shaders y tus construcciones (como el panorama del menú).
// Se marca un camino de cámara con puntos y el juego lo recorre volando, guardando cada fotograma como una imagen. Al acabar,
// saca también el panorama del menú en el último punto, así que la intro termina justo donde empieza el fondo del menú.
// Comandos (todos empiezan por /comfystales intro):
//   punto            añade un punto donde estás, mirando hacia donde miras (el primero, por ejemplo, dentro de una cueva;
//                    el último, el sitio y la dirección del menú)
//   deshacer         quita el último punto          borrar   quita todos         lista   dice cuántos hay
//   probar [seg]     recorre el camino sin grabar, para verlo (por defecto 8 segundos)
//   grabar [seg]     graba la intro (por defecto 8 segundos, a 30 fotogramas por segundo)
//   quitar           borra la intro grabada (vuelve la de serie)
// Los puntos se guardan en <juego>/comfystales/intro/path.txt; la intro, en <juego>/comfystales/intro/frames.
// Mientras graba, el juego va más lento de lo normal (guarda cada fotograma): es normal, la intro se verá a velocidad normal.
public final class IntroRecorder {
    private static final int FPS = 30;
    private static final int WIDTH = 1280;
    private static final int HEIGHT = 720;
    private static final int PANORAMA_SIZE = 1024;
    // El campo de visión vertical de la intro: el mismo que el del panorama del menú (85°), para que el paso al menú no se note
    private static final double INTRO_FOV = 85.0;

    private record Point(double x, double y, double z, float yaw, float pitch) {
    }

    private enum Phase { IDLE, PREVIEW, SETTLE, RECORD, PANORAMA }

    private static final List<Point> points = new ArrayList<>();
    private static boolean loaded;

    private static Phase phase = Phase.IDLE;
    private static ArmorStand camera;
    private static int frame;
    private static int total;
    private static int wait;
    private static int face;
    private static long previewStart;
    private static float previewSeconds;
    private static boolean oldHideGui;
    private static CameraType oldCamera;
    private static Path tempFrames;
    private static Path tempPanorama;
    private static ThreadPoolExecutor writer;
    private static final AtomicInteger failures = new AtomicInteger();
    private static List<Point> path = List.of();

    private IntroRecorder() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("comfystales")
                .then(Commands.literal("intro")
                        .then(Commands.literal("punto").executes(c -> addPoint()))
                        .then(Commands.literal("deshacer").executes(c -> undo()))
                        .then(Commands.literal("borrar").executes(c -> clear()))
                        .then(Commands.literal("lista").executes(c -> list()))
                        .then(Commands.literal("probar")
                                .executes(c -> preview(8))
                                .then(Commands.argument("segundos", IntegerArgumentType.integer(2, 60))
                                        .executes(c -> preview(IntegerArgumentType.getInteger(c, "segundos")))))
                        .then(Commands.literal("grabar")
                                .executes(c -> record(8))
                                .then(Commands.argument("segundos", IntegerArgumentType.integer(2, 60))
                                        .executes(c -> record(IntegerArgumentType.getInteger(c, "segundos")))))
                        .then(Commands.literal("quitar").executes(c -> remove()))));
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Los puntos del camino

    private static Path pathFile() {
        return IntroFrames.dir().resolve("path.txt");
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        points.clear();
        Path file = pathFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                String[] parts = line.trim().split("\\s+");
                if (parts.length == 5) {
                    points.add(new Point(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                            Float.parseFloat(parts[3]), Float.parseFloat(parts[4])));
                }
            }
        } catch (IOException | RuntimeException e) {
            ComfysTales.LOGGER.warn("Could not read the intro path {}", file, e);
        }
    }

    private static void save() {
        try {
            Files.createDirectories(pathFile().getParent());
            List<String> lines = new ArrayList<>();
            for (Point p : points) {
                lines.add(String.format(Locale.ROOT, "%.3f %.3f %.3f %.2f %.2f", p.x(), p.y(), p.z(), p.yaw(), p.pitch()));
            }
            Files.write(pathFile(), lines);
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not save the intro path", e);
        }
    }

    private static int addPoint() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || phase != Phase.IDLE) {
            return 0;
        }
        load();
        Vec3 eye = mc.player.getEyePosition();
        points.add(new Point(eye.x, eye.y, eye.z, mc.player.getYRot(), mc.player.getXRot()));
        save();
        say(points.size() < 2 ? "point_first" : "point_added", points.size());
        return 1;
    }

    private static int undo() {
        load();
        if (!points.isEmpty()) {
            points.remove(points.size() - 1);
            save();
        }
        say("points_left", points.size());
        return 1;
    }

    private static int clear() {
        load();
        points.clear();
        save();
        say("path_cleared");
        return 1;
    }

    private static int list() {
        load();
        say(Files.isRegularFile(IntroFrames.dir().resolve("intro.properties")) ? "list_recorded" : "list_not_recorded", points.size());
        return 1;
    }

    // Para la prueba de desarrollo (DevMenuTest): poner el camino sin comandos, grabar y saber si ha acabado
    public static void devSetPoints(List<double[]> list) {
        loaded = true;
        points.clear();
        for (double[] p : list) {
            points.add(new Point(p[0], p[1], p[2], (float) p[3], (float) p[4]));
        }
    }

    public static void devRecord(int seconds) {
        record(seconds);
    }

    public static boolean idle() {
        return phase == Phase.IDLE;
    }

    private static int remove() {
        if (phase != Phase.IDLE) {
            return 0;
        }
        deleteTree(IntroFrames.dir().resolve("frames"));
        try {
            Files.deleteIfExists(IntroFrames.dir().resolve("intro.properties"));
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not delete the intro", e);
        }
        say("removed");
        return 1;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Probar y grabar

    private static boolean ready() {
        Minecraft mc = Minecraft.getInstance();
        load();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        if (phase != Phase.IDLE) {
            say("busy");
            return false;
        }
        if (points.size() < 2) {
            say("need_points");
            return false;
        }
        return true;
    }

    private static int preview(int seconds) {
        if (!ready()) {
            return 0;
        }
        begin();
        previewSeconds = seconds;
        previewStart = System.currentTimeMillis();
        phase = Phase.PREVIEW;
        return 1;
    }

    private static int record(int seconds) {
        if (!ready()) {
            return 0;
        }
        Path dir = IntroFrames.dir();
        try {
            tempFrames = dir.resolve("frames-grabando");
            tempPanorama = dir.resolve("panorama-grabando");
            deleteTree(tempFrames);
            deleteTree(tempPanorama);
            Files.createDirectories(tempFrames);
            Files.createDirectories(tempPanorama);
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not create the intro folder", e);
            say("folder_failed");
            return 0;
        }
        begin();
        total = seconds * FPS;
        frame = 0;
        wait = 0;
        failures.set(0);
        writer = new ThreadPoolExecutor(2, 2, 10L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), runnable -> {
            Thread thread = new Thread(runnable, "Comfy's Tales intro recorder");
            thread.setDaemon(true);
            return thread;
        });
        phase = Phase.SETTLE;
        ComfysTales.LOGGER.info("Recording the intro: {} frames along {} points", total, path.size());
        return 1;
    }

    private static void begin() {
        Minecraft mc = Minecraft.getInstance();
        // El camino con el giro continuo (sin saltos de 360°) y el último punto mirando al horizonte, como el panorama del menú
        List<Point> list = new ArrayList<>();
        float lastYaw = Float.NaN;
        for (int i = 0; i < points.size(); i++) {
            Point p = points.get(i);
            float yaw = p.yaw();
            if (!Float.isNaN(lastYaw)) {
                while (yaw - lastYaw > 180.0f) {
                    yaw -= 360.0f;
                }
                while (yaw - lastYaw < -180.0f) {
                    yaw += 360.0f;
                }
            }
            lastYaw = yaw;
            list.add(new Point(p.x(), p.y(), p.z(), yaw, i == points.size() - 1 ? 0.0f : p.pitch()));
        }
        path = list;
        oldHideGui = mc.options.hideGui;
        oldCamera = mc.options.getCameraType();
        mc.options.hideGui = true;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        camera = new ArmorStand(mc.level, list.get(0).x(), list.get(0).y(), list.get(0).z());
        camera.setInvisible(true);
        mc.setCameraEntity(camera);
        if (mc.screen != null) {
            mc.setScreen(null);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // En cada fotograma

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onFrame(RenderFrameEvent.Pre event) {
        if (phase == Phase.IDLE || camera == null) {
            return;
        }
        switch (phase) {
            case PREVIEW -> {
                float t = (System.currentTimeMillis() - previewStart) / 1000.0f / previewSeconds;
                if (t >= 1.0f) {
                    finish("preview_done", Math.round(previewSeconds));
                    return;
                }
                place(sample(t));
            }
            case SETTLE -> place(sample(0.0f));
            case RECORD -> place(sample(frame / (float) (total - 1)));
            case PANORAMA -> {
                Point last = path.get(path.size() - 1);
                float yaw = switch (face) {
                    case 1 -> last.yaw() + 90.0f;
                    case 2 -> last.yaw() + 180.0f;
                    case 3 -> last.yaw() - 90.0f;
                    default -> last.yaw();
                };
                float pitch = face == 4 ? -90.0f : face == 5 ? 90.0f : 0.0f;
                place(new Point(last.x(), last.y(), last.z(), yaw, pitch));
            }
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onFramePost(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        switch (phase) {
            case SETTLE -> {
                // Esperar a que el terreno esté dibujado y los shaders se asienten antes del primer fotograma
                wait++;
                if ((wait > 40 && mc.levelRenderer.hasRenderedAllSections()) || wait > 300) {
                    phase = Phase.RECORD;
                    wait = 0;
                }
            }
            case RECORD -> {
                // Con una pantalla abierta (la pausa al perder el foco...), se espera: saldría en la intro
                if (mc.screen != null) {
                    wait = 0;
                    return;
                }
                // Si el que guarda las imágenes va con retraso, o falta terreno por dibujar, se repite este fotograma
                if (writer.getQueue().size() > 10 || (!mc.levelRenderer.hasRenderedAllSections() && wait < 2)) {
                    wait++;
                    return;
                }
                wait = 0;
                captureFrame(mc, frame);
                frame++;
                if (frame % (FPS * 2) == 0) {
                    ComfysTales.LOGGER.info("Intro: {}/{} frames", frame, total);
                }
                if (frame >= total) {
                    phase = Phase.PANORAMA;
                    face = 0;
                    wait = 0;
                }
            }
            case PANORAMA -> {
                if (mc.screen != null) {
                    wait = 0;
                    return;
                }
                wait++;
                if (wait < 8) {
                    return;
                }
                wait = 0;
                captureFace(mc, face);
                face++;
                if (face >= 6) {
                    complete();
                }
            }
            default -> {
            }
        }
    }

    // La intro se ve con el mismo campo de visión que el panorama del menú; las caras del panorama, a 90° (son un cubo)
    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (phase != Phase.IDLE && camera != null) {
            event.setFOV(phase == Phase.PANORAMA ? 90.0 : INTRO_FOV);
        }
    }

    // Tu personaje no sale en la intro (la cámara vuela sola)
    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        if (phase != Phase.IDLE && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (phase != Phase.IDLE && (mc.player == null || mc.level == null)) {
            abort("interrupted");
        }
    }

    // El camino suave (Catmull-Rom) por los puntos, recorrido a velocidad constante según la distancia, que arranca y frena
    // con suavidad (al final casi parado, como el panorama del menú)
    private static Point sample(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        float k = 0.85f;
        float s = (float) ((1.0f - k) * t + k * (t - Math.sin(2.0 * Math.PI * t) / (2.0 * Math.PI)));
        int n = path.size();
        double[] cumulative = new double[n];
        for (int i = 1; i < n; i++) {
            Point a = path.get(i - 1);
            Point b = path.get(i);
            double d = Math.sqrt(sq(b.x() - a.x()) + sq(b.y() - a.y()) + sq(b.z() - a.z()));
            // Si dos puntos están en el mismo sitio (solo cambia la mirada), que cuente igual un poco
            cumulative[i] = cumulative[i - 1] + Math.max(d, 1.5);
        }
        double target = s * cumulative[n - 1];
        int seg = 0;
        while (seg < n - 2 && cumulative[seg + 1] < target) {
            seg++;
        }
        double length = cumulative[seg + 1] - cumulative[seg];
        float u = (float) Mth.clamp((target - cumulative[seg]) / length, 0.0, 1.0);
        Point p0 = path.get(Math.max(0, seg - 1));
        Point p1 = path.get(seg);
        Point p2 = path.get(seg + 1);
        Point p3 = path.get(Math.min(n - 1, seg + 2));
        return new Point(cr(p0.x(), p1.x(), p2.x(), p3.x(), u), cr(p0.y(), p1.y(), p2.y(), p3.y(), u), cr(p0.z(), p1.z(), p2.z(), p3.z(), u),
                (float) cr(p0.yaw(), p1.yaw(), p2.yaw(), p3.yaw(), u), (float) cr(p0.pitch(), p1.pitch(), p2.pitch(), p3.pitch(), u));
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double cr(double a, double b, double c, double d, float u) {
        double u2 = u * u;
        double u3 = u2 * u;
        return 0.5 * ((2.0 * b) + (-a + c) * u + (2.0 * a - 5.0 * b + 4.0 * c - d) * u2 + (-a + 3.0 * b - 3.0 * c + d) * u3);
    }

    private static void place(Point p) {
        double y = p.y() - camera.getEyeHeight();
        camera.setPos(p.x(), y, p.z());
        camera.xo = camera.xOld = p.x();
        camera.yo = camera.yOld = y;
        camera.zo = camera.zOld = p.z();
        camera.setYRot(p.yaw());
        camera.yRotO = p.yaw();
        camera.setYHeadRot(p.yaw());
        camera.yHeadRotO = p.yaw();
        camera.setYBodyRot(p.yaw());
        camera.yBodyRotO = p.yaw();
        camera.setXRot(p.pitch());
        camera.xRotO = p.pitch();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Guardar las imágenes

    private static void captureFrame(Minecraft mc, int index) {
        NativeImage screen = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        NativeImage scaled = new NativeImage(WIDTH, HEIGHT, false);
        try {
            // Recorta la pantalla a 16:9 (el centro) y la reduce a 1280 x 720
            int sw = screen.getWidth();
            int sh = screen.getHeight();
            int cw = sw;
            int ch = Math.round(sw * 9.0f / 16.0f);
            if (ch > sh) {
                ch = sh;
                cw = Math.round(sh * 16.0f / 9.0f);
            }
            screen.resizeSubRectTo((sw - cw) / 2, (sh - ch) / 2, cw, ch, scaled);
        } finally {
            screen.close();
        }
        Path file = IntroFrames.frame(tempFrames, index);
        writer.execute(() -> {
            try {
                writeJpg(scaled, file);
            } catch (IOException | RuntimeException e) {
                failures.incrementAndGet();
                ComfysTales.LOGGER.warn("Could not save intro frame {}", index, e);
            } finally {
                scaled.close();
            }
        });
    }

    private static void captureFace(Minecraft mc, int index) {
        try (NativeImage screen = Screenshot.takeScreenshot(mc.getMainRenderTarget());
                NativeImage square = new NativeImage(PANORAMA_SIZE, PANORAMA_SIZE, false)) {
            int side = Math.min(screen.getWidth(), screen.getHeight());
            screen.resizeSubRectTo((screen.getWidth() - side) / 2, (screen.getHeight() - side) / 2, side, side, square);
            square.writeToFile(tempPanorama.resolve("panorama_" + index + ".png"));
        } catch (IOException | RuntimeException e) {
            failures.incrementAndGet();
            ComfysTales.LOGGER.warn("Could not save panorama face {}", index, e);
        }
    }

    // JPG con la librería de imágenes que ya trae Minecraft (stb): mucho más pequeño que PNG (unos 150 KB por fotograma)
    private static void writeJpg(NativeImage image, Path file) throws IOException {
        int w = image.getWidth();
        int h = image.getHeight();
        ByteBuffer rgb = MemoryUtil.memAlloc(w * h * 3);
        ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
        try {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    rgb.put((byte) (abgr & 255)).put((byte) ((abgr >> 8) & 255)).put((byte) ((abgr >> 16) & 255));
                }
            }
            rgb.flip();
            try (STBIWriteCallback callback = STBIWriteCallback.create((context, data, size) -> {
                ByteBuffer chunk = STBIWriteCallback.getData(data, size);
                byte[] bytes = new byte[size];
                chunk.get(bytes);
                out.write(bytes, 0, size);
            })) {
                if (STBImageWrite.stbi_write_jpg_to_func(callback, 0L, w, h, 3, rgb, 92) == 0) {
                    throw new IOException("stb could not encode the JPG");
                }
            }
        } finally {
            MemoryUtil.memFree(rgb);
        }
        Files.write(file, out.toByteArray());
    }

    // Todo guardado: se cambia la intro vieja por la nueva y el panorama del menú por el del último punto
    private static void complete() {
        int recorded = total;
        restore();
        writer.shutdown();
        boolean allWritten = false;
        try {
            allWritten = writer.awaitTermination(60L, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (failures.get() > 0 || !allWritten) {
            say("incomplete");
            deleteTree(tempFrames);
            deleteTree(tempPanorama);
            return;
        }
        Path dir = IntroFrames.dir();
        try {
            Path frames = dir.resolve("frames");
            // (la vieja solo se borra cuando la nueva ya está en su sitio)
            Path old = dir.resolve("frames-anterior");
            deleteTree(old);
            if (Files.isDirectory(frames)) {
                Files.move(frames, old);
            }
            try {
                Files.move(tempFrames, frames);
            } catch (IOException e) {
                if (Files.isDirectory(old)) {
                    Files.move(old, frames);
                }
                throw e;
            }
            deleteTree(old);
            Properties props = new Properties();
            props.setProperty("frames", Integer.toString(recorded));
            props.setProperty("fps", Integer.toString(FPS));
            props.setProperty("width", Integer.toString(WIDTH));
            props.setProperty("height", Integer.toString(HEIGHT));
            try (Writer w = Files.newBufferedWriter(dir.resolve("intro.properties"))) {
                props.store(w, "Comfy's Tales recorded intro");
            }
            // El panorama del menú: el de antes se guarda aparte (por si te gustaba más) y se pone el nuevo, mirando hacia donde
            // acaba la intro
            Path panoramas = Minecraft.getInstance().gameDirectory.toPath().resolve("comfystales").resolve("panoramas");
            Path menu = panoramas.resolve("menu");
            if (Files.isDirectory(menu)) {
                String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss"));
                Files.move(menu, panoramas.resolve("menu-anterior-" + stamp));
            }
            Files.createDirectories(panoramas);
            Files.move(tempPanorama, menu);
            Files.writeString(menu.resolve("view.txt"), "yaw=0\n");
            PanoramaBackdrop.reloadMenu();
            say("recorded", recorded, recorded / FPS);
            ComfysTales.LOGGER.info("Intro recorded: {} frames", recorded);
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not finish saving the intro", e);
            say("save_failed");
        }
    }

    private static void abort(String message) {
        restore();
        if (writer != null) {
            // (las que quedan en la cola se guardan y se sueltan solas; con shutdownNow, sus imágenes se quedaban en la memoria)
            writer.shutdown();
            try {
                writer.awaitTermination(5L, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        deleteTree(tempFrames);
        deleteTree(tempPanorama);
        ComfysTales.LOGGER.info("Intro recording: {}", message);
        say(message);
    }

    private static void finish(String message, Object... args) {
        restore();
        say(message, args);
    }

    private static void restore() {
        Minecraft mc = Minecraft.getInstance();
        phase = Phase.IDLE;
        mc.options.hideGui = oldHideGui;
        if (oldCamera != null) {
            mc.options.setCameraType(oldCamera);
        }
        if (mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        camera = null;
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    ComfysTales.LOGGER.warn("Could not delete {}", p, e);
                }
            });
        } catch (IOException e) {
            ComfysTales.LOGGER.warn("Could not delete {}", dir, e);
        }
    }

    // Un mensaje en el chat (textos: command.comfystales.intro.<key>)
    private static void say(String key, Object... args) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("command.comfystales.intro." + key, args), false);
        }
    }
}
