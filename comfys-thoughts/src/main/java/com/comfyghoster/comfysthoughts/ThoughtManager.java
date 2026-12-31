package com.comfyghoster.comfysthoughts;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

// El "director": decide si un pensamiento suena o no (probabilidad, pausas, que no se pisen dos a la vez),
// elige la variante, reproduce el audio y avisa a los efectos (ThoughtFx) de cuándo empieza y termina.
// Solo existe en el cliente.
public final class ThoughtManager {
    private static final RandomSource RANDOM = RandomSource.create();

    // La variante del amanecer que dice que le vendría bien dormir (dawn.2)
    private static final int DAWN_SLEEPY = 1;

    // Última variante que sonó de cada pensamiento (para no repetir la misma dos veces seguidas)
    private static final Map<Thought, Integer> LAST_VARIANT = new EnumMap<>(Thought.class);
    // Tick de juego hasta el que cada pensamiento está en pausa
    private static final Map<Thought, Long> COOLDOWN_UNTIL = new EnumMap<>(Thought.class);

    // Ticks de juego transcurridos con el mundo en marcha (no cuenta la pausa)
    private static long ticks;
    private static long globalCooldownUntil;
    // Hasta qué tick no puede empezar ningún pensamiento porque el jugador está dando una orden con la voz (ver yieldTo)
    private static long silencedUntil;
    // Lo mismo pero cuando habla Asha: solo bloquea los pensamientos normales, no la herramienta rota (ver yieldSoft)
    private static long softSilencedUntil;

    private static Session current;
    // Pensamiento que sonará dentro de unos ticks (por ejemplo, tras el gruñido de dolor de una caída)
    private static Thought pending;
    private static long pendingAtTick;
    private static int pendingRetries;
    // Cuántas veces se reintenta un pensamiento aplazado si aún habla otro (20 x 5 ticks = 5 s) antes de descartarlo
    private static final int PENDING_MAX_RETRIES = 20;

    // Pensamiento solo de texto pedido por otro mod (ThoughtsApi.showText): cuándo se quita, y uno en espera si sonaba otro
    private static long textOnlyEndsAt = -1;
    private static net.minecraft.network.chat.Component pendingText;
    private static int pendingTextTicks;
    private static long pendingTextExpires;

    private ThoughtManager() {
    }

    public static void showText(net.minecraft.network.chat.Component text, int durationTicks) {
        if (current != null) {
            // Suena un pensamiento con voz: el texto espera a que acabe (como mucho 10 s; luego ya no tendría sentido)
            pendingText = text;
            pendingTextTicks = durationTicks;
            pendingTextExpires = ticks + 200;
            return;
        }
        startText(text, durationTicks);
    }

    private static void startText(net.minecraft.network.chat.Component text, int durationTicks) {
        ThoughtFx.beginText(text);
        textOnlyEndsAt = ticks + Math.max(20, durationTicks);
    }

    // Pensamiento que está sonando ahora mismo
    private static final class Session {
        final Thought thought;
        final HeadSoundInstance sound;
        long age;
        boolean seenActive;

        Session(Thought thought, HeadSoundInstance sound) {
            this.thought = thought;
            this.sound = sound;
        }
    }

    public static long ticks() {
        return ticks;
    }

    // True si ahora mismo está sonando un pensamiento de esa situación
    public static boolean isSpeaking(Thought thought) {
        return current != null && current.thought == thought;
    }

    // La voz que está sonando, o null: el Mixin del motor de sonido la mantiene pegada al oído
    @javax.annotation.Nullable
    public static HeadSoundInstance currentVoice() {
        return current == null ? null : current.sound;
    }

