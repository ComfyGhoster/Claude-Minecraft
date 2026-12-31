package com.comfyghoster.comfysvoice;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

// Prepara un "evento de sonido" por cada variante de cada combinación de voz y acción
// (voice.male.attack.1, voice.male.attack.2, voice.female.jump.1...).
// Qué archivo .ogg suena en cada uno se decide en assets/comfysvoice/sounds.json.
// NO se apuntan en el registro del juego: NeoForge compara ese registro al entrar a un servidor y echa a quien no tenga los mismos sonidos.
// Sin registrar, el servidor manda el NOMBRE del sonido: quien tiene el mod lo oye y quien no lo tiene puede jugar igual, sin oírlo
public final class ModSounds {
    private static final Map<VoiceType, Map<VoiceAction, List<SoundEvent>>> VOICE_SOUNDS = new EnumMap<>(VoiceType.class);

    static {
        for (VoiceType voice : VoiceType.values()) {
            // "Sin voz" no tiene sonidos
            if (voice == VoiceType.NONE) {
                continue;
            }
            Map<VoiceAction, List<SoundEvent>> byAction = new EnumMap<>(VoiceAction.class);
            for (VoiceAction action : VoiceAction.values()) {
                List<SoundEvent> variants = new ArrayList<>();
                for (int i = 1; i <= variantCount(voice, action); i++) {
                    String name = "voice." + voice.getSerializedName() + "." + action.id() + "." + i;
                    variants.add(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ComfysVoice.MODID, name)));
                }
                byAction.put(action, variants);
            }
            VOICE_SOUNDS.put(voice, byAction);
        }
    }

    private ModSounds() {
    }

    // Cuántos sonidos distintos hay para esa voz y acción. Si añades archivos .ogg nuevos,
    // sube el número aquí y añade la entrada correspondiente en sounds.json
    private static int variantCount(VoiceType voice, VoiceAction action) {
        return switch (voice) {
            case MALE -> switch (action) {
                case ATTACK -> 4;
                case JUMP -> 4;
                case JUMP_HIGH -> 3;
                case PANT -> 4;
                case RECOVER -> 4;
                case HURT -> 6;
                case HURT_HEAVY -> 4;
                case FALL -> 5;
                case DEATH -> 4;
                case DROWN -> 4;
                case GASP -> 3;
                case EAT -> 7;
                case YAWN -> 1;
                case COLD -> 4;
                case BURN -> 6;
                case PROJECTILE_NEAR -> 3;
                case PROJECTILE_FAR -> 3;
                case HUNGER -> 4;
                case THROW_POTION -> 4;
                case HARD_LANDING -> 3;
                case SPIN -> 3;
                case GREAT_SPIN -> 3;
            };
            // La voz femenina aún no tiene sonidos propios: solo ataque y salto de prueba (vanilla)
            case FEMALE -> action == VoiceAction.ATTACK || action == VoiceAction.JUMP ? 1 : 0;
            default -> 0;
        };
    }

    // Duración (en segundos) de cada sonido, leída de comfysvoice_durations.json: voz -> acción -> [duración de cada variante].
    // La generé midiendo los .ogg; si añades o cambias audios hay que volver a medirlos
    private static final Map<String, Map<String, double[]>> DURATIONS = loadDurations();

    private static Map<String, Map<String, double[]>> loadDurations() {
        Map<String, Map<String, double[]>> result = new java.util.HashMap<>();
        try (java.io.InputStream in = ModSounds.class.getResourceAsStream("/comfysvoice_durations.json")) {
            if (in == null) {
                ComfysVoice.LOGGER.warn("comfysvoice_durations.json not found; sounds will use a default duration");
                return result;
            }
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, com.google.gson.JsonElement> voice : root.entrySet()) {
                Map<String, double[]> actions = new java.util.HashMap<>();
                for (Map.Entry<String, com.google.gson.JsonElement> action : voice.getValue().getAsJsonObject().entrySet()) {
                    com.google.gson.JsonArray array = action.getValue().getAsJsonArray();
                    double[] seconds = new double[array.size()];
                    for (int i = 0; i < seconds.length; i++) {
                        seconds[i] = array.get(i).getAsDouble();
                    }
                    actions.put(action.getKey(), seconds);
                }
                result.put(voice.getKey(), actions);
            }
        } catch (Exception e) {
            ComfysVoice.LOGGER.error("Could not read comfysvoice_durations.json", e);
        }
        return result;
    }

    // Cuánto dura (en segundos) esa variante. Si no la conocemos (como los sonidos de prueba de la voz femenina) se asume 1 s
    public static double durationSeconds(VoiceType voice, VoiceAction action, int index) {
        Map<String, double[]> actions = DURATIONS.get(voice.getSerializedName());
        double[] seconds = actions == null ? null : actions.get(action.id());
        return seconds != null && index < seconds.length ? seconds[index] : 1.0;
    }

    // Cuántas variantes tiene esa voz para esa acción (0 si la voz es NONE)
    public static int count(VoiceType voice, VoiceAction action) {
        Map<VoiceAction, List<SoundEvent>> byAction = VOICE_SOUNDS.get(voice);
        return byAction == null ? 0 : byAction.get(action).size();
    }

    // True si esa voz tiene sonidos propios para TODAS las acciones (así se ofrece en /voice select; "sin voz" siempre vale)
    public static boolean isComplete(VoiceType voice) {
        if (voice == VoiceType.NONE) {
            return true;
        }
        for (VoiceAction action : VoiceAction.values()) {
            if (count(voice, action) == 0) {
                return false;
            }
        }
        return true;
    }

    // Devuelve la variante número "index" (empezando en 0)
    public static SoundEvent get(VoiceType voice, VoiceAction action, int index) {
        return VOICE_SOUNDS.get(voice).get(action).get(index);
    }
}
