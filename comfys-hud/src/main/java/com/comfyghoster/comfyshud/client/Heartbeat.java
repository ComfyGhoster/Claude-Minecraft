package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

// LATIDOS DEL CORAZÓN CON POCA VIDA: con menos de la mitad de la vida se oye un "lub-dub" grave (comfyshud:heartbeat, sintetizado),
// más FUERTE y algo más RÁPIDO cuanta menos vida queda (de 60 a 115 pulsaciones por minuto). Usa el mismo umbral que la viñeta roja
// (LowHealthVignette.danger) y le marca el ritmo: la viñeta late a la vez que se oye.
// Se calla al curarse (no empieza otro latido), al morir y en el menú de pausa (se corta el que sonaba). Opción: lowHealthHeartbeat.
// Va por fotogramas (no por ticks del juego, que son 20 por segundo) para que el ritmo sea regular
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class Heartbeat {
    // (se busca por su nombre en sounds.json, sin registrarlo: ver ComfysHud)
    private static final ResourceLocation SOUND = ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "heartbeat");
    // Por debajo de este peligro no suena (justo al bajar de la mitad de la vida sería casi inaudible y solo molestaría)
    private static final float MIN_DANGER = 0.04f;
    // Dónde cae el segundo golpe ("dub") dentro del sonido, en segundos (sounds/heartbeat.ogg: "lub" a los 0 s y "dub" a los 0,26 s)
    private static final float DUB_SECONDS = 0.26f;

    // El peligro que se usa (va detrás del real, para que el ritmo no salte), el ritmo actual y la fase del latido (0 a 1)
    private static float level;
    private static float bpm = 60.0f;
    private static float phase;
    private static long lastNanos;
    // El latido que está sonando (para cortarlo al morir o al pausar)
    private static SoundInstance playing;

    private Heartbeat() {
    }

    // Fase del latido (0 = suena el "lub"): la viñeta la usa para latir a la vez
    public static float phase() {
        return phase;
    }

    // Fase en la que llega el "dub" (depende del ritmo: más rápido, más tarde dentro del ciclo)
    public static float dubPhase() {
        return Math.min(0.5f, DUB_SECONDS * bpm / 60.0f);
    }

    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.0f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        LocalPlayer player = mc.player;
        boolean alive = player != null && mc.level != null && player.isAlive() && !player.isCreative() && !player.isSpectator();
        // En pausa (el menú de Esc, o el juego parado): nada suena y el ritmo se queda donde estaba
        if (mc.isPaused() || mc.screen instanceof PauseScreen) {
            stop();
            return;
        }
        if (!alive) {
            // Muerto (o sin mundo): se corta en seco y se olvida el ritmo
            stop();
            level = 0.0f;
            phase = 0.0f;
            return;
        }
        // (también al quedarse sin aire bajo el agua)
        float target = Math.max(LowHealthVignette.danger(player), LowAir.danger());
        // Sube deprisa (al recibir daño se nota enseguida) y baja más despacio (al curarte se calma poco a poco)
        level += (target - level) * Math.min(1.0f, dt * (target > level ? 3.0f : 1.2f));
        if (level < 0.005f) {
            level = 0.0f;
            // (así el primer latido suena nada más empezar el peligro, sin esperar un ciclo entero)
            phase = 0.999f;
            return;
        }
        bpm = 60.0f + 55.0f * level;
        phase += dt * bpm / 60.0f;
        if (phase < 1.0f) {
            return;
        }
        phase -= (float) Math.floor(phase);
        // Un latido nuevo: solo si sigue habiendo peligro de verdad (curado = ya no empieza otro) y la opción está activada
        if (target >= MIN_DANGER && Config.SPEC.isLoaded() && Config.LOW_HEALTH_HEARTBEAT.get()) {
            float volume = Mth.clamp(0.18f + 0.82f * (float) Math.pow(level, 0.8), 0.0f, 1.0f);
            float pitch = 1.0f + 0.06f * level;
            // Sin posición (relativo a ti y sin atenuación): se oye "dentro de la cabeza". Categoría Jugadores (su volumen lo regula)
            playing = new SimpleSoundInstance(SOUND, SoundSource.PLAYERS, volume, pitch,
                    SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true);
            mc.getSoundManager().play(playing);
        }
    }

    private static void stop() {
        if (playing != null) {
            Minecraft.getInstance().getSoundManager().stop(playing);
            playing = null;
        }
    }
}
