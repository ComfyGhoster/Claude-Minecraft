package com.comfyghoster.comfysmelodies;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysmelodies.net.ChooseTrackPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.network.PacketDistributor;

// PARA OTROS MODS (Comfy's Tales lo usa por reflexión desde su menú de pausa, así ninguno depende del otro):
// - nowPlaying(): el título de lo que suena, o null si hay silencio
// - silencePhrase(): una frase al azar para cuando no suena nada ("Sintiendo el silencio"...)
// - library(): todas las canciones, agrupadas ({grupo, id, título}, en orden)
// - currentId(): el id de la canción que suena (o null)
// - canChoose(): si este jugador puede cambiar la música (el anfitrión o un operador)
// - choose(id): pone esa canción (para todos, si el servidor tiene Melodies). Devuelve false si no se puede
public final class MelodiesApi {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final int SILENCE_PHRASES = 6;
    // El orden de los grupos en la lista (los que no estén aquí van al final)
    private static final List<String> GROUP_ORDER = List.of("day", "forest", "swamp", "desert", "savanna", "night", "cave",
            "underwater", "nether", "end", "combat", "raid", "boss", "zombiemoon", "menu");

    private MelodiesApi() {
    }

    @Nullable
    public static Component nowPlaying() {
        Track track = MusicDirector.playingTrack();
        return track == null ? null : Component.literal(track.title());
    }

    @Nullable
    public static String currentId() {
        Track track = MusicDirector.playingTrack();
        return track == null ? null : track.id();
    }

    public static Component silencePhrase() {
        return Component.translatable("comfysmelodies.pause.silence." + RANDOM.nextInt(SILENCE_PHRASES));
    }

    public static List<String[]> library() {
        Map<String, List<String[]>> groups = new LinkedHashMap<>();
        for (String g : GROUP_ORDER) {
            groups.put(g, new ArrayList<>());
        }
        for (Track t : TrackLibrary.INSTANCE.all()) {
            groups.computeIfAbsent(groupOf(t), k -> new ArrayList<>()).add(new String[] { null, t.id(), t.title() });
        }
        List<String[]> out = new ArrayList<>();
        for (Map.Entry<String, List<String[]>> e : groups.entrySet()) {
            String label = I18n.get("comfysmelodies.group." + e.getKey());
            for (String[] row : e.getValue()) {
                row[0] = label;
                out.add(row);
            }
        }
        return out;
    }

    // El grupo de una canción: el principio de su id ("desert_..." -> desierto) si tiene nombre traducido; si no, su primera situación
    private static String groupOf(Track t) {
        int cut = t.id().indexOf('_');
        if (cut > 0) {
            String prefix = t.id().substring(0, cut);
            if (I18n.exists("comfysmelodies.group." + prefix)) {
                return prefix;
            }
        }
        return t.situations().iterator().next().id();
    }

    // Pausar o reanudar a mano la canción que suena (solo en este cliente). isMusicPaused: si está pausada así
    public static boolean isMusicPaused() {
        return MusicDirector.isUserPaused();
    }

    public static boolean toggleMusicPause() {
        return MusicDirector.toggleUserPause();
    }

    public static boolean canChoose() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        if (mc.getSingleplayerServer() != null && mc.getSingleplayerServer().isSingleplayerOwner(mc.player.getGameProfile())) {
            return true;
        }
        return mc.player.hasPermissions(2);
    }

    public static boolean choose(String id) {
        if (!canChoose() || TrackLibrary.INSTANCE.byId(id) == null) {
            return false;
        }
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        // (un id más largo de lo que cabe en el mensaje cortaría la conexión: esa canción, de un resource pack, solo suena aquí)
        if (connection != null && id.length() <= ChooseTrackPayload.MAX_ID && connection.hasChannel(ChooseTrackPayload.TYPE)) {
            // El servidor lo comprueba y avisa a todos (también a nosotros)
            PacketDistributor.sendToServer(new ChooseTrackPayload(id));
        } else {
            // Servidor sin Melodies: solo suena aquí
            MusicDirector.playChosen(id);
        }
        return true;
    }
}
