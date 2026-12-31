package com.comfyghoster.comfyscompanions;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.network.PacketDistributor;

// Reproduce las voces (solo servidor): lo que grita el jugador al dar una orden y lo que dice Asha.
// El sonido va ligado a quien habla (el jugador o Asha), así la voz le sigue y los mods de sonido (Sound Physics Remastered)
// le aplican el eco del entorno.
//
// Para no oír dos voces a la vez: lo que grita el jugador siempre suena al momento (y corta la frase de Asha que estuviera
// sonando), y las frases de Asha esperan su turno en una cola hasta que acaba la voz del jugador y la anterior de Asha.
// Algunas frases de Asha pueden sonar a la vez que otras (AshaLine.overlap: gritos de dolor, avisos urgentes...) y otras son
// charla de relleno que se descarta si ya suena algo (AshaLine.ambient)
public final class CompanionVoice {
    // Ticks mínimos entre dos frases del mismo jugador (1,5 s), para que no se pisen si pulsa la tecla muchas veces
    private static final int COOLDOWN_TICKS = 30;
    // Pausa (ticks) entre una frase de Asha y la siguiente de la cola
    private static final int GAP_TICKS = 8;
    // Cuántas frases como máximo esperan en la cola, y cuánto (ticks) aguantan esperando antes de descartarse
    private static final int QUEUE_MAX = 3;
    private static final int QUEUE_EXPIRE_TICKS = 160;
    // Volumen de las frases de Asha: más de 1 solo amplía hasta dónde se oyen (2 = 32 bloques), no las hace más fuertes
    private static final float ASHA_VOLUME = 2.0f;

    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<UUID, Long> LAST_SPOKEN = new HashMap<>();
    // Última variante que sonó de cada frase (por jugador), para no repetir la misma dos veces seguidas
    private static final Map<UUID, Map<Voice, Integer>> LAST_VARIANT = new HashMap<>();

    // El estado de voz de cada jugador respecto a su Asha
    private static final class AshaState {
        long busyUntil;                       // hasta cuándo suena una frase suya (sin overlap)
        long playerBusyUntil;                 // hasta cuándo suena lo que grita el jugador
        ResourceLocation currentSound;        // el sonido de la frase en curso (para cortarlo)
        final Deque<Pending> queue = new ArrayDeque<>();
        final Map<AshaLine, Integer> lastVariant = new EnumMap<>(AshaLine.class);
    }

    private record Pending(UUID asha, AshaLine line, long since) {
    }

    private static final Map<UUID, AshaState> STATES = new HashMap<>();

    private CompanionVoice() {
    }

    private static AshaState state(UUID player) {
        return STATES.computeIfAbsent(player, id -> new AshaState());
    }

    public static void speak(ServerPlayer player, Voice voice) {
        long now = player.serverLevel().getGameTime();
        Long last = LAST_SPOKEN.get(player.getUUID());
        if (last != null && now - last < COOLDOWN_TICKS) {
            return;
        }
        LAST_SPOKEN.put(player.getUUID(), now);

        Map<Voice, Integer> lastVariants = LAST_VARIANT.computeIfAbsent(player.getUUID(), id -> new EnumMap<>(Voice.class));
        int count = voice.variants();
        int index = RANDOM.nextInt(count);
        Integer previous = lastVariants.get(voice);
        if (count > 1 && previous != null && index == previous) {
            index = (index + 1 + RANDOM.nextInt(count - 1)) % count;
        }
        lastVariants.put(voice, index);

        // Lo que grita el jugador manda: Asha se calla (si hablaba, se corta) y su cola espera a que acabe
        AshaState asha = state(player.getUUID());
        float seconds = ModSounds.duration(voice.durationKey(index + 1));
        asha.playerBusyUntil = now + (long) Math.ceil((seconds > 0.0f ? seconds : 2.0f) * 20.0f) + 4;
        if (asha.currentSound != null && now < asha.busyUntil) {
            player.connection.send(new ClientboundStopSoundPacket(asha.currentSound, SoundSource.VOICE));
            asha.busyUntil = now;
            asha.currentSound = null;
        }

        // Categoría VOICE (voz): la misma que usa Comfy's Thoughts, así el deslizador "Voz y habla" la controla.
        // El sonido va LIGADO al jugador (no a un punto fijo): el cliente lo reproduce siguiéndolo, así al correr la voz no se
        // queda atrás ni suena lejana. Al ser un sonido posicional normal, Sound Physics Remastered le aplica reverb y
        // oclusión según el entorno (cuevas, etc.)
        player.level().playSound(null, player, ModSounds.get(voice, index), SoundSource.VOICE, 1.0f, 1.0f);
        PacketDistributor.sendToPlayer(player, new VoicePayload(voice.ordinal(), index + 1));
    }

