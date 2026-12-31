package com.comfyghoster.comfystales.client;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Face;
import com.comfyghoster.comfystales.FacePayloads;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LO QUE HACE CADA CARA AHORA MISMO (en este ordenador): la cara elegida por cada jugador (la cuenta el servidor), quién está hablando y
// cómo va su boca, sus parpadeos y su expresión. De dónde sale el "hablar":
//  - Comfy's Thoughts: el texto de la frase que suena (ThoughtsApi.speakingText): la boca va sílaba a sílaba con sus vocales. Como los
//    pensamientos solo suenan en tu ordenador, se le cuenta al servidor y él a los que te ven (FacePayloads.Speak / Spoke)
//  - Comfy's Voice y Comfy's Companions: sus sonidos de voz ("voice.*"). Suenan en todos los ordenadores (los manda el servidor), así que
//    cada uno mueve la boca de quien está donde suena, mientras dura el sonido
//  - Chat de voz (Plasmo Voice, Simple Voice Chat): mientras alguien habla por el micrófono (VoiceChatCompat)
@EventBusSubscriber(modid = ComfysTales.MODID, value = Dist.CLIENT)
public final class ClientFaces {
    public enum Expression { NEUTRAL, HAPPY, ANGRY, FEAR, PAIN, SURPRISE, TIRED, SLEEPING }

    // Forma de la boca al hablar: cerrada, abierta ancha (a, e), redonda (o, u), estrecha (i) y dientes apretados (quejido)
    public enum Mouth { CLOSED, WIDE, ROUND, NARROW, TEETH }

    public record MouthPose(Mouth shape, float open) {
        static final MouthPose CLOSED = new MouthPose(Mouth.CLOSED, 0.0f);
    }

    private static final Map<UUID, Face> FACES = new ConcurrentHashMap<>();

    // Lo que está diciendo cada entidad (por su id): texto (o null: solo un sonido), cuándo empezó, cuánto dura y el sonido (si lo hay:
    // dura mientras suene)
    private static final class Speech {
        final String text;
        final String soundPath;
        final long start;
        final long minEnd;
        long end;
        final SoundInstance sound;

        Speech(String text, String soundPath, long durationMs, SoundInstance sound) {
            this.text = text;
            this.soundPath = soundPath;
            this.start = Util.getMillis();
            this.end = start + durationMs;
            this.minEnd = start + Math.min(durationMs, 250L);
            this.sound = sound;
        }
    }

    private static final Map<Integer, Speech> SPEECH = new ConcurrentHashMap<>();

    // Parpadeo y expresión de cada entidad (se olvidan solos al desaparecer la entidad)
    private static final class State {
        long nextBlink = Util.getMillis() + 1500L + (long) (Math.random() * 3000L);
        long blinkStart = -1L;
        boolean doubleBlink;
        Expression expression = Expression.NEUTRAL;
        long expressionSince;
        long lastSwing = -100000L;
        float lastHealth = -1.0f;
        long surpriseUntil;
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();

    private static String lastThought;

    private ClientFaces() {
    }

    // ---- Las caras elegidas
    public static void onSync(UUID player, Face face) {
        FACES.put(player, face);
    }

    // La cara de un jugador (la de la skin si no eligió ninguna)
    public static Face of(Player player) {
        return FACES.getOrDefault(player.getUUID(), Face.DEFAULT);
    }

    static void setPreview(UUID id, Face face) {
        FACES.put(id, face);
    }

    static void clearPreview(UUID id) {
        FACES.remove(id);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        FACES.clear();
        SPEECH.clear();
        lastThought = null;
    }

    // ---- Hablar
    public static void onSpoke(int entityId, String text, int durationMs) {
        SPEECH.put(entityId, new Speech(text.isEmpty() ? null : text, null, durationMs, null));
    }

    // Para pruebas y para otros mods: que esta entidad "diga" un texto
    public static void say(LivingEntity entity, @Nullable String text, int durationMs) {
        SPEECH.put(entity.getId(), new Speech(text, null, durationMs, null));
    }

    // Cada tick: la frase de Comfy's Thoughts (y se la cuenta al servidor) y se borran las frases que ya acabaron
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        String thought = ThoughtsLink.speakingText();
        if (thought != null && !thought.equals(lastThought)) {
            // Unas 14 letras por segundo (lo que se tarda en leerla en voz alta, más o menos); dura lo que dure el sonido
            int duration = Mth.clamp(thought.length() * 70, 600, 12000);
            Speech speech = new Speech(thought, null, duration, null);
            SPEECH.put(mc.player.getId(), speech);
            try {
                PacketDistributor.sendToServer(new FacePayloads.Speak(thought.length() > 200 ? thought.substring(0, 200) : thought, duration));
            } catch (RuntimeException ignored) {
                // (servidor sin Comfy's Tales: solo se ve en tu ordenador)
            }
        } else if (thought == null && lastThought != null) {
            Speech speech = SPEECH.get(mc.player.getId());
            if (speech != null && speech.text != null && speech.text.equals(lastThought)) {
                speech.end = Math.min(speech.end, Util.getMillis());
            }
        }
        lastThought = thought;
        long now = Util.getMillis();
        SPEECH.values().removeIf(s -> now > s.end + 200L && (s.sound == null || !mc.getSoundManager().isActive(s.sound)));
    }

