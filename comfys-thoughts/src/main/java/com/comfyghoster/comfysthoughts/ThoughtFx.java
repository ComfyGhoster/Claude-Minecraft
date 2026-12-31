package com.comfyghoster.comfysthoughts;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.phys.HitResult;

// Los efectos "de cine" que acompañan a cada pensamiento: bajar el volumen del resto de sonidos,
// la viñeta oscura en los bordes, el pequeño zoom y el texto del subtítulo.
// Cada efecto tiene una "rampa" (Ramp): un valor de 0 a 1 que sube suavemente cuando el personaje habla
// y baja suavemente cuando termina, medida en tiempo real para que no dé tirones.
public final class ThoughtFx {
    private static final Logger LOGGER = LogUtils.getLogger();

    // Segundos que tarda cada efecto en entrar y en salir
    // (el volumen baja en ~0,9 s y vuelve en ~1,8 s: antes bajaba en 0,3 s y se notaba como un golpe)
    private static final Ramp DUCK = new Ramp(0.90f, 1.80f);
    private static final Ramp VIGNETTE = new Ramp(0.60f, 1.20f);
    private static final Ramp TEXT = new Ramp(0.20f, 0.70f);
    private static final Ramp ZOOM = new Ramp(1.20f, 1.50f);

    // speaking: hay un pensamiento sonando (el texto se ve). cinematic: además lleva efectos de cine
    // (volumen, viñeta, zoom); las frases de combate solo muestran el texto
    private static boolean speaking;
    private static boolean cinematic;
    private static boolean vignetteOn;
    private static boolean zoomAllowed = true;
    private static boolean zoomOn;
    private static float zoomAmount;
    private static Component text = Component.empty();
    private static long lastNanos = System.nanoTime();

    // Multiplicador del volumen de los demás sonidos (1.0 = sin cambios, 0.25 = al 25 %).
    // Lo lee el Mixin del motor de sonido. Vale 1.0 hasta que el mundo está cargado (el config aún no se puede leer antes)
    private static volatile float duckFactor = 1.0f;
    // Igual, pero para la MÚSICA, que baja mucho menos (opción musicDuckAmount)
    private static volatile float musicDuckFactor = 1.0f;
    private static float lastPushedDuck = 1.0f;
    private static float lastPushedMusic = 1.0f;
    // Lo mínimo que se deja a los demás sonidos (no se oye). Con 0 justo, Minecraft no los baja: los CORTA, y la música no volvía
    private static final float MIN_FACTOR = 0.001f;

    private ThoughtFx() {
    }

    public static void begin(Thought thought, String subtitleKey) {
        speaking = true;
        cinematic = thought.cinematic();
        vignetteOn = thought.vignette();
        zoomOn = cinematic && thought.zoom() > 0;
        // Si aún se está quitando el zoom de la frase anterior, se deja su medida: cambiarla de golpe daría un tirón a la cámara
        if (zoomOn && ZOOM.value() < 0.01f) {
            zoomAmount = thought.zoom();
        }
        Minecraft mc = Minecraft.getInstance();
        zoomAllowed = zoomOn && mc.player != null && mc.level != null && !inCombat(mc);
        // Sin estilo propio: se dibuja con la fuente por defecto de Minecraft (y la de cualquier resource pack)
        text = Component.translatable(subtitleKey);
    }

    // Pensamiento solo de texto (lo pide otro mod): sin volumen bajado, viñeta ni zoom
    public static void beginText(Component message) {
        speaking = true;
        cinematic = false;
        vignetteOn = false;
        zoomOn = false;
        text = message;
    }

    public static void end() {
        speaking = false;
    }

    // Quita el subtítulo al instante, sin fundido (otra voz toma su sitio). Los demás efectos se apagan suavemente solos
    public static void cutText() {
        TEXT.snap();
    }

    // Vuelve todo a la normalidad al instante (al salir de un mundo)
    public static void reset() {
        speaking = false;
        DUCK.snap();
        VIGNETTE.snap();
        TEXT.snap();
        ZOOM.snap();
        duckFactor = 1.0f;
        musicDuckFactor = 1.0f;
        // (lastPushed... no se toca: así, si algo sigue sonando bajito, el próximo tick le devuelve su volumen)
    }

    public static float duckFactor() {
        return duckFactor;
    }

    public static float musicDuckFactor() {
        return musicDuckFactor;
    }

