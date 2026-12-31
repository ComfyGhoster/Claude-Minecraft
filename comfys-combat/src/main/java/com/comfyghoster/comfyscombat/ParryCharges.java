package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LAS CARGAS DE PARRY (en el servidor): la "durabilidad" de la guardia, con la hoja o a puño. Un recurso SOLO de esa guardia (no es una estamina:
// correr, golpear, esquivar... no gastan nada):
//  - Levantar la guardia NO gasta nada (un clic derecho al aire no cuesta)
//  - El PARRY (perfecto o bueno, golpes o proyectiles) tampoco gasta nada: acertar el momento sale gratis
//  - Solo los BLOQUEOS NORMALES (un golpe parado fuera de la ventana del parry, con la guardia o con tu hoja sola en la esgrima) DESGASTAN
//    la carga que va (parryChargeBlockWear por golpe normal; los pesados gastan más). Si el golpe vacía la última, lo para pero la guardia
//    cae
//  - Con 0 cargas la guardia se puede levantar, pero solo sirve para el parry: un golpe fuera de la ventana entra ENTERO (y el icono
//    tiembla, blockFailed)
//  - Se recargan solas: tras parryChargeDelay sin usarlas (y con la guardia bajada), una carga cada parryChargeSeconds
// Lo que te queda se ve en tu pantalla (client.ParryChargesHud): un escudito monocromo bajo la mira
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ParryCharges {
    private static final class State {
        float value;
        int lastUse;
        // Lo último que se le mandó (para no mandar mensajes de más)
        float sentValue = -1.0f;
        float sentRate = -1.0f;
        int sentAt;

        State(float value) {
            this.value = value;
        }
    }

    private static final Map<Player, State> ALL = new WeakHashMap<>();
    // Para las pruebas: {bloqueos fallidos sin carga (el golpe entra entero), golpes que desgastan, cargas agotadas}
    public static final int[] STATS = new int[3];

    private ParryCharges() {
    }

    // Reaparece: tras morir, cargas llenas; al volver del End (sigue vivo), las que tenía. keep = las conserva
    static void respawned(ServerPlayer player, boolean keep) {
        State s = ALL.remove(player);
        if (keep && s != null) {
            s.sentValue = -1.0f;
            ALL.put(player, s);
        }
    }

    public static boolean enabled() {
        return Config.PARRY_CHARGES.get();
    }

    static int max() {
        return Config.PARRY_CHARGES_COUNT.get();
    }

    // ¿Gasta cargas su guardia LEVANTADA? Con una hoja o a puño (las demás armas siguen con la cuenta de golpes de siempre)
    static boolean guards(Player player) {
        return enabled() && guardHand(player);
    }

    // ¿Lleva algo con lo que el parry funciona entero? (una hoja o los puños)
    static boolean guardHand(Player player) {
        return Fencing.isBlade(player.getMainHandItem()) || Fists.kindOf(player.getMainHandItem()) == Strike.Kind.FIST;
    }

    // ¿Usa las cargas su HOJA cuando para golpes sola? (la esgrima, solo con una hoja en la mano)
    static boolean applies(Player player) {
        return enabled() && Fencing.isBlade(player.getMainHandItem());
    }

    private static State state(ServerPlayer player) {
        State s = ALL.computeIfAbsent(player, p -> new State(max()));
        if (s.value > max()) {
            s.value = max();
        }
        return s;
    }

    // Lo que le queda (para las pruebas)
    public static float value(ServerPlayer player) {
        return state(player).value;
    }

    // ¿Le queda algo de carga para parar con la hoja?
    static boolean hasAny(ServerPlayer player) {
        return !enabled() || state(player).value > 0.001f;
    }

    static boolean hasAtLeast(ServerPlayer player, float amount) {
        return !enabled() || state(player).value >= amount;
    }

    // Un golpe llegó con la guardia levantada, fuera de la ventana del parry y SIN cargas: no se para (entra entero) y el icono tiembla.
    // Es lo único que hace temblar el icono: levantar la guardia con 0 cargas no (sigue valiendo para el parry)
    static void blockFailed(ServerPlayer player) {
        State s = state(player);
        STATS[0]++;
        s.value = 0.0f;
        s.lastUse = player.server.getTickCount();
        send(player, s, ParryChargesPayload.EMPTY);
    }

    // Para un golpe con la hoja: desgasta la carga ("weight" = 1 un golpe normal, más los pesados). Devuelve true si la última carga se
    // acaba de vaciar (la guardia cede)
    static boolean wear(ServerPlayer player, float weight) {
        State s = state(player);
        STATS[1]++;
        s.value = Math.max(0.0f, s.value - Config.PARRY_CHARGE_BLOCK_WEAR.get().floatValue() * weight);
        s.lastUse = player.server.getTickCount();
        boolean empty = s.value <= 0.001f;
        if (empty) {
            STATS[2]++;
            s.value = 0.0f;
        }
        send(player, s, empty ? ParryChargesPayload.BREAK : ParryChargesPayload.WEAR);
        return empty;
    }

    // Cuánto pesa el golpe que se para (como en la esgrima: los pesados más). Un proyectil o algo sin ataque cuerpo a cuerpo, uno normal
    static float weightOf(net.minecraft.world.damagesource.DamageSource source) {
        if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker && source.getDirectEntity() == attacker
                && (attacker instanceof ServerPlayer
                        || attacker.getAttributes().hasAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE))) {
            return Fencing.cost(attacker);
        }
        return 1.0f;
    }

    // Lo que queda (0..1), para el indicador de la esgrima
    static float fraction(ServerPlayer player) {
        return state(player).value / Math.max(1, max());
    }

    // La recarga y los mensajes de puesta al día
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!enabled()) {
            State s = ALL.get(player);
            if (s != null && s.sentValue != -2.0f) {
                s.sentValue = -2.0f;
                PacketDistributor.sendToPlayer(player, new ParryChargesPayload(max(), max(), ParryChargesPayload.OFF, 0.0f));
            }
            return;
        }
        State s = state(player);
        int now = player.server.getTickCount();
        float rate = 0.0f;
        boolean guarding = FightState.of(player).guard != null;
        if (s.value < max() && !guarding && now - s.lastUse >= Config.toTicks(Config.PARRY_CHARGE_DELAY_SECONDS.get())) {
            rate = 1.0f / Config.toTicks(Config.PARRY_CHARGE_SECONDS.get());
            s.value = Math.min(max(), s.value + rate);
            if (s.value >= max()) {
                rate = 0.0f;
            }
        }
        // (mientras se recarga, cada medio segundo para corregir; al llenarse o pararse la recarga, enseguida)
        boolean changedRate = Math.abs(rate - s.sentRate) > 1.0E-6f;
        if (changedRate || (rate > 0.0f && now - s.sentAt >= 10) || s.sentValue < 0.0f) {
            send(player, s, ParryChargesPayload.SYNC, rate);
        }
    }

    private static void send(ServerPlayer player, State s, int event) {
        send(player, s, event, 0.0f);
    }

    private static void send(ServerPlayer player, State s, int event, float rate) {
        s.sentValue = s.value;
        s.sentRate = rate;
        s.sentAt = player.server.getTickCount();
        PacketDistributor.sendToPlayer(player, new ParryChargesPayload(s.value, max(), event, rate));
    }

    // Para las pruebas de desarrollo: llenar o vaciar las cargas
    public static void devSet(ServerPlayer player, float value) {
        State s = state(player);
        s.value = Math.max(0.0f, Math.min(max(), value));
        s.lastUse = player.server.getTickCount();
        send(player, s, ParryChargesPayload.SYNC);
    }
}