    // Se llama cada tick del cliente: detecta cuándo termina el audio y lanza los pensamientos aplazados
    public static void tick(Minecraft mc) {
        if (mc.isPaused()) {
            // En las cinemáticas de Comfy's Cinematics el juego está en pausa pero la voz suena: si acaba, el subtítulo y los efectos también
            if (current != null && current.sound.finished()) {
                finishCurrent();
            }
            return;
        }
        ticks++;
        if (current != null) {
            current.age++;
            boolean active = mc.getSoundManager().isActive(current.sound);
            current.seenActive |= active;
            // Termina cuando el audio acaba. Los otros dos casos son salvavidas: nunca llegó a sonar, o se atascó
            if ((current.seenActive && !active) || (!current.seenActive && current.age > 30) || current.age > 600) {
                finishCurrent();
            }
        }
        // Texto sin voz: se quita al cumplir su tiempo (si no lo ha sustituido un pensamiento con voz)
        if (textOnlyEndsAt >= 0 && ticks >= textOnlyEndsAt) {
            textOnlyEndsAt = -1;
            if (current == null) {
                ThoughtFx.end();
            }
        }
        if (pendingText != null && current == null) {
            if (ticks <= pendingTextExpires) {
                startText(pendingText, pendingTextTicks);
            }
            pendingText = null;
        }
        // Un pensamiento aplazado se descarta si mientras tanto el jugador empezó a hablar él mismo
        if (pending != null && ticks < silencedUntil) {
            pending = null;
        }
        if (pending != null && ticks >= pendingAtTick) {
            Thought thought = pending;
            if (canStart(thought)) {
                pending = null;
                play(mc, thought);
            } else if (++pendingRetries > PENDING_MAX_RETRIES) {
                pending = null;
            } else {
                // Aún habla otro pensamiento (por ejemplo, el grito de combate al matar): se reintenta enseguida
                pendingAtTick = ticks + 5;
            }
        }
    }

    // Pide que suene un pensamiento con su probabilidad normal del config
    public static boolean trigger(Thought thought, int delayTicks) {
        return trigger(thought, delayTicks, Config.chance(thought));
    }