    public static Component text() {
        return text;
    }

    // Opacidad (0 a 1) del texto del subtítulo
    public static float textValue() {
        advance();
        return TEXT.value();
    }

    // Opacidad (0 a 1) de la viñeta
    public static float vignetteValue() {
        advance();
        return VIGNETTE.value();
    }

    // Por cuánto hay que multiplicar el campo de visión (1.0 = sin zoom, 0.95 = un 5 % más cerca)
    public static double fovMultiplier() {
        advance();
        return 1.0 - zoomAmount * Config.ZOOM_STRENGTH.get() * ZOOM.value();
    }

    // Se llama cada tick del cliente
    public static void tick(Minecraft mc) {
        advance();
        if (speaking && zoomOn && mc.player != null && mc.level != null && mc.player.tickCount % 4 == 0) {
            zoomAllowed = !inCombat(mc);
        }
        // Los sonidos que ya están sonando solo cambian de volumen cuando se lo pedimos: este aviso
        // hace que el motor de sonido vuelva a calcular el volumen de todos (pasando por nuestro Mixin)
        if (changed(duckFactor, lastPushedDuck) || changed(musicDuckFactor, lastPushedMusic)) {
            try {
                mc.getSoundManager().updateSourceVolume(SoundSource.MUSIC, mc.options.getSoundSourceVolume(SoundSource.MUSIC));
                lastPushedDuck = duckFactor;
                lastPushedMusic = musicDuckFactor;
            } catch (RuntimeException e) {
                // Para recalcular los volúmenes, Minecraft recorre la lista de sonidos que están sonando. Si OTRO mod añade o
                // quita un sonido desde otro hilo justo a la vez, la lista cambia a mitad del recorrido y Java lanza
                // ConcurrentModificationException (antes crasheaba el juego en plena pelea). No pasa nada grave: los volúmenes
                // ya se aplicaron casi todos, y como lastPushedDuck no cambia, se vuelve a intentar en el siguiente tick
                if (!warnedSoundRace) {
                    warnedSoundRace = true;
                    LOGGER.warn("[Comfy's Thoughts] Another mod changed the playing sounds from another thread while volumes were updated; retrying next tick", e);
                }
            }
        }
    }

    private static boolean warnedSoundRace;

    // ¿Ha cambiado lo bastante como para avisar? Al volver a 1 se avisa siempre, para que quede exacto
    private static boolean changed(float now, float pushed) {
        return Math.abs(now - pushed) > 0.003f || now == 1.0f && pushed != 1.0f;
    }

    private static void advance() {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        DUCK.step(dt, speaking && cinematic && Config.DUCK_ENABLED.get());
        VIGNETTE.step(dt, speaking && cinematic && vignetteOn);
        TEXT.step(dt, speaking);
        ZOOM.step(dt, speaking && cinematic && zoomOn && zoomAllowed && Config.ZOOM_ENABLED.get());
        duckFactor = Math.max(MIN_FACTOR, 1.0f - Config.DUCK_PERCENT.get() / 100.0f * DUCK.value());
        musicDuckFactor = Math.max(MIN_FACTOR, 1.0f - Config.MUSIC_DUCK_PERCENT.get() / 100.0f * DUCK.value());
    }

    // Hay combate si te han herido hace poco, atacas a un ser o hay un monstruo muy cerca
    private static boolean inCombat(Minecraft mc) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player.hurtTime > 0) {
            return true;
        }
        if (player.getLastHurtByMob() != null && player.tickCount - player.getLastHurtByMobTimestamp() < 100) {
            return true;
        }
        if (mc.options.keyAttack.isDown() && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) {
            return true;
        }
        return !level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(10.0), Entity::isAlive).isEmpty();
    }

    // Un valor de 0 a 1 que sube y baja a una velocidad fija y se suaviza al leerlo (curva "smoothstep")
    private static final class Ramp {
        private final float secondsUp;
        private final float secondsDown;
        private float linear;

        Ramp(float secondsUp, float secondsDown) {
            this.secondsUp = secondsUp;
            this.secondsDown = secondsDown;
        }

        void step(float dt, boolean on) {
            linear = on ? Math.min(1.0f, linear + dt / secondsUp) : Math.max(0.0f, linear - dt / secondsDown);
        }

        void snap() {
            linear = 0.0f;
        }

        float value() {
            return linear * linear * (3.0f - 2.0f * linear);
        }
    }
}
