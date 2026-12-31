package com.comfyghoster.comfysreload.reload;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

import com.comfyghoster.comfysreload.ComfysReload;
import com.comfyghoster.comfysreload.Config;
import com.comfyghoster.comfysreload.mixin.ReloadableResourceManagerAccessor;
import com.comfyghoster.comfysreload.mixin.TextureManagerAccessor;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.PreloadedTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.language.LanguageMetadataSection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceFilterSection;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;

// LA RECARGA PARCIAL. Cuando cambia la lista de paquetes de recursos, Minecraft lo rehace TODO (texturas, modelos, sonidos, idiomas,
// sombreadores...) teniendo en memoria lo viejo y lo nuevo a la vez: con cientos de mods tarda minutos y puede quedarse sin memoria.
// Aquí primero se mira QUÉ cambia de verdad:
//  1. Los paquetes añadidos, quitados o que cambiaron de orden son los únicos que pueden cambiar algo. Se listan sus archivos y, para
//     cada uno, se mira qué paquete "gana" (el de más arriba) antes y después: si gana el mismo, ese archivo no cambia.
//  2. Si solo cambian texturas .png (y sus .mcmeta) → CAMINO RÁPIDO: se cambia la lista de paquetes del gestor de recursos SIN avisar
//     a nadie, y se cambian solo esas texturas en su sitio (TextureSwap para las de los atlas; las sueltas se vuelven a cargar).
//     Si cambian idiomas o sonidos, se recarga solo esa parte.
//  3. Cualquier otra cosa (modelos, estados de bloque, sombreadores, fuentes, archivos de Continuity/ETF/EMF/OptiFine, texturas de
//     otro tamaño o animación, texturas nuevas...) → la recarga completa normal de Minecraft, sin tocar nada.
// Si algo falla por el camino se registra y se hace la recarga completa (que lo rehace todo: el juego nunca se queda a medias)
public final class PartialReload {
    private PartialReload() {
    }

    public static CompletableFuture<Void> onPackListChanged(Minecraft mc, Supplier<CompletableFuture<Void>> full) {
        if (!Config.enabled()) {
            return full.get();
        }
        MemoryProbe probe = MemoryProbe.start();
        long start = System.nanoTime();
        if (!mc.isSameThread() || mc.getOverlay() instanceof LoadingOverlay) {
            return runFull(mc, full, new NeedsFull("comfysreload.full.busy", "-"), probe, start, false);
        }
        Plan plan = new Plan(mc);
        try {
            plan.build();
            plan.prepareTextures();
        } catch (NeedsFull e) {
            plan.discard();
            return runFull(mc, full, e, probe, start, true);
        } catch (Throwable e) {
            ComfysReload.LOGGER.error("[Comfy's Reload] Error preparing the partial reload, doing a full reload", e);
            plan.discard();
            return runFull(mc, full, new NeedsFull("comfysreload.full.error", e.toString()), probe, start, true);
        }
        // A partir de aquí ya se cambia el juego. Si algo falla, la recarga completa lo rehace todo desde la lista de paquetes nueva
        CompletableFuture<Void> listeners;
        try {
            listeners = plan.apply();
        } catch (Throwable e) {
            ComfysReload.LOGGER.error("[Comfy's Reload] Error applying the partial reload, doing a full reload", e);
            return runFull(mc, full, new NeedsFull("comfysreload.full.error", e.toString()), probe, start, false);
        }
        return listeners.handle((ignored, error) -> {
            if (error != null) {
                ComfysReload.LOGGER.error("[Comfy's Reload] Error reloading languages/sounds, doing a full reload", error);
                mc.execute(() -> runFull(mc, full, new NeedsFull("comfysreload.full.error", error.toString()), probe, start, false));
                return null;
            }
            long ms = (System.nanoTime() - start) / 1_000_000L;
            ComfysReload.LOGGER.info("[Comfy's Reload] FAST reload: {} textures ({} atlas sprites, {} loose textures, {} not loaded yet){}{} in {} ms; {}",
                    plan.swaps.size() + plan.loose.size(), plan.swaps.size(), plan.loose.size(), plan.unused, plan.lang ? " + languages" : "",
                    plan.sounds ? " + sounds" : "", ms, probe.report());
            Component message;
            if (plan.textureFiles.isEmpty() && !plan.lang && !plan.sounds) {
                message = Component.translatable("comfysreload.notice.nothing", ms);
            } else {
                message = Component.translatable("comfysreload.notice.fast", plan.textureFiles.size(), ms);
                if (plan.lang || plan.sounds) {
                    message = message.copy().append(" ").append(Component.translatable(plan.lang && plan.sounds ? "comfysreload.notice.lang_sounds"
                            : plan.lang ? "comfysreload.notice.lang" : "comfysreload.notice.sounds"));
                }
            }
            ReloadNotice.show(mc, message);
            return null;
        });
    }