    // Pide que suene un pensamiento. Comprueba las reglas en este orden: ¿ya hay otro hablando?, ¿pausa general?,
    // ¿pausa de este pensamiento?, y por último tira el dado de la probabilidad.
    // Devuelve true si va a sonar (o ya está sonando), false si no.
    public static boolean trigger(Thought thought, int delayTicks, double chance) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.isSpectator()) {
            return false;
        }
        // Mientras el jugador da una orden con la voz (Comfy's Companions) no se piensa nada, ni siquiera la herramienta rota
        if (ticks < silencedUntil) {
            return false;
        }
        // Mientras habla Asha callan los pensamientos normales, pero la herramienta rota pasa siempre
        if (ticks < softSilencedUntil && !thought.interrupts()) {
            return false;
        }
        // Un pensamiento aplazado bloquea a los demás, salvo la herramienta rota, que pasa por encima de todo
        if (thought.interrupts()) {
            pending = null;
        }
        if (pending != null || !canStart(thought)) {
            return false;
        }
        if (ticks < COOLDOWN_UNTIL.getOrDefault(thought, 0L)) {
            return false;
        }
        // La pausa de este pensamiento empieza aunque el dado diga "no": así una situación que se mantiene
        // (un creeper al lado, una cueva oscura) no vuelve a tirar el dado en cada tick
        COOLDOWN_UNTIL.put(thought, ticks + cooldownTicks(thought));
        if (RANDOM.nextDouble() >= chance) {
            return false;
        }
        if (delayTicks > 0) {
            pending = thought;
            pendingAtTick = ticks + delayTicks;
            pendingRetries = 0;
            return true;
        }
        return play(mc, thought);
    }

    // Para el comando de pruebas /thought: suena ya, sin tirar el dado ni respetar pausas (corta lo que esté sonando)
    public static boolean force(Thought thought) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return false;
        }
        pending = null;
        return play(mc, thought);
    }

    // Para las cinemáticas de Comfy's Cinematics: suena siempre, salvo que el jugador haya apagado esa frase (probabilidad a 0)
    static void forceUnlessOff(Thought thought) {
        if (Config.chance(thought) > 0) {
            force(thought);
        }
    }

    // Otro mod (Comfy's Companions) avisa de que el jugador está gritando una orden: es algo que hace él mismo y tiene
    // prioridad sobre cualquier pensamiento. Corta el pensamiento que suene (audio y subtítulo, en seco), descarta el
    // aplazado y no deja empezar ninguno nuevo durante "blockTicks" ticks
    public static void yieldTo(int blockTicks) {
        Minecraft mc = Minecraft.getInstance();
        pending = null;
        silencedUntil = Math.max(silencedUntil, ticks + Math.max(0, blockTicks));
        if (current != null) {
            mc.getSoundManager().stop(current.sound);
            finishCurrent();
            ThoughtFx.cutText();
        }
    }

    // Lo mismo pero "suave", para cuando habla otro personaje (Asha): NUNCA corta lo que el jugador está diciendo, y la
    // herramienta rota ("damn") sigue sonando siempre. Solo evita que empiecen pensamientos normales mientras ella habla
    public static void yieldSoft(int blockTicks) {
        softSilencedUntil = Math.max(softSilencedUntil, ticks + Math.max(0, blockTicks));
        if (pending != null && !pending.interrupts()) {
            pending = null;
        }
    }

    // El aviso del servidor de que se te ha roto una herramienta
    public static void onToolBroken() {
        trigger(Thought.TOOL_BROKEN, 0);
    }

    // El aviso del servidor de que has matado a un enemigo. Con un retraso de ~1 s para que no se pise con el grito
    // de combate del último golpe ni con el sonido de la muerte
    public static void onEnemyKilled() {
        trigger(Thought.KILL, 24);
    }

    private static boolean canStart(Thought thought) {
        if (current != null && !thought.interrupts()) {
            return false;
        }
        return thought.ignoresGlobalCooldown() || ticks >= globalCooldownUntil;
    }

    private static int cooldownTicks(Thought thought) {
        int seconds = switch (thought) {
            case DIAMOND -> Config.DIAMOND_COOLDOWN_SECONDS.get();
            case COMBAT -> Config.COMBAT_COOLDOWN_SECONDS.get();
            default -> thought.cooldownSeconds();
        };
        return seconds * 20;
    }

    // ¿Tiene voz tu personaje? (Comfy's Tales: una mujer aún no tiene voz grabada; mientras, sus pensamientos con voz no suenan)
    private static boolean voiced = true;

    static void setVoiced(boolean value) {
        voiced = value;
    }

    // El texto de la frase que suena ahora (para que Comfy's Tales mueva la boca del personaje), o null si no suena ninguna
    private static String speakingText;

    static String speakingText() {
        Minecraft mc = Minecraft.getInstance();
        if (current == null || !mc.getSoundManager().isActive(current.sound)) {
            return null;
        }
        return speakingText;
    }

    private static boolean play(Minecraft mc, Thought thought) {
        if (!voiced) {
            return false;
        }
        // La herramienta rota corta lo que se esté diciendo
        if (current != null) {
            mc.getSoundManager().stop(current.sound);
            finishCurrent();
        }

        int count = thought.variants();
        int index = RANDOM.nextInt(count);
        Integer last = LAST_VARIANT.get(thought);
        if (count > 1 && last != null && index == last) {
            index = (index + 1 + RANDOM.nextInt(count - 1)) % count;
        }
        // Recién levantado de la cama no se queja de que le hace falta dormir: dice una de las otras dos, la que no sonó la última vez
        if (thought == Thought.DAWN && index == DAWN_SLEEPY && ThoughtTriggers.justSlept()) {
            index = last != null && last == 0 ? 2 : 0;
        }
        LAST_VARIANT.put(thought, index);

        // Sonido posicional pegado a la cámara (lo sigue en cada fotograma): así Sound Physics Remastered y similares le
        // aplican el reverb y la oclusión del entorno. Va en la categoría VOICE (voz), la única que NO se baja cuando habla
        // el personaje
        SoundEvent event = ModSounds.get(thought, index);
        HeadSoundInstance sound = new HeadSoundInstance(event, Config.VOLUME.get().floatValue());
        mc.getSoundManager().play(sound);

        // Si el motor de sonido lo ha descartado (volumen a cero...), no hay efectos ni texto
        if (!mc.getSoundManager().isActive(sound)) {
            return false;
        }
        current = new Session(thought, sound);
        speakingText = net.minecraft.network.chat.Component.translatable(thought.subtitleKey(index + 1)).getString();
        textOnlyEndsAt = -1; // un pensamiento con voz sustituye al texto sin voz que hubiera
        ThoughtFx.begin(thought, thought.subtitleKey(index + 1));
        return true;
    }

    private static void finishCurrent() {
        Thought finished = current.thought;
        current = null;
        // Solo los pensamientos "de cine" inician la pausa general: una frase de combate no debe bloquear, por ejemplo,
        // el aviso de vida baja en plena pelea
        if (finished.cinematic()) {
            globalCooldownUntil = ticks + Config.GLOBAL_COOLDOWN_SECONDS.get() * 20L;
        }
        ThoughtFx.end();
        // Tras una frase de "oscuridad" se queda a la espera de que pongas una luz (cuarta pared)
        if (finished == Thought.DARK) {
            ThoughtTriggers.onDarkSpoken();
        }
    }

    // Al entrar o salir de un mundo se borra todo
    public static void reset() {
        Minecraft mc = Minecraft.getInstance();
        if (current != null) {
            mc.getSoundManager().stop(current.sound);
            current = null;
        }
        pending = null;
        pendingText = null;
        textOnlyEndsAt = -1;
        COOLDOWN_UNTIL.clear();
        globalCooldownUntil = 0;
        silencedUntil = 0;
        softSilencedUntil = 0;
        ticks = 0;
        ThoughtFx.reset();
    }
}
