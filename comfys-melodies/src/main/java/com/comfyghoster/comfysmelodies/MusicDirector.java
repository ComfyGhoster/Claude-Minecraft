package com.comfyghoster.comfysmelodies;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

// El "director de orquesta": cada tick decide qué situación manda, qué canción toca, y cuándo hacer fundidos y silencios.
//
// Reglas:
// - Manda la primera situación (por prioridad) que tenga canciones. Si ninguna tiene, suena la música normal de Minecraft.
// - Mientras este mod tiene canciones para lo que pasa, la música de Minecraft se silencia (también durante las pausas).
// - Si la canción que suena sigue siendo válida tras un cambio (p. ej. vale de día y en cueva) no se corta.
// - Entrar en combate/jefe/asalto: fundido rápido. Al terminar: fundido lento + unos segundos de silencio.
// - Otros cambios (día->noche, entrar en cueva, cambiar de bioma): fundido cruzado tras unos segundos de estabilidad.
// - Al acabar una canción: en las situaciones "con pausas" (día, cueva...) silencio de 30-90 s; en el resto, la siguiente.
@EventBusSubscriber(modid = ComfysMelodies.MODID, value = Dist.CLIENT)
public final class MusicDirector {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final RandomSource RANDOM = RandomSource.create();
    // Cuántas canciones recientes se evitan al elegir la siguiente (si hay alternativas)
    private static final int NO_REPEAT = 2;
    // Fundido de entrada cuando una canción empieza tras un silencio (no es un cambio, así que suave pero corto)
    private static final float START_FADE_SECONDS = 1.5f;

    private static long ticks;
    @Nullable
    private static MusicInstance current;
    private static final List<MusicInstance> fadingOut = new ArrayList<>();

    @Nullable
    private static Situation active;
    private static Set<String> activeIds = Set.of();
    @Nullable
    private static Situation pending;
    private static Set<String> pendingIds = Set.of();
    private static int pendingTicks;

    private static long silenceUntil;
    private static boolean handling;
    @Nullable
    private static Situation forced;
    private static final Map<Situation, ArrayDeque<String>> recent = new EnumMap<>(Situation.class);
    private static final List<SoundInstance> records = new ArrayList<>();

    private MusicDirector() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // En pausa los sonidos están congelados: el director también
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        SituationDetector.tick(mc);
        SoundManager sounds = mc.getSoundManager();
        fadingOut.removeIf(m -> !sounds.isActive(m));

        // Volumen de música a 0: no hay nada que hacer (y Minecraft cortaría la canción de todos modos)
        if (mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0.0f || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0f) {
            stopEverything(sounds);
            handling = true;
            return;
        }

        // Un tocadiscos sonando cerca: la música se aparta (como en el juego normal) y vuelve al acabar el disco
        if (jukeboxPlaying(mc, sounds)) {
            fadeOutCurrent(Config.FADE_SECONDS.get().floatValue());
            active = null;
            activeIds = Set.of();
            silenceUntil = 0;
            handling = true;
            return;
        }

        // 1. ¿Qué situación manda y qué canciones valen?
        List<Situation> situations = forced != null ? List.of(forced) : SituationDetector.detect(mc);
        Holder<Biome> biome = mc.level != null && mc.player != null ? mc.level.getBiome(mc.player.blockPosition()) : null;
        Situation desired = null;
        List<Track> candidates = List.of();
        for (Situation s : situations) {
            List<Track> c = TrackLibrary.INSTANCE.candidates(s, biome);
            if (!c.isEmpty()) {
                desired = s;
                candidates = c;
                break;
            }
        }

        if (desired == null) {
            // Ninguna situación tiene canciones nuestras: que suene la música normal de Minecraft
            if (active != null) {
                fadeOutCurrent(Config.FADE_SECONDS.get().floatValue());
                active = null;
                activeIds = Set.of();
            }
            handling = false;
            pending = null;
            return;
        }
        handling = true;