    private static CompletableFuture<Void> runFull(Minecraft mc, Supplier<CompletableFuture<Void>> full, NeedsFull reason, MemoryProbe probe,
            long start, boolean guard) {
        ComfysReload.LOGGER.info("[Comfy's Reload] FULL reload needed: {}", reason.getMessage());
        // ¿Cabe en la memoria? Si no, no se hace (el juego se cerraría): se avisa y se aplica al reiniciar o en el menú principal.
        // (no si la recarga rápida ya cambió algo a medias: entonces la completa es obligatoria para no dejar el juego a medias)
        if (guard && MemoryGuard.postpone(mc, reason)) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> future = full.get();
        future.whenComplete((ignored, error) -> {
            long ms = (System.nanoTime() - start) / 1_000_000L;
            ComfysReload.LOGGER.info("[Comfy's Reload] Full reload finished in {} ms; {}", ms, probe.report());
            mc.execute(() -> ReloadNotice.show(mc, Component.translatable("comfysreload.notice.full", reason.reason())));
        });
        return future;
    }

    // Todo lo que hace falta para una recarga parcial: se calcula entero ANTES de tocar nada (build + prepareTextures)
    private static final class Plan {
        private final Minecraft mc;
        private ReloadableResourceManager rrm;
        private List<PackResources> oldPacks = List.of();
        private List<PackResources> opened = List.of();
        private final Set<PackResources> reused = Collections.newSetFromMap(new IdentityHashMap<>());
        private MultiPackResourceManager newManager;
        private boolean applied;
        final Set<ResourceLocation> textureFiles = new LinkedHashSet<>();
        private final List<PendingSprite> pendingSprites = new ArrayList<>();
        final List<TextureSwap> swaps = new ArrayList<>();
        final List<ResourceLocation> loose = new ArrayList<>();
        int unused;
        boolean lang;
        boolean sounds;

        private record PendingSprite(AtlasIndex.Usage usage, ResourceLocation file) {
        }

        Plan(Minecraft mc) {
            this.mc = mc;
        }

        void build() throws Exception {
            if (!(mc.getResourceManager() instanceof ReloadableResourceManager manager)) {
                throw new NeedsFull("comfysreload.full.error", "resource manager");
            }
            rrm = manager;
            CloseableResourceManager oldManager = ((ReloadableResourceManagerAccessor) rrm).comfysreload$getResources();
            oldPacks = oldManager.listPacks().toList();

            // La lista nueva, como la abre Minecraft al recargar
            PackRepository repository = mc.getResourcePackRepository();
            repository.reload();
            opened = repository.openAllSelected();
            List<PackResources> newPacks = new ArrayList<>(opened);
            // Paquetes que otros mods meten "a mano" en cada recarga (no están en la lista de paquetes: p.ej. las traducciones de
            // Plasmo Voice): se conservan en su sitio, tal cual
            Set<String> known = new HashSet<>(repository.getAvailableIds());
            for (PackResources pack : opened) {
                known.add(pack.packId());
            }
            for (int i = 0; i < oldPacks.size(); i++) {
                PackResources pack = oldPacks.get(i);
                if (known.contains(pack.packId())) {
                    continue;
                }
                int insertAt = 0;
                for (int j = i - 1; j >= 0; j--) {
                    int index = indexOf(newPacks, oldPacks.get(j).packId());
                    if (index >= 0) {
                        insertAt = index + 1;
                        break;
                    }
                }
                newPacks.add(insertAt, pack);
                reused.add(pack);
            }

            // Qué paquetes cambian: añadidos, quitados y los que cambian de orden entre sí
            List<String> oldIds = oldPacks.stream().map(PackResources::packId).toList();
            List<String> newIds = newPacks.stream().map(PackResources::packId).toList();
            Set<String> oldSet = new HashSet<>(oldIds);
            Set<String> newSet = new HashSet<>(newIds);
            Set<String> changedIds = new LinkedHashSet<>();
            for (String id : newIds) {
                if (!oldSet.contains(id)) {
                    changedIds.add(id);
                }
            }
            List<String> removedIds = oldIds.stream().filter(id -> !newSet.contains(id)).toList();
            List<String> commonOld = oldIds.stream().filter(newSet::contains).toList();
            List<String> commonNew = newIds.stream().filter(oldSet::contains).toList();
            int first = -1;
            int last = -1;
            for (int k = 0; k < commonOld.size(); k++) {
                if (!commonOld.get(k).equals(commonNew.get(k))) {
                    if (first < 0) {
                        first = k;
                    }
                    last = k;
                }
            }
            if (first >= 0) {
                for (int k = first; k <= last; k++) {
                    changedIds.add(commonOld.get(k));
                    changedIds.add(commonNew.get(k));
                }
            }
            List<PackResources> affected = new ArrayList<>();
            for (String id : changedIds) {
                affected.add(newPacks.get(indexOf(newPacks, id)));
            }
            for (String id : removedIds) {
                affected.add(oldPacks.get(indexOf(oldPacks, id)));
            }
            ComfysReload.LOGGER.info("[Comfy's Reload] Pack list changed: added/moved [{}], removed [{}]", String.join(", ", changedIds),
                    String.join(", ", removedIds));

            newManager = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, newPacks);

