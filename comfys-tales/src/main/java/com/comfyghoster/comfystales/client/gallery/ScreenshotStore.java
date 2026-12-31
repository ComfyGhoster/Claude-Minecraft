package com.comfyghoster.comfystales.client.gallery;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

// LAS CAPTURAS de la galería: qué archivos hay y sus imágenes, gastando poca memoria.
// - Un solo hilo de fondo mira la carpeta, lee cada PNG y lo reduce (de una en una: nunca hay dos fotos enteras a la vez en la RAM)
// - En cada fotograma la pantalla dice cuáles quiere (want): solo las que se ven. Las que ya no se ven dejan de pedirse
// - En el hilo de dibujo (pump) las reducidas pasan a la gráfica, y su copia en la RAM se libera en ese momento
// - Se guardan como mucho MAX_THUMBS miniaturas (se tira la que lleva más tiempo sin verse) y las fotos grandes que diga keepBig
final class ScreenshotStore {
    // name = sin .png. date = cuándo se hizo o, en la papelera, cuándo se eliminó (time es lo mismo en milisegundos)
    record Shot(Path file, String name, String date, long time, long modified, long size) {
        // La misma foto, en otro archivo
        Shot at(Path to) {
            String name = to.getFileName().toString();
            return new Shot(to, name.substring(0, name.length() - 4), date, time, modified, size);
        }
    }

    record Key(Shot shot, boolean big) {
    }

    // Una foto ya en la gráfica. width, height = las medidas del archivo original. texture null = no se puede leer
    record Picture(ResourceLocation texture, int width, int height, int bytes, long bornAt) {
        boolean failed() {
            return texture == null;
        }
    }

    private record Ready(Key key, NativeImage image, int width, int height) {
    }

    // Las más nuevas primero
    private static final Comparator<Shot> ORDER = Comparator.comparingLong(Shot::time).thenComparing(Shot::name).reversed();
    private static final int MAX_THUMBS = 64;
    private static final int THUMB_SIZE = 400;
    private static final int BIG_SIZE = 2048;
    // Más grande que esto (unos 36 millones de píxeles, más que 8K) no se abre: se comería la memoria
    private static final long MAX_PIXELS = 36_000_000L;
    private static int counter;

    private final Path folder;
    // ¿Es la papelera? (folder es entonces la carpeta de la papelera)
    private final boolean bin;
    private final int bigSize;

    // Solo del hilo de dibujo
    private final Map<Key, Picture> pictures = new LinkedHashMap<>(64, 0.75f, true);
    private List<Shot> shots = List.of();
    private boolean listed;
    private int binCount;

    // Compartido con el hilo de fondo (siempre con synchronized)
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
    private final ArrayDeque<Ready> ready = new ArrayDeque<>();
    private final ArrayDeque<Runnable> results = new ArrayDeque<>();
    private final Set<Key> taken = new HashSet<>();
    private List<Key> wanted = List.of();
    private boolean listing;
    private boolean closed;

    // Solo del hilo de fondo
    private long folderTime = Long.MIN_VALUE;
    private List<Shot> lastList;
    private long binTime = Long.MIN_VALUE;