    // Aviso sin voz: "Parece que Asha no está cerca". Con la misma pausa que las frases
    public static void notifyNotNearby(ServerPlayer player) {
        long now = player.serverLevel().getGameTime();
        Long last = LAST_SPOKEN.get(player.getUUID());
        if (last != null && now - last < COOLDOWN_TICKS) {
            return;
        }
        LAST_SPOKEN.put(player.getUUID(), now);
        PacketDistributor.sendToPlayer(player, new NoticePayload(NoticePayload.NOT_NEARBY));
    }

    // Una frase de Asha, dirigida a su dueño. Suena al momento si no habla nadie; si no, espera su turno en la cola (salvo las
    // que pueden solaparse, que suenan ya, y las de relleno, que se descartan). Devuelve true si se dijo o quedó en la cola
    public static boolean sayAsha(CompanionEntity asha, ServerPlayer owner, AshaLine line) {
        return sayAsha(asha, owner, line, 0);
    }

    // "skipVariant" (1, 2, 3...) es una variante que NO puede salir esta vez (0 = ninguna). Solo vale para las frases que suenan
    // en el acto o se descartan (ambientales): las que esperan en la cola no recuerdan la restricción
    public static boolean sayAsha(CompanionEntity asha, ServerPlayer owner, AshaLine line, int skipVariant) {
        long now = owner.serverLevel().getGameTime();
        AshaState state = state(owner.getUUID());
        if (line.overlap()) {
            playNow(state, asha, owner, line, now, skipVariant);
            return true;
        }
        boolean busy = now < state.busyUntil || now < state.playerBusyUntil;
        if (!busy && state.queue.isEmpty()) {
            playNow(state, asha, owner, line, now, skipVariant);
            return true;
        }
        if (line.ambient()) {
            return false;
        }
        for (Pending pending : state.queue) {
            if (pending.line() == line) {
                return true;
            }
        }
        if (state.queue.size() >= QUEUE_MAX) {
            return false;
        }
        state.queue.add(new Pending(asha.getUUID(), line, now));
        return true;
    }

    private static void playNow(AshaState state, CompanionEntity asha, ServerPlayer owner, AshaLine line, long now) {
        playNow(state, asha, owner, line, now, 0);
    }

    private static void playNow(AshaState state, CompanionEntity asha, ServerPlayer owner, AshaLine line, long now, int skipVariant) {
        int count = line.variants();
        int variant = 1 + RANDOM.nextInt(count);
        Integer last = state.lastVariant.get(line);
        if (count > 1 && last != null && last == variant) {
            variant = 1 + (variant % count);
        }
        // Salta la variante prohibida (y, si coincide con la anterior, la siguiente)
        if (count > 1 && variant == skipVariant) {
            variant = 1 + (variant % count);
        }
        state.lastVariant.put(line, variant);
        ComfysCompanions.LOGGER.debug("[Asha] says {}.{}", line.name(), variant);

        float duration = ModSounds.duration(line.durationKey(variant));
        boolean hasAudio = duration > 0.0f;
        ResourceLocation sound = null;
        if (hasAudio) {
            // Ligado a Asha: sale de ella, la sigue y le llega el eco del entorno
            var event = ModSounds.get(line, variant - 1);
            sound = event.getLocation();
            asha.level().playSound(null, asha, event, SoundSource.VOICE, ASHA_VOLUME, 1.0f);
        }
        PacketDistributor.sendToPlayer(owner, new AshaLinePayload(line.ordinal(), variant));
        if (!line.overlap()) {
            float seconds = hasAudio ? duration : 2.5f;
            state.busyUntil = now + (long) Math.ceil(seconds * 20.0f) + GAP_TICKS;
            state.currentSound = sound;
        }
    }

    // Cada tick del servidor: saca la siguiente frase de la cola cuando ya no suena nada
    public static void tick(MinecraftServer server) {
        if (STATES.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, AshaState> entry : STATES.entrySet()) {
            AshaState state = entry.getValue();
            if (state.queue.isEmpty()) {
                continue;
            }
            ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
            if (owner == null) {
                state.queue.clear();
                continue;
            }
            long now = owner.serverLevel().getGameTime();
            state.queue.removeIf(pending -> now - pending.since() > QUEUE_EXPIRE_TICKS);
            if (state.queue.isEmpty() || now < state.busyUntil || now < state.playerBusyUntil) {
                continue;
            }
            Pending next = state.queue.poll();
            CompanionEntity asha = CompanionManager.findLoaded(server, next.asha());
            if (asha != null && !asha.isRemoved()) {
                playNow(state, asha, owner, next.line(), now);
            }
        }
    }

    public static void forget(UUID player) {
        STATES.remove(player);
        LAST_SPOKEN.remove(player);
        LAST_VARIANT.remove(player);
    }
}