            // Todos los archivos de esos paquetes
            Set<ResourceLocation> files = new LinkedHashSet<>();
            for (PackResources pack : affected) {
                if (pack.getMetadataSection(ResourceFilterSection.TYPE) != null) {
                    throw new NeedsFull("comfysreload.full.filter", pack.packId());
                }
                if (pack.getMetadataSection(LanguageMetadataSection.TYPE) != null) {
                    lang = true;
                }
                if (!PackFiles.list(pack, files::add)) {
                    throw new NeedsFull("comfysreload.full.unknown_pack", pack.packId() + " (" + pack.getClass().getSimpleName() + ")");
                }
            }
            for (ResourceLocation file : files) {
                classify(oldManager, file);
            }
            if (!textureFiles.isEmpty()) {
                planTextures(oldManager);
            }
        }

        private void classify(ResourceManager oldManager, ResourceLocation file) throws NeedsFull {
            String path = file.getPath();
            if (path.startsWith("textures/") && path.endsWith(".png")) {
                if (winnerChanged(oldManager, file)) {
                    textureFiles.add(file);
                }
            } else if (path.startsWith("textures/") && path.endsWith(".png.mcmeta")) {
                if (winnerChanged(oldManager, file)) {
                    textureFiles.add(file.withPath(path.substring(0, path.length() - ".mcmeta".length())));
                }
            } else if (path.startsWith("lang/")) {
                // (los idiomas se combinan entre paquetes: aunque gane otro, este también aporta)
                lang = true;
            } else if (path.equals("sounds.json")) {
                sounds = true;
            } else if (path.startsWith("sounds/")) {
                if (winnerChanged(oldManager, file)) {
                    sounds = true;
                }
            } else if (winnerChanged(oldManager, file)) {
                throw new NeedsFull("comfysreload.full.file", file);
            } else if (!topOnly(path)) {
                // Tapado por otro paquete, pero hay archivos que se COMBINAN entre paquetes (estados de bloque, atlas, fuentes...):
                // por si acaso, recarga completa
                throw new NeedsFull("comfysreload.full.file", file);
            }
        }

        // Archivos que Minecraft y los mods leen solo del paquete de más arriba (si está tapado, no cuenta)
        private static boolean topOnly(String path) {
            if (path.endsWith(".png") || path.endsWith(".ogg") || path.endsWith(".properties") || path.endsWith(".jem") || path.endsWith(".jpm")
                    || path.endsWith(".fsh") || path.endsWith(".vsh") || path.endsWith(".glsl") || path.endsWith(".mcmeta") || path.endsWith(".txt")) {
                return true;
            }
            return path.startsWith("models/") || path.startsWith("texts/") || path.startsWith("particles/") || path.startsWith("shaders/");
        }

        private boolean winnerChanged(ResourceManager oldManager, ResourceLocation file) {
            String before = oldManager.getResource(file).map(Resource::sourcePackId).orElse(null);
            String after = newManager.getResource(file).map(Resource::sourcePackId).orElse(null);
            return !Objects.equals(before, after);
        }

        // Para cada textura que cambia: dónde se usa
        private void planTextures(ResourceManager oldManager) throws Exception {
            TextureManager textureManager = mc.getTextureManager();
            Map<ResourceLocation, AbstractTexture> byPath = ((TextureManagerAccessor) textureManager).comfysreload$getByPath();
            AtlasIndex index = new AtlasIndex(newManager, byPath);
            for (ResourceLocation file : textureFiles) {
                String path = file.getPath();
                // Una textura nueva (p.ej. de un bloque que antes no tenía) o que desaparece cambia qué sprites hay: completa
                if (oldManager.getResource(file).isEmpty() || newManager.getResource(file).isEmpty()) {
                    throw new NeedsFull("comfysreload.full.new_texture", file);
                }
                // Texturas que el juego lee una vez y guarda a su manera: colores de la hierba/hojas y letras
                if (path.startsWith("textures/colormap/") || path.startsWith("textures/font/")) {
                    throw new NeedsFull("comfysreload.full.special_texture", file);
                }
                if (index.usedByGenerator(file)) {
                    throw new NeedsFull("comfysreload.full.generated", file);
                }
                List<AtlasIndex.Usage> usages = index.usages(file);
                if (usages.isEmpty() && index.coveredByAtlas(file)) {
                    throw new NeedsFull("comfysreload.full.sprite_missing", file);
                }
                AbstractTexture registered = byPath.get(file);
                if (registered != null) {
                    if (registered.getClass() == SimpleTexture.class || registered.getClass() == PreloadedTexture.class) {
                        loose.add(file);
                    } else {
                        throw new NeedsFull("comfysreload.full.special_texture", file + " (" + registered.getClass().getSimpleName() + ")");
                    }
                }
                for (AtlasIndex.Usage usage : usages) {
                    pendingSprites.add(new PendingSprite(usage, file));
                }
                if (usages.isEmpty() && registered == null) {
                    // (aún no se ha usado: cuando haga falta se leerá ya del paquete nuevo)
                    unused++;
                }
            }
        }

