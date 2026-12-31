package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BowItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// El sonido de RECARGA: viento que se aspira (el "inhalar" de la breeze) con un zumbido de cristal debajo, que sube y dura justo
// lo que tarda en estar listo. Suena al cargar el giro (y el gran giro) y al tensar un arco, en tu jugador y en los demás. Al
// soltar antes de tiempo se corta. (El "ding" de listo es otro sonido aparte, en ChargeFx: no se toca)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ChargeSound {
    // Lo que duran los sonidos de Minecraft que se usan (segundos, a velocidad normal): se aceleran o frenan para que duren lo
    // que dura la carga
    private static final float INHALE_SECONDS = 1.32f;
    private static final float HUM_SECONDS = 1.64f;
    // Ticks que tarda un arco en tensarse del todo
    private static final int BOW_FULL_DRAW_TICKS = 20;

    // Lo que está sonando por cada entidad (por su número), para poder cortarlo
    private static final Map<Integer, List<SoundInstance>> PLAYING = new HashMap<>();
    // Quién estaba tensando un arco en el tick anterior
    private static final java.util.Set<Integer> DRAWING = new java.util.HashSet<>();

    private ChargeSound() {
    }

    // Empieza a sonar la recarga de "entity", que estará lista dentro de "seconds"
    public static void start(Entity entity, double seconds) {
        stop(entity);
        if (!Config.CHARGE_SOUND.get() || seconds <= 0.0) {
            return;
        }
        float time = (float) seconds;
        long seed = entity.level().random.nextLong();
        List<SoundInstance> sounds = List.of(
                new EntityBoundSoundInstance(SoundEvents.BREEZE_INHALE, SoundSource.PLAYERS, 0.55f,
                        Mth.clamp(INHALE_SECONDS / time, 0.5f, 2.0f), entity, seed),
                new EntityBoundSoundInstance(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.3f,
                        Mth.clamp(HUM_SECONDS / time, 0.5f, 2.0f), entity, seed + 1));
        for (SoundInstance sound : sounds) {
            Minecraft.getInstance().getSoundManager().play(sound);
        }
        PLAYING.put(entity.getId(), sounds);
    }

    // Corta la recarga de "entity" (soltó antes de tiempo, canceló o ya atacó)
    public static void stop(Entity entity) {
        stop(entity.getId());
    }

    static void stop(int entityId) {
        List<SoundInstance> sounds = PLAYING.remove(entityId);
        if (sounds != null) {
            for (SoundInstance sound : sounds) {
                Minecraft.getInstance().getSoundManager().stop(sound);
            }
        }
    }

    // Los arcos: al empezar a tensar (el tuyo o el de cualquier jugador que veas) suena la recarga; si suelta antes de tiempo,
    // se corta
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            boolean drawing = player.isUsingItem() && player.getUseItem().getItem() instanceof BowItem;
            boolean was = DRAWING.contains(player.getId());
            if (drawing && !was) {
                start(player, BOW_FULL_DRAW_TICKS / 20.0);
            } else if (!drawing && was) {
                // (con el arco ya tensado del todo el sonido ya había acabado: esto solo corta si soltó antes)
                stop(player);
            }
            if (drawing) {
                DRAWING.add(player.getId());
            } else if (was) {
                DRAWING.remove(player.getId());
            }
        }
        // Los que ya no están (se alejaron, se fueron): fuera, y con ellos su sonido
        DRAWING.removeIf(id -> mc.level.getEntity(id) == null);
        if (!PLAYING.isEmpty()) {
            for (Integer id : List.copyOf(PLAYING.keySet())) {
                if (mc.level.getEntity(id) == null) {
                    stop(id.intValue());
                }
            }
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        for (Integer id : List.copyOf(PLAYING.keySet())) {
            stop(id.intValue());
        }
        DRAWING.clear();
    }
}