        // 2. ¿Ha cambiado algo? Los cambios "tranquilos" deben durar unos segundos antes de aplicarse
        Set<String> ids = idsOf(candidates);
        if (desired != active || !ids.equals(activeIds)) {
            boolean immediate = active == null || forced != null || desired.intense || active.intense;
            if (immediate) {
                commit(desired, ids, candidates);
            } else {
                if (desired == pending && ids.equals(pendingIds)) {
                    pendingTicks++;
                } else {
                    pending = desired;
                    pendingIds = ids;
                    pendingTicks = 0;
                }
                if (pendingTicks >= Config.STABLE_SECONDS.get() * 20) {
                    commit(desired, ids, candidates);
                }
            }
        } else {
            pending = null;
        }

        // 3. ¿Terminó la canción? Silencio (situaciones con pausas) o la siguiente casi seguida
        if (current != null && !sounds.isActive(current)) {
            current = null;
            silenceUntil = ticks + (active != null && active.hasPauses() ? randomPauseTicks() : 20);
        }

        // 4. ¿Toca empezar una canción?
        if (current == null && active != null && ticks >= silenceUntil) {
            List<Track> now = TrackLibrary.INSTANCE.candidates(active, biome);
            if (!now.isEmpty()) {
                start(mc, active, now, active.intense ? Config.COMBAT_FADE_IN_SECONDS.get().floatValue() : START_FADE_SECONDS);
            }
        }
    }

    // Aplica el cambio de situación y decide qué hacer con la canción que suena
    private static void commit(Situation desired, Set<String> ids, List<Track> candidates) {
        Situation previous = active;
        active = desired;
        activeIds = ids;
        pending = null;
        boolean leavingFight = previous != null && previous.intense && !desired.intense;

        if (current != null && ids.contains(current.track.id())) {
            return; // la canción actual también vale aquí: que siga
        }
        Minecraft mc = Minecraft.getInstance();
        if (current != null) {
            if (leavingFight) {
                // Fin de la pelea: la música de combate se apaga despacio y luego unos segundos de silencio
                fadeOutCurrent(Config.COMBAT_FADE_OUT_SECONDS.get().floatValue());
                silenceUntil = ticks + Config.AFTER_COMBAT_SILENCE_SECONDS.get() * 20L;
            } else {
                // Fundido cruzado: una baja mientras la otra sube
                float seconds = desired.intense ? Config.COMBAT_FADE_IN_SECONDS.get().floatValue() : Config.FADE_SECONDS.get().floatValue();
                fadeOutCurrent(seconds);
                start(mc, desired, candidates, seconds);
            }
        } else if (leavingFight) {
            silenceUntil = ticks + Config.AFTER_COMBAT_SILENCE_SECONDS.get() * 20L;
        } else if (previous != desired) {
            // Otra situación distinta (p. ej. entrar en una cueva durante una pausa del día): empieza ya
            silenceUntil = 0;
        }
        // Si solo cambió el bioma durante una pausa, la pausa sigue igual
    }

    private static void start(Minecraft mc, Situation situation, List<Track> candidates, float fadeInSeconds) {
        Track track = choose(situation, candidates);
        MusicInstance instance = new MusicInstance(track, fadeInSeconds);
        mc.getSoundManager().play(instance);
        if (!mc.getSoundManager().isActive(instance)) {
            // No se pudo reproducir (archivo que falta, sonido no definido...): esperar 10 s para no insistir cada tick
            LOGGER.warn("[Comfy's Melodies] Could not play track '{}' (sound {})", track.id(), track.sound());
            silenceUntil = ticks + 200;
            return;
        }
        current = instance;
        ArrayDeque<String> last = recent.computeIfAbsent(situation, s -> new ArrayDeque<>());
        last.addLast(track.id());
        while (last.size() > NO_REPEAT) {
            last.removeFirst();
        }
        NowPlayingToast.show(mc, track);
    }

    // Al azar, evitando las últimas que sonaron en esta situación si hay otras
    private static Track choose(Situation situation, List<Track> candidates) {
        ArrayDeque<String> last = recent.getOrDefault(situation, new ArrayDeque<>());
        List<Track> fresh = new ArrayList<>();
        for (Track t : candidates) {
            if (!last.contains(t.id())) {
                fresh.add(t);
            }
        }
        if (fresh.isEmpty()) {
            // Todas sonaron hace poco: al menos que no repita la última
            String lastId = last.peekLast();
            for (Track t : candidates) {
                if (!t.id().equals(lastId)) {
                    fresh.add(t);
                }
            }
        }
        List<Track> pool = fresh.isEmpty() ? candidates : fresh;
        return pool.get(RANDOM.nextInt(pool.size()));
    }

    private static void fadeOutCurrent(float seconds) {
        if (current != null) {
            current.fadeOut(seconds);
            fadingOut.add(current);
            current = null;
        }
    }

    private static void stopEverything(SoundManager sounds) {
        if (current != null) {
            sounds.stop(current);
            current = null;
        }
        for (MusicInstance m : fadingOut) {
            sounds.stop(m);
        }
        fadingOut.clear();
        active = null;
        activeIds = Set.of();
        silenceUntil = 0;
    }

    private static long randomPauseTicks() {
        int min = Config.PAUSE_MIN_SECONDS.get();
        int max = Math.max(min, Config.PAUSE_MAX_SECONDS.get());
        return (min + RANDOM.nextInt(max - min + 1)) * 20L;
    }

    private static Set<String> idsOf(List<Track> tracks) {
        Set<String> ids = new HashSet<>();
        for (Track t : tracks) {
            ids.add(t.id());
        }
        return ids;
    }

    // --- Música de Minecraft: se silencia mientras este mod lleva la batuta ---
    // Prioridad mínima y recibiendo eventos cancelados: así tenemos la última palabra aunque otro mod la cambie
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void onSelectMusic(SelectMusicEvent event) {
        if (handling) {
            event.setMusic(null);
        }
    }

    // --- Tocadiscos ---
    @SubscribeEvent
    static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound != null && sound.getSource() == SoundSource.RECORDS && sound.getLocation().getPath().contains("music_disc")) {
            records.add(sound);
        }
    }

    private static boolean jukeboxPlaying(Minecraft mc, SoundManager sounds) {
        Iterator<SoundInstance> it = records.iterator();
        boolean playing = false;
        while (it.hasNext()) {
            SoundInstance record = it.next();
            if (!sounds.isActive(record)) {
                it.remove();
            } else if (mc.player != null && mc.player.distanceToSqr(record.getX(), record.getY(), record.getZ()) < 48.0 * 48.0) {
                playing = true;
            }
        }
        return playing;
    }

    // --- Para los comandos ---
    public static void skip() {
        if (current != null) {
            fadeOutCurrent(1.5f);
            silenceUntil = ticks + 30;
        } else {
            silenceUntil = 0;
        }
    }

    public static void force(@Nullable Situation situation) {
        forced = situation;
    }

    public static String describe() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        sb.append("Tracks loaded: ").append(TrackLibrary.INSTANCE.size()).append('\n');
        sb.append("Detected: ").append(SituationDetector.detect(mc)).append(forced != null ? "  (FORCED: " + forced.id() + ")" : "").append('\n');
        sb.append("Playing situation: ").append(active == null ? "none (vanilla music)" : active.id()).append('\n');
        sb.append("Combat: ").append(SituationDetector.describeCombat()).append('\n');
        if (mc.level != null && mc.player != null) {
            sb.append("Biome: ").append(mc.level.getBiome(mc.player.blockPosition()).getRegisteredName()).append('\n');
        }
        if (current != null) {
            sb.append("Track: ").append(current.track.title()).append(" [").append(current.track.id()).append(']');
        } else if (active != null) {
            long left = Math.max(0, silenceUntil - ticks) / 20;
            sb.append("Silence: next song in ").append(left).append("s");
        }
        return sb.toString();
    }
}
