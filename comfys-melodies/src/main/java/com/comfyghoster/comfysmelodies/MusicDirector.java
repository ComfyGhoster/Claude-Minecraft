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
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
// - Entrar en combate/jefe/asalto: fundido rápido. Al terminar (y al salir de una cueva) vuelve lo que había antes: la canción que
//   sonaba, reanudada donde iba, o el silencio que había (ver Before).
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
    // Fundido al entrar o salir de la luna zombie (más lento que el normal)
    private static final float ZOMBIE_MOON_FADE_SECONDS = 4.0f;

    private static long ticks;
    @Nullable
    private static MusicInstance current;
    // Pausada a mano desde el selector de música (botón Pausar): la canción se queda parada donde iba y el director espera
    private static boolean userPaused;
    // Hasta cuándo puede sonar el bucle de bioma actual (ver el paso 3a de tick)
    private static MusicInstance timedFor;
    private static long loopStopAt = Long.MAX_VALUE;
    private static final float LOOP_FADE_SECONDS = 8.0f;
    // (solo pruebas: si es > 0, los bucles duran estos segundos en vez de minutos)
    static int devLoopSeconds;
    private static final List<MusicInstance> fadingOut = new ArrayList<>();
    // MÚSICA DE BIOMA EN PAUSA: al cambiar de bioma, su tema no se detiene: baja hasta el silencio (pausing) y su canal se pausa (paused).
    // Si se vuelve a ese bioma antes de biomeResumeMinutes, se reanuda donde quedó; si no, la pausa caduca y se libera
    private record Paused(MusicInstance instance, long sinceMillis) {
    }

    private static final List<MusicInstance> pausing = new ArrayList<>();
    private static final java.util.LinkedHashMap<String, Paused> paused = new java.util.LinkedHashMap<>();
    // Como mucho estas canciones en pausa a la vez (cada una ocupa un canal de streaming): la más antigua se libera
    private static final int MAX_PAUSED = 3;
    private static boolean gameWasPaused;
    private static boolean screenWasOpen;
    private static int pauseTicks; // ticks seguidos en el menú de pausa (para descongelar la música cada medio segundo)
    @Nullable
    private static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> lastDimension;

    @Nullable
    private static Situation active;
    private static Set<String> activeIds = Set.of();
    @Nullable
    private static Situation pending;
    private static Set<String> pendingIds = Set.of();
    private static int pendingTicks;

    private static long silenceUntil;
    // LO QUE HABÍA ANTES de una pelea o de entrar en una cueva (2026-12-24): al acabar la pelea o salir de la cueva se vuelve a ESO, no a
    // una canción nueva. trackId = la canción que sonaba (se pausó y se reanuda donde iba); si es null, había silencio y silenceLeft es
    // cuánto le quedaba (en ticks)
    private record Before(long silenceLeft, @Nullable String trackId) {
    }

    @Nullable
    private static Before fightBefore;
    // Dónde empezó la pelea (si fue dentro de una cueva, al acabar se vuelve a la cueva tal como estaba)
    @Nullable
    private static Situation fightFrom;
    @Nullable
    private static Before caveBefore;
    private static boolean handling;
    @Nullable
    private static Situation forced;
    private static final Map<Situation, ArrayDeque<String>> recent = new EnumMap<>(Situation.class);
    private static final List<SoundInstance> records = new ArrayList<>();
    // LA CANCIÓN ELEGIDA A MANO (desde la pausa de Comfy's Tales): suena una vez entera (aunque sea un bucle) sin que los cambios de
    // bioma, de hora o las peleas la corten; al acabar vuelve lo normal: el tema del sitio, con su silencio o seguido (ver 3b)
    @Nullable
    private static MusicInstance chosen;
    // Probabilidad de que, al acabar la elegida, la música del sitio siga casi enseguida en vez de llegar un silencio normal
    private static final float CHAIN_AFTER_CHOSEN = 0.35f;
    // Cinemática de AFK (Absolute AFK Cinema): al empezar se recuerda si había silencio y cuánto quedaba, para respetarlo al volver
    private static boolean inAfk;
    private static long afkSilenceLeft = -1;
    private static long restoreSilence = -1;

    private MusicDirector() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        managePaused(mc);
        if (chosen != null && chosen != current) {
            chosen = null; // la elegida ya no suena (se apagó por una cinemática, un tocadiscos...)
        }
        // Las pantallas de Comfy's Tales con su propia música (menú de historia, creador de personaje, elegir raza): solo debe oírse la suya.
        // La nuestra se apaga y la de Minecraft también (ver onSelectMusic)
        if (talesMusicScreen(mc)) {
            fadeOutCurrent(0.8f);
            active = null;
            activeIds = Set.of();
            silenceUntil = ticks + 40;
            handling = true;
            return;
        }
        // En el MENÚ PRINCIPAL con Comfy's Tales: su tema del menú (lo toca la música de Minecraft) manda en todas las pantallas del menú.
        // Nos apartamos del todo y NO silenciamos la música de Minecraft (antes la cortábamos al navegar y tardaba en volver)
        if (talesOwnsMenu(mc)) {
            fadeOutCurrent(0.8f);
            active = null;
            activeIds = Set.of();
            handling = false;
            return;
        }
        // En pausa los sonidos están congelados: el director también
        // Minecraft, al pausar, congela TODOS los sonidos (SoundManager.pause). Con la opción musicInPause, la canción que suena se
        // descongela: la música sigue en el menú de pausa (el streaming lo sigue alimentando Minecraft aunque esté en pausa). Se repite cada
        // medio segundo por si algo vuelve a pausar los canales. Las canciones apartadas para reanudarlas luego (paused) siguen paradas
        if (mc.isPaused()) {
            if (Config.MUSIC_IN_PAUSE.get() && current != null && !userPaused && pauseTicks++ % 10 == 0) {
                ChannelControl.unpause(current);
            }
            return;
        }
        pauseTicks = 0;
        // Pausada a mano: se mantiene parada (Minecraft la reanuda al quitar la pausa del juego) y no cambia nada hasta reanudarla
        if (userPaused) {
            // (con la música a volumen 0 Minecraft suelta el canal pero sigue diciendo que suena: sin mirarlo, la pausa no acababa nunca)
            if (current == null || muted(mc) || !mc.getSoundManager().isActive(current)) {
                userPaused = false;
            } else {
                if (userPauseTicks++ % 10 == 0) {
                    ChannelControl.pause(current);
                }
                return;
            }
        }
        ticks++;
        SituationDetector.tick(mc);
        SoundManager sounds = mc.getSoundManager();
        fadingOut.removeIf(m -> !sounds.isActive(m));

        // Volumen de música a 0: no hay nada que hacer (y Minecraft cortaría la canción de todos modos)
        if (muted(mc)) {
            stopEverything(sounds);
            handling = true;
            return;
        }

        // Una cinemática de Absolute AFK Cinema (con su propia música): nos apartamos del todo, y la de Minecraft también se calla
        if (AfkCinemaCompat.playing()) {
            if (!inAfk) {
                // Al empezar: si sonaba algo se PAUSA (al volver sigue donde quedó); si había silencio, se guarda lo que quedaba.
                // Antes, al volver de la cinemática siempre empezaba una canción nueva
                inAfk = true;
                boolean playing = current != null && !current.isFadingOut() && sounds.isActive(current);
                afkSilenceLeft = playing || active == null ? -1 : Math.max(0, silenceUntil - ticks);
                if (playing) {
                    pauseOrFadeCurrent(0.6f, true);
                }
                chosen = null;
            }
            fadeOutCurrent(0.6f);
            active = null;
            activeIds = Set.of();
            silenceUntil = ticks + 20;
            handling = true;
            return;
        }

        if (inAfk) {
            inAfk = false;
            restoreSilence = afkSilenceLeft; // lo aplica commit (ver el final)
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

        // Recién entrado a un mundo o a una dimensión, con el terreno sin llegar: aún no se sabe el bioma (sin datos, todo parece un prado
        // y empezaba una canción genérica que se cortaba a los pocos segundos). Se espera a que cargue
        if (active == null && mc.level != null && mc.player != null
                && !chunkLoaded(mc, mc.player.getBlockX(), mc.player.getBlockZ())) {
            handling = true;
            return;
        }

        // 1. ¿Qué situación manda y qué canciones valen?
        List<Situation> situations = forced != null ? List.of(forced) : SituationDetector.detect(mc);
        // El bioma se decide POR ZONA (desde 2026-12-15), no por el bloque que pisas: con los bordes mezclados (Puffish Biome Dither) y
        // los claros de los bosques, en un bosque saltaba cada segundo entre su tema y el del prado. Ver sampleArea y smoothed
        sampleArea(mc);
        Situation desired = null;
        List<Track> candidates = List.of();
        for (Situation s : situations) {
            List<Track> c = smoothed(s, s == Situation.CAVE ? caveSamples : skySamples);
            if (!c.isEmpty()) {
                desired = s;
                candidates = c;
                break;
            }
        }

        boolean holdChosen = chosen != null && chosen == current && !current.isFadingOut() && sounds.isActive(current);
        if (desired == null && holdChosen) {
            handling = true;
            pending = null;
            return;
        }
        if (desired == null) {
            // Ninguna situación tiene canciones nuestras: que suene la música normal de Minecraft
            if (active != null) {
                pauseOrFadeCurrent(Config.FADE_SECONDS.get().floatValue());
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
        // Una canción "que no se interrumpe" (uninterruptible en tracks.json) sigue aunque empiece una pelea: el combate espera a que
        // termine (en cuanto acaba, este mismo paso pone la música de combate). Un /melodies forzado sí la corta.
        // Desde 2026-12-21 tampoco la cortan la NOCHE (antes, al anochecer, el cambio día->noche la apagaba con un fundido), ni un cambio
        // de bioma o el agua: solo ENTRAR EN UNA CUEVA la pausa (y al salir se reanuda, ver start). El Nether y el End también la paran
        boolean holdForSong = forced == null && current != null && current.track.uninterruptible() && !stopsUninterruptible(desired)
                && !current.isFadingOut() && sounds.isActive(current);
        if (holdChosen) {
            // Suena la canción elegida a mano: nada la corta. La situación se sigue apuntando (sin tocar la música) para que, al
            // acabar, entre la del sitio donde estés
            if (desired != active || !ids.equals(activeIds)) {
                // (lo de "antes" ya no vale: al acabar la elegida entra la música del sitio de forma normal)
                fightBefore = null;
                caveBefore = null;
                active = desired;
                activeIds = ids;
            }
            pending = null;
        } else if (holdForSong) {
            pending = null;
        } else if (desired != active || !ids.equals(activeIds)) {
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
                // (un cambio SOLO de bioma, misma situación, debe durar al menos 4 segundos: cruzar un claro no cambia la canción)
                int need = Config.STABLE_SECONDS.get() * 20;
                if (desired == active) {
                    need = Math.max(need, 80);
                }
                if (pendingTicks >= need) {
                    commit(desired, ids, candidates);
                }
            }
        } else {
            pending = null;
        }

        // 3a. Los BUCLES de bioma no terminan nunca solos: tras unos minutos al azar se apagan poco a poco y llega el silencio de 3b
        // (para no saturar con música sin parar). Solo en las situaciones con pausas y si no se está apagando ya
        if (current != timedFor) {
            timedFor = current;
            loopStopAt = Long.MAX_VALUE;
            int min = Config.LOOP_PLAY_MIN_MINUTES.get();
            if (current != null && current.isLooping() && min > 0) {
                if (devLoopSeconds > 0) {
                    loopStopAt = ticks + devLoopSeconds * 20L;
                } else {
                    int max = Math.max(min, Config.LOOP_PLAY_MAX_MINUTES.get());
                    loopStopAt = ticks + (min * 1200L) + (long) (RANDOM.nextDouble() * (max - min) * 1200L);
                }
            }
        }
        if (current != null && ticks >= loopStopAt && active != null && active.hasPauses() && !current.isFadingOut()
                && sounds.isActive(current)) {
            LOGGER.debug("[Comfy's Melodies] Loop '{}' played long enough: fading into a silence", current.track.id());
            current.fadeOut(LOOP_FADE_SECONDS);
            loopStopAt = Long.MAX_VALUE;
        }

        // 3b. ¿Terminó la canción? Silencio (situaciones con pausas) o la siguiente casi seguida
        if (current != null && !sounds.isActive(current)) {
            Track ended = current.track;
            boolean wasChosen = current == chosen;
            chosen = null;
            current = null;
            silenceUntil = ticks + (active != null && active.hasPauses() ? randomPauseTicks() : 20);
            if (ended.pauseAfterMax() > 0 && Config.DYNAMIC_SILENCES.get()) {
                // Esta canción pide su propio silencio después (largo, para no saltar de golpe a una de otro ánimo)
                int min = Math.min(ended.pauseAfterMin(), ended.pauseAfterMax());
                silenceUntil = ticks + (min + RANDOM.nextInt(ended.pauseAfterMax() - min + 1)) * 20L;
            } else if (wasChosen && active != null && active.hasPauses() && RANDOM.nextFloat() < CHAIN_AFTER_CHOSEN) {
                // Acabó la elegida a mano: a veces la música del sitio sigue casi enseguida (3-7 s), si no, el silencio normal
                silenceUntil = ticks + 60 + RANDOM.nextInt(81);
            }
        }

        // 4. ¿Toca empezar una canción?
        if (current == null && active != null && ticks >= silenceUntil) {
            List<Track> now = smoothed(active, active == Situation.CAVE ? caveSamples : skySamples);
            if (!now.isEmpty()) {
                start(mc, active, now, active.intense ? Config.COMBAT_FADE_IN_SECONDS.get().floatValue()
                        : active == Situation.ZOMBIE_MOON ? ZOMBIE_MOON_FADE_SECONDS : START_FADE_SECONDS);
            }
        }
    }

    // LOS BIOMAS DE LA ZONA, cada medio segundo: 25 puntos en 32x32 bloques alrededor (el de debajo vale 3 votos)
    // - para día y noche, el bioma de la SUPERFICIE de cada punto (bajo techo, en cuevas y minas, el de arriba: bajo tierra el bioma
    //   puede ser otro y sonaba la música de un bioma que no se ve)
    // - para las cuevas, el bioma a tu altura, en 16x16 bloques (9 puntos)
    private static final List<Holder<Biome>> skySamples = new ArrayList<>();
    private static final List<Holder<Biome>> caveSamples = new ArrayList<>();
    private static long sampledAt = Long.MIN_VALUE;
    // Las canciones de cada situación y bioma de la zona, ya calculadas: comparar biomas con todas las canciones (etiquetas y patrones)
    // 27 veces por tick era trabajo repetido. Se vacía cada vez que se vuelve a mirar la zona
    private static final Map<Situation, Map<Holder<Biome>, List<Track>>> candidateCache = new EnumMap<>(Situation.class);

    private static List<Track> candidates(Situation s, Holder<Biome> biome) {
        return candidateCache.computeIfAbsent(s, k -> new java.util.HashMap<>())
                .computeIfAbsent(biome, b -> TrackLibrary.INSTANCE.candidates(s, b));
    }

    // (ClientLevel.hasChunk dice siempre que sí: hay que preguntar a su almacén de chunks)
    private static boolean chunkLoaded(Minecraft mc, int x, int z) {
        return mc.level.getChunkSource().hasChunk(x >> 4, z >> 4);
    }

    // ¿Música (o volumen general) a 0?
    private static boolean muted(Minecraft mc) {
        return mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0.0f || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0.0f;
    }

    private static void sampleArea(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            clearSamples();
            return;
        }
        if (ticks - sampledAt < 10 && !skySamples.isEmpty()) {
            return;
        }
        sampledAt = ticks;
        clearSamples();
        net.minecraft.core.BlockPos at = mc.player.blockPosition();
        for (int dx = -16; dx <= 16; dx += 8) {
            for (int dz = -16; dz <= 16; dz += 8) {
                int x = at.getX() + dx;
                int z = at.getZ() + dz;
                if (!chunkLoaded(mc, x, z)) {
                    continue; // (sin cargar, su bioma sería inventado)
                }
                int y = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                Holder<Biome> sky = mc.level.getBiome(new net.minecraft.core.BlockPos(x, y, z));
                int votes = dx == 0 && dz == 0 ? 3 : 1;
                for (int i = 0; i < votes; i++) {
                    skySamples.add(sky);
                }
                if (Math.abs(dx) <= 8 && Math.abs(dz) <= 8) {
                    Holder<Biome> here = mc.level.getBiome(new net.minecraft.core.BlockPos(x, at.getY(), z));
                    for (int i = 0; i < votes; i++) {
                        caveSamples.add(here);
                    }
                }
            }
        }
    }

    private static void clearSamples() {
        skySamples.clear();
        caveSamples.clear();
        candidateCache.clear();
    }

    // Las canciones que tocan en la zona: cada punto vota por su grupo de canciones (el del bosque, el genérico del prado...) y gana el
    // más votado. El grupo que ya suena se mantiene mientras tenga al menos un 30 % de la zona (al salir del bosque cambia cuando de
    // verdad lo dejas atrás, no en cada claro)
    private static List<Track> smoothed(Situation s, List<Holder<Biome>> samples) {
        if (samples.isEmpty()) {
            return TrackLibrary.INSTANCE.candidates(s, null);
        }
        Map<Set<String>, Integer> votes = new java.util.HashMap<>();
        Map<Set<String>, List<Track>> lists = new java.util.HashMap<>();
        for (Holder<Biome> b : samples) {
            List<Track> c = candidates(s, b);
            if (c.isEmpty()) {
                continue;
            }
            Set<String> key = idsOf(c);
            votes.merge(key, 1, Integer::sum);
            lists.putIfAbsent(key, c);
        }
        if (votes.isEmpty()) {
            return List.of();
        }
        // El tema de un bioma (desierto, sabana...) gana a la música genérica en cuanto ocupa un 30 % de la zona: si no, un valle o
        // una franja estrecha (el Valle de arenisca) nunca le quitaba el sitio a la música de día que había alrededor
        Set<String> bestSpecific = null;
        int mostSpecific = -1;
        for (Map.Entry<Set<String>, Integer> e : votes.entrySet()) {
            if (!lists.get(e.getKey()).get(0).isGeneric() && e.getValue() > mostSpecific) {
                mostSpecific = e.getValue();
                bestSpecific = e.getKey();
            }
        }
        boolean specificHolds = bestSpecific != null && mostSpecific >= samples.size() * 0.3f;
        if (s == active && votes.getOrDefault(activeIds, 0) >= samples.size() * 0.3f) {
            List<Track> kept = lists.get(activeIds);
            if (!kept.get(0).isGeneric() || !specificHolds) {
                return kept;
            }
        }
        if (specificHolds) {
            return lists.get(bestSpecific);
        }
        Set<String> best = null;
        int most = -1;
        for (Map.Entry<Set<String>, Integer> e : votes.entrySet()) {
            if (e.getValue() > most) {
                most = e.getValue();
                best = e.getKey();
            }
        }
        return lists.get(best);
    }

    // Aplica el cambio de situación y decide qué hacer con la canción que suena
    private static void commit(Situation desired, Set<String> ids, List<Track> candidates) {
        Situation previous = active;
        Set<String> previousIds = activeIds;
        long restore = restoreSilence;
        restoreSilence = -1;
        active = desired;
        activeIds = ids;
        pending = null;
        if (previous != desired) {
            LOGGER.debug("[Comfy's Melodies] Situation: {} -> {}", previous == null ? "none" : previous.id(), desired.id());
        }
        boolean leavingFight = previous != null && previous.intense && !desired.intense;
        Minecraft mc = Minecraft.getInstance();
        SoundManager sounds = mc.getSoundManager();
        // EMPIEZA UNA PELEA: se apunta lo que había (la canción, que se pausa más abajo, o el silencio y lo que le quedaba)
        if (desired.intense && (previous == null || !previous.intense)) {
            fightBefore = previous == null ? null : snapshot(sounds);
            fightFrom = previous;
        }
        // ¿Se acaba la pelea volviendo a la cueva donde empezó? Entonces no es "entrar en la cueva": vuelve lo que sonaba en ella
        boolean backToCave = leavingFight && desired == Situation.CAVE && fightFrom == Situation.CAVE;
        // ENTRAR EN UNA CUEVA (2026-12-21): su música empieza SIEMPRE y enseguida, sonara algo, hubiera un silencio entre canciones,
        // se volviera de la cinemática de AFK o se acabara de salir de una pelea (antes esos casos respetaban el silencio). La
        // detección de cueva tiene histéresis (SituationDetector.updateCave) para que la boca de la cueva no la reinicie en bucle
        boolean enteringCave = desired == Situation.CAVE && previous != Situation.CAVE && !backToCave;
        if (enteringCave) {
            // Lo que había fuera se apunta para volver a ello al salir (si se entra al acabar una pelea, lo que había antes de ella)
            caveBefore = previous == null ? null : leavingFight ? fightBefore : snapshot(sounds);
            leavingFight = false; // (la de combate se apaga con un fundido normal mientras entra la de la cueva)
            fightBefore = null;
            restore = -1;
        }
        // ¿A qué "antes" hay que volver? Al acabar una pelea, a lo que había al empezarla (si empezó en una cueva y ya has salido, a lo
        // que había antes de la cueva); al salir de una cueva, a lo que había antes de entrar
        Before back = null;
        boolean fromFight = false;
        if (leavingFight) {
            fromFight = true;
            back = fightFrom == Situation.CAVE && desired != Situation.CAVE ? caveBefore : fightBefore;
            fightBefore = null;
        } else if (previous == Situation.CAVE && desired != Situation.CAVE && !desired.intense) {
            back = caveBefore;
        }
        if (desired != Situation.CAVE && !desired.intense) {
            caveBefore = null; // fuera de la cueva y de las peleas ya no hace falta
        }

        if (current != null && ids.contains(current.track.id())) {
            return; // la canción actual también vale aquí: que siga
        }
        // Con "silencio tras la batalla" (afterCombatSilenceSeconds > 0), la canción de antes también espera ese silencio (al acabar, start la
        // reanuda donde quedó). Antes volvía al momento y la opción casi nunca hacía nada
        boolean quietFirst = leavingFight && Config.AFTER_COMBAT_SILENCE_SECONDS.get() > 0;
        if (back != null && !(quietFirst && back.trackId() != null) && restoreBefore(mc, back, desired, fromFight)) {
            return;
        }
        if (current != null) {
            if (leavingFight && !quietFirst && hasPausedFor(candidates)) {
                // Fin de la pelea y la canción de antes está en pausa: vuelve YA donde quedó mientras la de combate se va
                // (como al volver a un bioma), sin los segundos de silencio
                float seconds = Config.COMBAT_FADE_OUT_SECONDS.get().floatValue();
                fadeOutCurrent(seconds);
                silenceUntil = 0;
                start(mc, desired, candidates, Math.max(seconds, START_FADE_SECONDS));
            } else if (leavingFight && Config.AFTER_COMBAT_SILENCE_SECONDS.get() <= 0) {
                // Fin de la pelea, sin silencio: la música del sitio entra mientras la de combate se va (como en Terraria)
                float seconds = Config.COMBAT_FADE_OUT_SECONDS.get().floatValue();
                fadeOutCurrent(seconds);
                start(mc, desired, candidates, Math.max(seconds, START_FADE_SECONDS));
            } else if (leavingFight) {
                // Fin de la pelea: la música de combate se apaga y luego unos segundos de silencio
                fadeOutCurrent(Config.COMBAT_FADE_OUT_SECONDS.get().floatValue());
                silenceUntil = ticks + Config.AFTER_COMBAT_SILENCE_SECONDS.get() * 20L;
            } else {
                // Fundido cruzado: una baja mientras la otra sube (si la que baja es un tema de bioma, se PAUSA para poder reanudarla)
                float seconds = desired.intense ? Config.COMBAT_FADE_IN_SECONDS.get().floatValue() : Config.FADE_SECONDS.get().floatValue();
                // La luna zombie entra (y se va) despacio: su tema es lento y de terror, que se cuele poco a poco
                if (desired == Situation.ZOMBIE_MOON || previous == Situation.ZOMBIE_MOON) {
                    seconds = Math.max(seconds, ZOMBIE_MOON_FADE_SECONDS);
                }
                // Al empezar una pelea o entrar en una cueva, CUALQUIER canción tranquila se pausa (no solo las de bioma): al acabar la
                // pelea o salir de la cueva, se reanuda donde quedó
                pauseOrFadeCurrent(seconds, desired.intense || enteringCave);
                start(mc, desired, candidates, seconds);
            }
        } else if (leavingFight) {
            silenceUntil = ticks + Config.AFTER_COMBAT_SILENCE_SECONDS.get() * 20L;
        } else if (restore >= 0) {
            // Vuelta de la cinemática de AFK y antes había silencio: sigue el silencio (lo que quedaba, al menos 10 s)
            silenceUntil = ticks + Math.max(restore, 200);
        } else if (dayNight(previous) && dayNight(desired)) {
            // Del día a la noche (o al revés, también con /time set) durante un silencio: el silencio se respeta hasta que toque.
            // Antes la música empezaba al momento
        } else if (previous != desired || !ids.equals(previousIds)) {
            // Otro escenario (entrar en una cueva, o pasar del prado a un bosque con su propio tema) durante una pausa: su música
            // empieza ya, para que el cambio se note enseguida
            silenceUntil = 0;
        }
    }

    // Lo que hay ahora mismo, para volver a ello luego: la canción que suena o el silencio (y lo que le queda). Una canción que ya se
    // está apagando hacia un silencio (el final de un bucle de bioma) o que acaba de terminar cuenta como silencio
    private static Before snapshot(SoundManager sounds) {
        if (current == null) {
            return new Before(Math.max(0, silenceUntil - ticks), null);
        }
        if (current.isFadingOut() || !sounds.isActive(current)) {
            return new Before(0, null);
        }
        return new Before(-1, current.track.id());
    }

    // Vuelve a lo que había antes (ver Before). True si lo hizo; false si ya no se puede (la canción caducó o no vale aquí) y entonces
    // sigue lo normal. La música de pelea se apaga; la de cueva se pausa si se puede
    private static boolean restoreBefore(Minecraft mc, Before back, Situation desired, boolean fromFight) {
        float seconds = fromFight ? Config.COMBAT_FADE_OUT_SECONDS.get().floatValue() : Config.FADE_SECONDS.get().floatValue();
        if (back.trackId() == null) {
            // Había silencio: sigue el silencio (lo que le quedaba, y al menos una pausa normal en las situaciones con pausas)
            leaveCurrent(seconds, fromFight);
            silenceUntil = ticks + (desired.hasPauses() ? Math.max(back.silenceLeft(), randomPauseTicks()) : back.silenceLeft());
            LOGGER.debug("[Comfy's Melodies] Back to the silence there was before the {} ({} s)", fromFight ? "fight" : "cave",
                    (silenceUntil - ticks) / 20);
            return true;
        }
        Track track = TrackLibrary.INSTANCE.byId(back.trackId());
        // (debe valer en la situación de ahora: si en mitad de la pelea se hizo de noche, no vuelve la canción de día)
        if (track == null || !track.situations().contains(desired) || !isPaused(track)) {
            return false;
        }
        leaveCurrent(seconds, fromFight);
        if (!resumeTrack(mc, desired, track, Math.max(seconds, START_FADE_SECONDS))) {
            return false;
        }
        LOGGER.debug("[Comfy's Melodies] Back to '{}' (as before the {})", track.id(), fromFight ? "fight" : "cave");
        return true;
    }

    private static void leaveCurrent(float seconds, boolean fromFight) {
        if (fromFight) {
            fadeOutCurrent(seconds);
        } else {
            pauseOrFadeCurrent(seconds);
        }
    }

    // ¿Esta situación detiene (o pausa) una canción "que no se interrumpe"? Solo la cueva (y cambiar al Nether o al End)
    private static boolean stopsUninterruptible(Situation s) {
        return s == Situation.CAVE || s == Situation.NETHER || s == Situation.END;
    }

    private static boolean dayNight(@Nullable Situation s) {
        return s == Situation.DAY || s == Situation.NIGHT;
    }

    // Pone YA la canción elegida a mano (desde la pausa; en multijugador llega del servidor para todos): la que sonaba se pausa si
    // se puede (y al acabar la elegida puede reanudarse) o se apaga, con un fundido corto
    public static void playChosen(String id) {
        Minecraft mc = Minecraft.getInstance();
        // Elegir una canción quita la pausa a mano
        userPaused = false;
        Track track = TrackLibrary.INSTANCE.byId(id);
        if (track == null || mc.level == null) {
            LOGGER.warn("[Comfy's Melodies] Chosen track '{}' not found", id);
            return;
        }
        if (muted(mc)) {
            return; // (sin volumen no sonaría, pero salía el aviso "Está sonando")
        }
        float seconds = 2.0f;
        Paused old = paused.remove(id);
        if (old != null) {
            mc.getSoundManager().stop(old.instance()); // empieza desde el principio
        }
        if (current != null) {
            pauseOrFadeCurrent(seconds, true);
        }
        MusicInstance instance = new MusicInstance(track, seconds, false);
        mc.getSoundManager().play(instance);
        if (!mc.getSoundManager().isActive(instance)) {
            LOGGER.warn("[Comfy's Melodies] Could not play chosen track '{}' (sound {})", track.id(), track.sound());
            return;
        }
        LOGGER.debug("[Comfy's Melodies] Chosen track '{}' playing", track.id());
        current = instance;
        chosen = instance;
        pending = null;
        handling = true;
        NowPlayingToast.show(mc, track);
    }

    private static int userPauseTicks;

    static boolean isUserPaused() {
        return userPaused && current != null;
    }

    // El botón Pausar/Reanudar del selector: devuelve false si no suena nada
    static boolean toggleUserPause() {
        if (current == null || current.isFadingOut()) {
            userPaused = false;
            return false;
        }
        userPaused = !userPaused;
        userPauseTicks = 0;
        if (userPaused) {
            ChannelControl.pause(current);
        } else {
            ChannelControl.unpause(current);
        }
        return true;
    }

    // Lo que suena ahora (null si hay silencio o se está apagando)
    @Nullable
    static Track playingTrack() {
        return current != null && !current.isFadingOut() ? current.track : null;
    }

    // Canciones que no se pudieron reproducir y ya se avisó (se reintenta cada 10 s: sin esto el registro se llenaba)
    private static final Set<String> WARNED = new HashSet<>();

    private static void start(Minecraft mc, Situation situation, List<Track> candidates, float fadeInSeconds) {
        // ¿Quedó en pausa (por una cueva) una canción "que no se interrumpe"? Al salir sigue donde quedó, también si mientras tanto se
        // hizo de noche o cambió el bioma (solo fuera de la cueva, del Nether/End y de las peleas)
        if (!situation.intense && !stopsUninterruptible(situation)) {
            List<Track> held = new ArrayList<>();
            for (Paused p : paused.values()) {
                if (p.instance().track.uninterruptible() && !hasIntense(p.instance().track)) {
                    held.add(p.instance().track);
                }
            }
            if (!held.isEmpty() && resumePaused(mc, situation, held, fadeInSeconds)) {
                return;
            }
        }
        // ¿Hay en pausa un tema que vale aquí? Se reanuda donde quedó en vez de empezar otra canción
        if (resumePaused(mc, situation, candidates, fadeInSeconds)) {
            return;
        }
        Track track = choose(situation, candidates);
        MusicInstance instance = new MusicInstance(track, fadeInSeconds);
        mc.getSoundManager().play(instance);
        if (!mc.getSoundManager().isActive(instance)) {
            // No se pudo reproducir (archivo que falta, sonido no definido...): esperar 10 s para no insistir cada tick
            if (WARNED.add(track.id())) {
                LOGGER.warn("[Comfy's Melodies] Could not play track '{}' (sound {})", track.id(), track.sound());
            }
            silenceUntil = ticks + 200;
            return;
        }
        current = instance;
        LOGGER.debug("[Comfy's Melodies] Playing '{}' ({})", track.id(), situation.id());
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
            // (los bucles de bioma SÍ pueden repetirse: son el tema de fondo del bioma; si no, con dos canciones de bosque se
            // alternarían siempre y la de poca probabilidad sonaría la mitad de las veces)
            if (!last.contains(t.id()) || t.loop()) {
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
        // Al azar según su "weight": una de 0.35 sale bastante menos que una de 1
        double total = 0;
        for (Track t : pool) {
            total += t.weight();
        }
        double pick = RANDOM.nextDouble() * total;
        for (Track t : pool) {
            pick -= t.weight();
            if (pick < 0) {
                return t;
            }
        }
        return pool.get(pool.size() - 1);
    }

    private static void fadeOutCurrent(float seconds) {
        if (current != null) {
            current.fadeOut(seconds);
            fadingOut.add(current);
            current = null;
        }
    }

    // ¿Este tema se pausa (en vez de detenerse) al dejar de valer? Solo los temas DE BIOMA (con filtro de bioma) de situaciones tranquilas;
    // la cueva solo si su opción está activada. Combate, jefe y asalto nunca
    private static boolean pausable(@Nullable MusicInstance music, boolean forFight) {
        if (music == null || !ChannelControl.available()) {
            return false;
        }
        if (forFight) {
            // Por una pelea se pausa cualquier canción que no sea de pelea (de bioma, genérica o de cueva)
            for (Situation s : music.track.situations()) {
                if (s.intense) {
                    return false;
                }
            }
            return true;
        }
        // Una canción "que no se interrumpe" (Beyond the Horizon) que corta la cueva se PAUSA: al salir sigue donde quedó (ver start)
        if (music.track.uninterruptible() && !hasIntense(music.track)) {
            return true;
        }
        if (!Config.RESUME_BIOME_MUSIC.get() || music.track.isGeneric()) {
            return false;
        }
        for (Situation s : music.track.situations()) {
            if (s.intense || (s == Situation.CAVE && !Config.RESUME_CAVE_MUSIC.get())) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasIntense(Track track) {
        for (Situation s : track.situations()) {
            if (s.intense) {
                return true;
            }
        }
        return false;
    }

    private static void pauseOrFadeCurrent(float seconds) {
        pauseOrFadeCurrent(seconds, false);
    }

    private static void pauseOrFadeCurrent(float seconds, boolean forFight) {
        if (current != null && current.isFadingOut()) {
            // Ya se estaba apagando (el final de un bucle): que termine de apagarse, no se pausa (si no, luego "volvía" sola)
            fadingOut.add(current);
            current = null;
            return;
        }
        if (pausable(current, forFight)) {
            ChannelControl.logOffset(current, "Pausing (fade out)");
            current.fadeToPause(seconds);
            pausing.add(current);
            current = null;
        } else {
            fadeOutCurrent(seconds);
        }
    }

    // Cada tick (también con el juego en pausa): pasa a "pausadas" las que ya llegaron al silencio, caduca las viejas y las libera al salir
    // del mundo o cambiar de dimensión. Además, Minecraft REANUDA todos los canales (también los nuestros pausados) al cerrar CUALQUIER
    // pantalla (la pausa, el inventario, un cofre...: Minecraft.setScreen(null)): se vuelven a pausar enseguida
    private static void managePaused(Minecraft mc) {
        SoundManager sounds = mc.getSoundManager();
        if (mc.level == null) {
            releasePaused(sounds);
            lastDimension = null;
            // Nada de un mundo pasa al siguiente: ni la situación forzada con /melodies force (seguía sonando hasta en el menú) ni lo que
            // había "antes" de una pelea, una cueva o una cinemática
            forced = null;
            fightBefore = null;
            fightFrom = null;
            caveBefore = null;
            inAfk = false;
            restoreSilence = -1;
            screenWasOpen = false;
            gameWasPaused = false;
            return;
        }
        if (lastDimension != null && lastDimension != mc.level.dimension()) {
            releasePaused(sounds);
            clearSamples(); // (los biomas apuntados eran de la otra dimensión)
        }
        lastDimension = mc.level.dimension();
        boolean gamePaused = mc.isPaused();
        boolean screenOpen = mc.screen != null;
        if ((gameWasPaused && !gamePaused) || (screenWasOpen && !screenOpen)) {
            userPauseTicks = 0; // (la pausada a mano se vuelve a parar en este mismo tick)
            for (Paused p : paused.values()) {
                ChannelControl.pause(p.instance());
            }
        }
        gameWasPaused = gamePaused;
        screenWasOpen = screenOpen;
        Iterator<MusicInstance> it = pausing.iterator();
        while (it.hasNext()) {
            MusicInstance m = it.next();
            if (!sounds.isActive(m)) {
                it.remove();
            } else if (m.silentForPause()) {
                it.remove();
                if (ChannelControl.pause(m)) {
                    Paused old = paused.remove(m.track.id());
                    if (old != null && old.instance() != m) {
                        sounds.stop(old.instance());
                    }
                    paused.put(m.track.id(), new Paused(m, System.currentTimeMillis()));
                    ChannelControl.logOffset(m, "Paused");
                    while (paused.size() > MAX_PAUSED) {
                        String oldest = paused.keySet().iterator().next();
                        sounds.stop(paused.remove(oldest).instance());
                        LOGGER.debug("[Comfy's Melodies] Released paused track '{}' (too many paused)", oldest);
                    }
                } else {
                    sounds.stop(m);
                }
            }
        }
        long limit = Config.BIOME_RESUME_MINUTES.get() * 60_000L;
        Iterator<Map.Entry<String, Paused>> pi = paused.entrySet().iterator();
        while (pi.hasNext()) {
            Map.Entry<String, Paused> e = pi.next();
            if (!sounds.isActive(e.getValue().instance())) {
                pi.remove();
            } else if (System.currentTimeMillis() - e.getValue().sinceMillis() > limit) {
                sounds.stop(e.getValue().instance());
                pi.remove();
                LOGGER.debug("[Comfy's Melodies] Paused track '{}' expired: next time it starts from the beginning", e.getKey());
            }
        }
    }

    // ¿Hay en pausa alguna canción que valga aquí?
    private static boolean hasPausedFor(List<Track> candidates) {
        for (Track t : candidates) {
            if (isPaused(t)) {
                return true;
            }
        }
        return false;
    }

    // ¿Esta canción está en pausa, o bajando para pausarse? (si la pelea dura menos que el fundido, aún no llegó a pausarse)
    private static boolean isPaused(Track t) {
        if (paused.containsKey(t.id())) {
            return true;
        }
        for (MusicInstance m : pausing) {
            if (m.track.id().equals(t.id())) {
                return true;
            }
        }
        return false;
    }

    // Reanuda el tema en pausa que valga aquí (con fundido de entrada). True si lo hizo
    private static boolean resumePaused(Minecraft mc, Situation situation, List<Track> candidates, float fadeInSeconds) {
        for (Track t : candidates) {
            if (isPaused(t)) {
                return resumeTrack(mc, situation, t, fadeInSeconds);
            }
        }
        return false;
    }

    // Reanuda ESTA canción donde quedó: si aún estaba bajando para pausarse, vuelve a subir sin cortarse; si ya estaba pausada, se
    // reanuda su canal. True si lo hizo
    private static boolean resumeTrack(Minecraft mc, Situation situation, Track t, float fadeInSeconds) {
        MusicInstance instance = null;
        Iterator<MusicInstance> it = pausing.iterator();
        while (it.hasNext()) {
            MusicInstance m = it.next();
            if (m.track.id().equals(t.id())) {
                it.remove();
                if (mc.getSoundManager().isActive(m)) {
                    instance = m;
                }
            }
        }
        if (instance == null) {
            Paused p = paused.remove(t.id());
            if (p == null) {
                return false;
            }
            if (!mc.getSoundManager().isActive(p.instance()) || !ChannelControl.unpause(p.instance())) {
                mc.getSoundManager().stop(p.instance());
                return false;
            }
            instance = p.instance();
        }
        instance.resumeFade(fadeInSeconds);
        ChannelControl.logOffset(instance, "Resumed");
        current = instance;
        ArrayDeque<String> last = recent.computeIfAbsent(situation, s -> new ArrayDeque<>());
        last.addLast(t.id());
        while (last.size() > NO_REPEAT) {
            last.removeFirst();
        }
        NowPlayingToast.show(mc, t);
        return true;
    }

    private static void releasePaused(SoundManager sounds) {
        for (MusicInstance m : pausing) {
            sounds.stop(m);
        }
        pausing.clear();
        for (Paused p : paused.values()) {
            sounds.stop(p.instance());
        }
        paused.clear();
    }

    // El motor de sonido acaba de reiniciarse (recargar recursos con F3+T, cambiar de altavoces o de idioma): Minecraft ha cortado todos los
    // sonidos. La canción cortada no cuenta como terminada (dejaba hasta 2 minutos y medio de silencio): enseguida empieza otra
    static void onSoundEngineReload() {
        pausing.clear();
        paused.clear();
        fadingOut.clear();
        records.clear();
        chosen = null;
        userPaused = false;
        if (current != null) {
            silenceUntil = ticks + (current.isFadingOut() ? randomPauseTicks() : 20);
            current = null;
        }
    }

    private static void stopEverything(SoundManager sounds) {
        releasePaused(sounds);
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
        // (con la opción "Mezclar con la música de Minecraft" no se silencia: suenan las dos)
        if (talesOwnsMenu(Minecraft.getInstance()) && !talesMusicScreen(Minecraft.getInstance())) {
            return;
        }
        if ((handling && !Config.PLAY_WITH_VANILLA.get()) || talesMusicScreen(Minecraft.getInstance())) {
            event.setMusic(null);
        }
    }

    // ¿Está abierta una pantalla de Comfy's Tales que pone su propia música? (por nombre de clase: este mod no depende de Tales)
    static boolean talesMusicScreen(Minecraft mc) {
        if (mc.screen == null) {
            return false;
        }
        String name = mc.screen.getClass().getName();
        return name.startsWith("com.comfyghoster.comfystales.") && (name.endsWith("CharacterScreen") || name.endsWith("RaceScreen"));
    }

    // ¿Estamos en el menú principal (sin mundo) con Comfy's Tales, que pone allí su propio tema?
    static boolean talesOwnsMenu(Minecraft mc) {
        return mc.level == null && net.neoforged.fml.ModList.get() != null && net.neoforged.fml.ModList.get().isLoaded("comfystales");
    }

    // --- Tocadiscos ---
    @SubscribeEvent
    static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound != null && sound.getSource() == SoundSource.RECORDS && isDisc(sound)) {
            records.add(sound);
        }
    }

    // ¿Es un disco? Los de Minecraft se llaman "music_disc..."; los de otros mods y packs pueden llamarse de cualquier forma: se buscan en la
    // lista de canciones de tocadiscos del mundo. (Los bloques musicales y los cuernos usan la misma categoría de sonido y no cuentan)
    private static boolean isDisc(SoundInstance sound) {
        net.minecraft.resources.ResourceLocation id = sound.getLocation();
        if (id.getPath().contains("music_disc")) {
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || id.getPath().startsWith("block.note_block") || id.getPath().startsWith("item.goat_horn")) {
            return false;
        }
        return mc.level.registryAccess().registry(Registries.JUKEBOX_SONG)
                .map(songs -> songs.stream().anyMatch(song -> song.soundEvent().value().getLocation().equals(id))).orElse(false);
    }

    private static boolean jukeboxPlaying(Minecraft mc, SoundManager sounds) {
        // Con los tocadiscos a volumen 0 Minecraft suelta el disco pero sigue diciendo que suena: la música no volvía nunca a ese sitio
        if (mc.options.getSoundSourceVolume(SoundSource.RECORDS) <= 0.0f) {
            records.clear();
            return false;
        }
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

    // PARA OTROS MODS (Comfy's Companions lo lee por reflexión): ¿suena ahora una canción para descansar (invitesRest)?
    // Mientras suena, Asha puede sentarse a tu lado si te quedas quieto escuchándola
    public static boolean restInviteActive() {
        return current != null && current.track.invitesRest() && !current.isFadingOut();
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

    // Solo para las pruebas (DevMusicTest): apaga lo que suena y deja un silencio de estos segundos
    static String devLooping() {
        return current == null ? "-" : String.valueOf(current.isLooping());
    }

    // Solo para las pruebas: estado del canal de la canción que suena (playing/paused)
    static void devLogCurrent(String what) {
        if (current != null) {
            ChannelControl.logOffset(current, what);
        } else {
            LOGGER.debug("[Comfy's Melodies] {}: nothing playing", what);
        }
    }

    static void devSilence(int seconds) {
        fadeOutCurrent(1.0f);
        silenceUntil = ticks + seconds * 20L;
    }

    // Solo para las pruebas (DevMusicTest): pone YA una canción concreta de día
    static void devPlay(String id) {
        Minecraft mc = Minecraft.getInstance();
        List<Track> here = mc.level != null && mc.player != null
                ? TrackLibrary.INSTANCE.candidates(Situation.DAY, mc.level.getBiome(mc.player.blockPosition())) : List.of();
        for (Track t : here) {
            if (t.id().equals(id)) {
                if (current != null) {
                    current.fadeOut(0.3f);
                }
                MusicInstance instance = new MusicInstance(t, 0.5f);
                mc.getSoundManager().play(instance);
                current = instance;
                active = Situation.DAY;
                activeIds = idsOf(here);
                return;
            }
        }
        LOGGER.warn("[Comfy's Melodies] devPlay: no day track '{}'", id);
    }

    public static void force(@Nullable Situation situation) {
        forced = situation;
    }

    // Lo que enseña /melodies info, una línea por dato
    public static List<Component> describeLines() {
        Minecraft mc = Minecraft.getInstance();
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("comfysmelodies.info.tracks", TrackLibrary.INSTANCE.size()));
        String detected = SituationDetector.detect(mc).stream().map(Situation::id).collect(java.util.stream.Collectors.joining(", "));
        out.add(forced == null ? Component.translatable("comfysmelodies.info.detected", detected)
                : Component.translatable("comfysmelodies.info.detected_forced", detected, forced.id()));
        out.add(Component.translatable("comfysmelodies.info.situation",
                active == null ? Component.translatable("comfysmelodies.info.none") : Component.literal(active.id())));
        out.add(SituationDetector.describeCombat());
        if (mc.level != null && mc.player != null) {
            out.add(Component.translatable("comfysmelodies.info.biome", mc.level.getBiome(mc.player.blockPosition()).getRegisteredName()));
        }
        long limit = Config.BIOME_RESUME_MINUTES.get() * 60_000L;
        for (Paused p : paused.values()) {
            long left = Math.max(0, limit - (System.currentTimeMillis() - p.sinceMillis())) / 1000;
            out.add(Component.translatable("comfysmelodies.info.paused", p.instance().track.title(), left / 60, left % 60));
        }
        if (current != null) {
            out.add(Component.translatable(current == chosen ? "comfysmelodies.info.track_chosen" : "comfysmelodies.info.track",
                    current.track.title(), current.track.id()));
        } else if (active != null) {
            out.add(Component.translatable("comfysmelodies.info.silence", Math.max(0, silenceUntil - ticks) / 20));
        }
        return out;
    }

    // Lo mismo en un solo texto (para el registro de las pruebas)
    static String describe() {
        return describeLines().stream().map(Component::getString).collect(java.util.stream.Collectors.joining("\n"));
    }
}