    // Los sonidos de voz de Comfy's Voice y de Comfy's Companions: la boca de quien está donde suena
    @SubscribeEvent
    static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        Minecraft mc = Minecraft.getInstance();
        if (sound == null || mc.level == null) {
            return;
        }
        ResourceLocation id = sound.getLocation();
        String ns = id.getNamespace();
        boolean voice = ("comfysvoice".equals(ns) || "comfyscompanions".equals(ns)) && id.getPath().startsWith("voice");
        boolean thought = "comfysthoughts".equals(ns) && !ThoughtsLink.available();
        if (!voice && !thought) {
            return;
        }
        LivingEntity speaker = thought ? mc.player : nearestSpeaker(sound.getX(), sound.getY(), sound.getZ());
        if (speaker == null) {
            return;
        }
        Speech old = SPEECH.get(speaker.getId());
        // (un pensamiento con texto que ya está sonando manda sobre un sonido suelto)
        if (old != null && old.text != null && Util.getMillis() < old.end) {
            return;
        }
        SPEECH.put(speaker.getId(), new Speech(null, id.getPath(), 400L, sound));
    }

    @Nullable
    private static LivingEntity nearestSpeaker(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        AABB box = new AABB(x - 2.5, y - 2.5, z - 2.5, x + 2.5, y + 2.5, z + 2.5);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, box, ClientFaces::hasFace)) {
            double d = e.distanceToSqr(x, y - e.getEyeHeight() * 0.5, z);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    // ¿Tiene cara de las nuestras? (jugadores y compañeros de Comfy's Companions)
    public static boolean hasFace(LivingEntity entity) {
        return entity instanceof Player || isCompanion(entity);
    }

    static boolean isCompanion(LivingEntity entity) {
        return "comfyscompanions".equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
    }

    // ---- La boca ahora mismo
    public static MouthPose mouth(LivingEntity entity) {
        long now = Util.getMillis();
        Minecraft mc = Minecraft.getInstance();
        Speech speech = SPEECH.get(entity.getId());
        boolean speaking = speech != null && (now < speech.end || now < speech.minEnd
                || (speech.sound != null && mc.getSoundManager().isActive(speech.sound)));
        if (!speaking) {
            if (VoiceChatCompat.isTalking(entity)) {
                return babble(now, entity.getId() * 31L, 120L);
            }
            return MouthPose.CLOSED;
        }
        long t = now - speech.start;
        if (speech.text != null) {
            return fromText(speech.text, t, speech.end - speech.start);
        }
        String path = speech.soundPath == null ? "" : speech.soundPath;
        if (path.contains("hurt") || path.contains("pain") || path.contains("damage")) {
            return new MouthPose(Mouth.TEETH, 0.7f);
        }
        if (path.contains("pant") || path.contains("breath") || path.contains("tired") || path.contains("recover")) {
            float wave = 0.5f + 0.5f * Mth.sin(t / 180.0f);
            return new MouthPose(Mouth.ROUND, 0.3f + 0.5f * wave);
        }
        if (path.contains("attack") || path.contains("jump") || path.contains("shout") || path.contains("urgent")) {
            return new MouthPose(Mouth.WIDE, t < 350L ? 1.0f : 0.5f);
        }
        return babble(now, path.hashCode(), 130L);
    }

    // Sílabas "inventadas" (sin texto): cada ~130 ms una forma y una apertura al azar (pero siempre igual para el mismo sonido)
    private static MouthPose babble(long now, long seed, long period) {
        long syllable = now / period;
        long h = (syllable * 0x9E3779B97F4A7C15L) ^ (seed * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 29;
        int r = (int) (h & 0xFF);
        if (r < 40) {
            return new MouthPose(Mouth.CLOSED, 0.0f);
        }
        Mouth shape = r < 140 ? Mouth.WIDE : r < 200 ? Mouth.ROUND : Mouth.NARROW;
        return new MouthPose(shape, 0.35f + (r & 0x3F) / 100.0f);
    }

    // Con texto: letra a letra al ritmo de la frase; las vocales abren la boca con su forma, m/b/p la cierran
    private static MouthPose fromText(String text, long t, long duration) {
        int length = Math.max(1, text.length());
        float msPerChar = Math.max(40.0f, duration / (float) length);
        int index = (int) (t / msPerChar);
        if (index >= length) {
            return MouthPose.CLOSED;
        }
        char c = Character.toLowerCase(text.charAt(index));
        return switch (c) {
            case 'a', 'á', 'à' -> new MouthPose(Mouth.WIDE, 1.0f);
            case 'e', 'é', 'è' -> new MouthPose(Mouth.WIDE, 0.6f);
            case 'i', 'í', 'y' -> new MouthPose(Mouth.NARROW, 0.5f);
            case 'o', 'ó' -> new MouthPose(Mouth.ROUND, 0.9f);
            case 'u', 'ú', 'w' -> new MouthPose(Mouth.ROUND, 0.5f);
            case 'm', 'b', 'p', ' ', ',', '.', '!', '?', '¡', '¿', ';', ':' -> MouthPose.CLOSED;
            case 'f', 'v' -> new MouthPose(Mouth.TEETH, 0.3f);
            default -> new MouthPose(Mouth.NARROW, 0.3f);
        };
    }

    // ---- Parpadeo: cada 2-6 s, 140 ms (a veces dos seguidos). Dormido, cerrados
    // (solo pruebas: ojos cerrados a la fuerza)
    static boolean devBlink;

    public static boolean blinking(LivingEntity entity) {
        if (devBlink) {
            return true;
        }
        if (entity.isSleeping()) {
            return true;
        }
        State s = state(entity);
        long now = Util.getMillis();
        if (s.blinkStart < 0L && now >= s.nextBlink) {
            s.blinkStart = now;
            s.doubleBlink = Math.random() < 0.15;
        }
        if (s.blinkStart >= 0L) {
            long t = now - s.blinkStart;
            long total = s.doubleBlink ? 400L : 140L;
            if (t >= total) {
                s.blinkStart = -1L;
                s.nextBlink = now + 2000L + (long) (Math.random() * 4000L);
                return false;
            }
            return t < 140L || (s.doubleBlink && t >= 260L);
        }
        return false;
    }

    // Expresión puesta a mano (la pantalla de creación, para probarlas en el maniquí)
    private static final Map<UUID, Expression> FORCED = new ConcurrentHashMap<>();

    static void forceExpression(UUID id,  Expression e) {
        if (e == null) {
            FORCED.remove(id);
        } else {
            FORCED.put(id, e);
        }
    }

    // ---- La expresión según lo que le pasa (con un mínimo de tiempo en cada una, para que no parpadee entre dos)
    public static Expression expression(LivingEntity entity) {
        Expression forced = FORCED.get(entity.getUUID());
        if (forced != null) {
            return forced;
        }
        State s = state(entity);
        long now = Util.getMillis();
        Expression want = wanted(entity, s, now);
        if (want != s.expression && (now - s.expressionSince > 350L || want == Expression.PAIN)) {
            s.expression = want;
            s.expressionSince = now;
        }
        return s.expression;
    }

    private static Expression wanted(LivingEntity e, State s, long now) {
        if (e.isSleeping()) {
            return Expression.SLEEPING;
        }
        float health = e.getHealth();
        float max = Math.max(1.0f, e.getMaxHealth());
        if (s.lastHealth >= 0.0f && health < s.lastHealth - max * 0.25f) {
            s.surpriseUntil = now + 900L;
        }
        s.lastHealth = health;
        if (e.hurtTime > 0) {
            return Expression.PAIN;
        }
        if (now < s.surpriseUntil || e.fallDistance > 4.0f) {
            return Expression.SURPRISE;
        }
        if (health <= max * 0.3f) {
            return Expression.FEAR;
        }
        if (e.swinging) {
            s.lastSwing = now;
        }
        if (now - s.lastSwing < 2500L) {
            return Expression.ANGRY;
        }
        ItemStack using = e.getUseItem();
        if (e.isUsingItem() && (using.getUseAnimation() == UseAnim.EAT || using.getUseAnimation() == UseAnim.DRINK)) {
            return Expression.HAPPY;
        }
        if (e instanceof Player player && player == Minecraft.getInstance().player && player.getFoodData().getFoodLevel() <= 6) {
            return Expression.TIRED;
        }
        return Expression.NEUTRAL;
    }

    private static State state(LivingEntity entity) {
        return STATES.computeIfAbsent(entity, k -> new State());
    }

    // ---- Comfy's Thoughts por reflexión (si no está o es una versión vieja, no pasa nada)
    private static final class ThoughtsLink {
        private static boolean resolved;
        private static java.lang.reflect.Method method;

        static boolean available() {
            resolve();
            return method != null;
        }

        @Nullable
        static String speakingText() {
            resolve();
            if (method == null) {
                return null;
            }
            try {
                return (String) method.invoke(null);
            } catch (ReflectiveOperationException | RuntimeException e) {
                method = null;
                return null;
            }
        }

        private static void resolve() {
            if (resolved) {
                return;
            }
            resolved = true;
            if (ModList.get().isLoaded("comfysthoughts")) {
                try {
                    method = Class.forName("com.comfyghoster.comfysthoughts.ThoughtsApi").getMethod("speakingText");
                } catch (ReflectiveOperationException | LinkageError e) {
                    method = null;
                }
            }
        }
    }
}