        // Carga y comprueba las imágenes nuevas de los sprites, en paralelo (en otros hilos)
        void prepareTextures() throws NeedsFull {
            List<CompletableFuture<TextureSwap>> futures = new ArrayList<>();
            for (PendingSprite pending : pendingSprites) {
                Resource resource = newManager.getResource(pending.file()).orElseThrow();
                futures.add(CompletableFuture.supplyAsync(() -> {
                    try {
                        return TextureSwap.prepare(pending.usage().atlas(), pending.usage().sprite(), pending.file(), resource);
                    } catch (NeedsFull e) {
                        throw new CompletionException(e);
                    }
                }, Util.backgroundExecutor()));
            }
            Throwable failure = null;
            for (CompletableFuture<TextureSwap> future : futures) {
                try {
                    swaps.add(future.join());
                } catch (CompletionException e) {
                    if (failure == null) {
                        failure = e.getCause() != null ? e.getCause() : e;
                    }
                }
            }
            if (failure != null) {
                if (failure instanceof NeedsFull needsFull) {
                    throw needsFull;
                }
                throw new NeedsFull("comfysreload.full.error", failure.toString());
            }
        }

        // Aplica los cambios (hilo principal). Devuelve cuándo acaban los idiomas/sonidos (si hay)
        CompletableFuture<Void> apply() {
            applied = true;
            // 1. El gestor de recursos lee ya de la lista nueva (sin ejecutar ningún oyente de recarga)
            ((ReloadableResourceManagerAccessor) rrm).comfysreload$setResources(newManager);
            for (PackResources pack : oldPacks) {
                if (!reused.contains(pack)) {
                    try {
                        pack.close();
                    } catch (RuntimeException e) {
                        ComfysReload.LOGGER.warn("[Comfy's Reload] Could not close pack {}", pack.packId(), e);
                    }
                }
            }
            // 2. Los sprites de los atlas
            for (TextureSwap swap : swaps) {
                swap.apply();
            }
            // 3. Las texturas sueltas (se vuelven a leer en la misma textura de la gráfica: quien la tenga guardada sigue valiendo)
            TextureManager textureManager = mc.getTextureManager();
            Map<ResourceLocation, AbstractTexture> byPath = ((TextureManagerAccessor) textureManager).comfysreload$getByPath();
            for (ResourceLocation file : loose) {
                AbstractTexture texture = byPath.get(file);
                if (texture != null) {
                    texture.reset(textureManager, rrm, file, Util.backgroundExecutor());
                }
            }
            // 4. Idiomas y sonidos: solo esos oyentes de recarga
            List<PreparableReloadListener> listeners = new ArrayList<>();
            if (lang) {
                listeners.add(mc.getLanguageManager());
            }
            if (sounds) {
                listeners.add(mc.getSoundManager());
            }
            if (listeners.isEmpty()) {
                return CompletableFuture.completedFuture(null);
            }
            return SimpleReloadInstance.create(rrm, listeners, Util.backgroundExecutor(), mc, CompletableFuture.completedFuture(Unit.INSTANCE), false)
                    .done().thenApply(ignored -> null);
        }

        // No se usa la recarga parcial: se suelta todo lo que se abrió (los paquetes nuevos y las imágenes cargadas)
        void discard() {
            if (applied) {
                return;
            }
            for (TextureSwap swap : swaps) {
                swap.discard();
            }
            swaps.clear();
            for (PackResources pack : opened) {
                try {
                    pack.close();
                } catch (RuntimeException e) {
                    ComfysReload.LOGGER.warn("[Comfy's Reload] Could not close pack {}", pack.packId(), e);
                }
            }
        }

        private static int indexOf(List<PackResources> packs, String id) {
            for (int i = 0; i < packs.size(); i++) {
                if (packs.get(i).packId().equals(id)) {
                    return i;
                }
            }
            return -1;
        }
    }
}