    ScreenshotStore(Path folder, boolean bin) {
        this.folder = folder;
        this.bin = bin;
        var window = Minecraft.getInstance().getWindow();
        this.bigSize = Math.min(BIG_SIZE, Math.max(640, Math.max(window.getWidth(), window.getHeight())));
        Thread thread = new Thread(this::work, "Comfy's Tales gallery");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 2);
        thread.start();
        refresh();
    }

    // ---- Lo que usa la pantalla (hilo de dibujo)

    List<Shot> shots() {
        return shots;
    }

    // false hasta que se ha mirado la carpeta por primera vez
    boolean listed() {
        return listed;
    }

    Picture get(Shot shot, boolean big) {
        return pictures.get(new Key(shot, big));
    }

    // Las que hacen falta ahora, por orden de prisa
    void want(List<Key> keys) {
        List<Key> missing = new ArrayList<>();
        for (Key key : keys) {
            // (get y no containsKey: así cuenta como usada y no se tira)
            if (pictures.get(key) == null) {
                missing.add(key);
            }
        }
        synchronized (this) {
            wanted = missing;
            if (!missing.isEmpty()) {
                notifyAll();
            }
        }
    }

    // Suelta las fotos grandes que no estén en esta lista
    void keepBig(Collection<Shot> keep) {
        for (Iterator<Map.Entry<Key, Picture>> it = pictures.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Key, Picture> entry = it.next();
            if (entry.getKey().big() && !keep.contains(entry.getKey().shot())) {
                release(entry.getValue());
                it.remove();
            }
        }
    }

    // Cada fotograma: lo que ha acabado el hilo de fondo
    void pump() {
        for (int i = 0; i < 3; i++) {
            Ready next;
            synchronized (this) {
                next = ready.poll();
            }
            if (next == null) {
                break;
            }
            Picture old = pictures.put(next.key(), upload(next));
            if (old != null) {
                release(old);
            }
            synchronized (this) {
                taken.remove(next.key());
                // (ya está: que el hilo no la lea otra vez antes de que la pantalla pida las siguientes)
                if (wanted.contains(next.key())) {
                    List<Key> rest = new ArrayList<>(wanted);
                    rest.remove(next.key());
                    wanted = rest;
                }
            }
            if (next.key().big()) {
                break;
            }
        }
        trim();
        while (true) {
            Runnable result;
            synchronized (this) {
                result = results.poll();
            }
            if (result == null) {
                return;
            }
            result.run();
        }
    }

    private void trim() {
        int thumbs = thumbCount();
        for (Iterator<Map.Entry<Key, Picture>> it = pictures.entrySet().iterator(); thumbs > MAX_THUMBS && it.hasNext();) {
            Map.Entry<Key, Picture> entry = it.next();
            if (!entry.getKey().big()) {
                release(entry.getValue());
                it.remove();
                thumbs--;
            }
        }
    }

    private static Picture upload(Ready next) {
        if (next.image() == null) {
            return new Picture(null, 0, 0, 0, Util.getMillis());
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "gallery/" + counter++);
        int bytes = next.image().getWidth() * next.image().getHeight() * 4;
        Minecraft.getInstance().getTextureManager().register(id, new PhotoTexture(next.image()));
        return new Picture(id, next.width(), next.height(), bytes, Util.getMillis());
    }

    private static void release(Picture picture) {
        if (picture.texture() != null) {
            Minecraft.getInstance().getTextureManager().release(picture.texture());
        }
    }

    // Vuelve a mirar la carpeta, por si hay capturas nuevas (si no ha cambiado, no hace nada)
    void refresh() {
        synchronized (this) {
            if (listing || closed) {
                return;
            }
            listing = true;
            jobs.add(this::list);
            notifyAll();
        }
    }

    // Un trabajo en el hilo de fondo (borrar, copiar) y qué hacer después en el de dibujo con su resultado
    void run(Job job, Consumer<Boolean> then) {
        synchronized (this) {
            jobs.add(() -> {
                boolean ok = false;
                try {
                    ok = job.run();
                } catch (Exception | LinkageError e) {
                    ComfysTales.LOGGER.warn("Gallery: the action could not be done", e);
                }
                boolean done = ok;
                synchronized (this) {
                    results.add(() -> then.accept(done));
                }
            });
            notifyAll();
        }
    }

    interface Job {
        boolean run() throws Exception;
    }

    // Un cambio en el disco: qué problema hubo (null = ninguno) y qué captura aparece en la lista (null = ninguna)
    record Change(String problem, Shot added) {
    }

    interface Edit {
        Change run() throws IOException;
    }

    // Hace un cambio en segundo plano y pone la lista al día sin volver a mirar la carpeta: quita "removed" y añade lo que diga el cambio.
    // Si es la misma foto con otro nombre, sus imágenes ya cargadas se quedan: solo cambian de dueño
    void edit(Shot removed, Edit edit, Consumer<Change> then) {
        synchronized (this) {
            jobs.add(() -> {
                Change change;
                try {
                    change = edit.run();
                } catch (IOException | RuntimeException e) {
                    ComfysTales.LOGGER.warn("Gallery: the change could not be done", e);
                    change = new Change("rename_locked", null);
                }
                if (change.problem() == null && lastList != null) {
                    lastList = swap(lastList, removed, change.added());
                }
                Change result = change;
                synchronized (this) {
                    results.add(() -> {
                        if (result.problem() == null) {
                            shots = swap(shots, removed, result.added());
                            for (boolean big : new boolean[] { false, true }) {
                                Picture picture = removed == null ? null : pictures.remove(new Key(removed, big));
                                if (picture != null && result.added() != null) {
                                    pictures.put(new Key(result.added(), big), picture);
                                } else if (picture != null) {
                                    release(picture);
                                }
                            }
                        }
                        then.accept(result);
                    });
                }
            });
            notifyAll();
        }
    }

    void rename(Shot shot, String name, Consumer<Change> then) {
        edit(shot, () -> new Change(ShotName.rename(shot.file(), name), shot.at(ShotName.target(shot.file(), name))), then);
    }

    // A la papelera. moved recibe dónde ha quedado (para poder deshacerlo)
    void dispose(Shot shot, Consumer<Path> moved, Consumer<Change> then) {
        edit(shot, () -> {
            ShotBin.Moved to = ShotBin.dispose(shot.file());
            moved.accept(to.file());
            return new Change(to.problem(), null);
        }, change -> {
            binCount += change.problem() == null ? 1 : 0;
            then.accept(change);
        });
    }

    // Deshacer: la que está en la papelera en "file" vuelve a esta lista
    void bringBack(Shot shot, Path file, Consumer<Change> then) {
        edit(null, () -> {
            ShotBin.Moved to = ShotBin.restore(file);
            return new Change(to.problem(), to.problem() == null ? shot.at(to.file()) : null);
        }, change -> {
            binCount -= change.problem() == null ? 1 : 0;
            then.accept(change);
        });
    }

    // Desde la papelera: restaurar. restored recibe con qué nombre ha vuelto
    void restore(Shot shot, Consumer<Path> restored, Consumer<Change> then) {
        edit(shot, () -> {
            ShotBin.Moved to = ShotBin.restore(shot.file());
            restored.accept(to.file());
            return new Change(to.problem(), null);
        }, then);
    }

    void destroy(Shot shot, Consumer<Change> then) {
        edit(shot, () -> new Change(ShotBin.destroy(shot.file()), null), then);
    }

    // Borra para siempre TODAS las que se están viendo en la papelera (no las que llegaran después de preguntar)
    void empty(Consumer<Boolean> then) {
        List<Shot> all = shots;
        run(() -> {
            boolean ok = true;
            for (Shot shot : all) {
                String problem = ShotBin.destroy(shot.file());
                ok &= problem == null || problem.equals("rename_gone");
            }
            folderTime = Long.MIN_VALUE;
            list();
            return ok;
        }, then);
    }

    private static List<Shot> swap(List<Shot> list, Shot removed, Shot added) {
        List<Shot> next = new ArrayList<>(list);
        next.remove(removed);
        if (added != null && !next.contains(added)) {
            next.add(added);
        }
        next.sort(ORDER);
        return List.copyOf(next);
    }

    // Cuántas hay en la papelera (solo lo sabe la galería normal)
    int binCount() {
        return binCount;
    }

    // Al cerrar la galería: se libera TODO. El hilo acaba lo que tenga a medias (un borrado, una copia) y termina
    void close() {
        synchronized (this) {
            closed = true;
            wanted = List.of();
            for (Ready r : ready) {
                if (r.image() != null) {
                    r.image().close();
                }
            }
            ready.clear();
            notifyAll();
        }
        pictures.values().forEach(ScreenshotStore::release);
        pictures.clear();
    }

    int thumbCount() {
        int n = 0;
        for (Key key : pictures.keySet()) {
            n += key.big() ? 0 : 1;
        }
        return n;
    }

    int bigCount() {
        return pictures.size() - thumbCount();
    }

    long textureBytes() {
        return pictures.values().stream().mapToLong(Picture::bytes).sum();
    }

    // ---- El hilo de fondo

    private void work() {
        while (true) {
            Runnable job;
            Key key = null;
            synchronized (this) {
                while ((job = jobs.poll()) == null && (key = nextWanted()) == null) {
                    if (closed) {
                        return;
                    }
                    try {
                        wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                if (key != null) {
                    taken.add(key);
                }
            }
            if (job != null) {
                job.run();
                continue;
            }
            Ready result = load(key);
            synchronized (this) {
                if (!closed) {
                    ready.add(result);
                } else if (result.image() != null) {
                    result.image().close();
                }
            }
        }
    }

    private Key nextWanted() {
        for (Key key : wanted) {
            if (!taken.contains(key)) {
                return key;
            }
        }
        return null;
    }

    // Lee una foto y la reduce. Si el archivo está roto (o ya no está), sin imagen: la pantalla enseña un aviso en su sitio
    private Ready load(Key key) {
        try {
            checkHeader(key.shot().file());
            NativeImage image = NativeImage.read(Files.newInputStream(key.shot().file()));
            int w = image.getWidth();
            int h = image.getHeight();
            int max = key.big() ? bigSize : THUMB_SIZE;
            float k = Math.min(1.0f, max / (float) Math.max(w, h));
            if (k == 1.0f) {
                return new Ready(key, image, w, h);
            }
            NativeImage small = null;
            try {
                small = new NativeImage(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), false);
                image.resizeSubRectTo(0, 0, w, h, small);
                return new Ready(key, small, w, h);
            } catch (RuntimeException | OutOfMemoryError e) {
                if (small != null) {
                    small.close();
                }
                throw e;
            } finally {
                image.close();
            }
        } catch (Exception | OutOfMemoryError e) {
            ComfysTales.LOGGER.warn("Gallery: {} cannot be shown ({})", key.shot().file().getFileName(), e.toString());
            return new Ready(key, null, 0, 0);
        }
    }

    // Las medidas van al principio del PNG: se miran antes de leerlo entero
    private static void checkHeader(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 64))) {
            if (in.readLong() != 0x89504E470D0A1A0AL) {
                throw new IOException("not a PNG");
            }
            in.readLong();
            long w = in.readInt();
            long h = in.readInt();
            if (w <= 0 || h <= 0 || w * h > MAX_PIXELS) {
                throw new IOException("size " + w + "x" + h);
            }
        }
    }

    private void countBin() {
        try {
            Path folder = ShotBin.of(this.folder);
            long time = Files.isDirectory(folder) ? Files.getLastModifiedTime(folder).toMillis() : 0L;
            if (bin || time == binTime) {
                return;
            }
            binTime = time;
            int count = ShotBin.count(folder);
            synchronized (this) {
                results.add(() -> binCount = count);
            }
        } catch (IOException e) {
            // (se mira otra vez dentro de un momento)
        }
    }

    private void list() {
        synchronized (this) {
            listing = false;
        }
        countBin();
        List<Shot> found = new ArrayList<>();
        try {
            if (Files.isDirectory(folder)) {
                long time = Files.getLastModifiedTime(folder).toMillis();
                // (si la más nueva es de hace un momento, quizá se estaba escribiendo todavía: se mira otra vez)
                boolean fresh = lastList != null && !lastList.isEmpty() && System.currentTimeMillis() - lastList.get(0).modified() < 10_000L;
                if (lastList != null && time == folderTime && !fresh) {
                    return;
                }
                folderTime = time;
                DateTimeFormatter format = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                        .withLocale(Locale.forLanguageTag(Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-')))
                        .withZone(ZoneId.systemDefault());
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder)) {
                    for (Path file : stream) {
                        String name = file.getFileName().toString();
                        if (!name.toLowerCase(Locale.ROOT).endsWith(".png")) {
                            continue;
                        }
                        try {
                            BasicFileAttributes data = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                            if (data.isRegularFile()) {
                                long modified = data.lastModifiedTime().toMillis();
                                long when = bin ? ShotBin.deletedAt(name, modified) : modified;
                                String shown = bin ? ShotBin.originalName(name) : name;
                                // (Java separa la hora con espacios especiales que la letra de Minecraft no tiene)
                                String date = format.format(Instant.ofEpochMilli(when)).replace('\u202F', ' ').replace('\u00A0', ' ');
                                found.add(new Shot(file, shown.substring(0, shown.length() - 4), date, when, modified, data.size()));
                            }
                        } catch (IOException e) {
                            // (borrada justo ahora)
                        }
                    }
                }
            }
        } catch (IOException | java.nio.file.DirectoryIteratorException e) {
            ComfysTales.LOGGER.warn("Gallery: the screenshots folder cannot be read", e);
        }
        found.sort(ORDER);
        if (found.equals(lastList)) {
            return;
        }
        lastList = List.copyOf(found);
        List<Shot> result = lastList;
        synchronized (this) {
            results.add(() -> {
                shots = result;
                listed = true;
                // Las imágenes de archivos que ya no están (o que han cambiado) se sueltan
                Set<Shot> alive = new HashSet<>(result);
                pictures.entrySet().removeIf(entry -> {
                    if (alive.contains(entry.getKey().shot())) {
                        return false;
                    }
                    release(entry.getValue());
                    return true;
                });
            });
        }
    }

    // La textura de una foto. Al subirla a la gráfica se libera la copia de la RAM (DynamicTexture la guardaría). Con filtro suave
    private static final class PhotoTexture extends AbstractTexture {
        PhotoTexture(NativeImage image) {
            TextureUtil.prepareImage(getId(), image.getWidth(), image.getHeight());
            image.upload(0, 0, 0, 0, 0, image.getWidth(), image.getHeight(), true, true, false, true);
        }

        @Override
        public void load(ResourceManager resourceManager) {
            // (ya está subida)
        }

        @Override
        public void close() {
            releaseId();
        }
    }
}
