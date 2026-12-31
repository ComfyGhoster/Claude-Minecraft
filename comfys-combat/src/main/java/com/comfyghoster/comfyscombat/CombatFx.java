package com.comfyghoster.comfyscombat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// Los PARRY, BLOQUEOS, GUARDIAS ROTAS y CHOQUES de armas, en el servidor: su sonido (cada uno mezcla varios sonidos de Minecraft afinados,
// para que suene a metal de verdad) y el aviso a los jugadores cercanos para sus efectos en pantalla (ClashFx: rayos de luz, chispas,
// aros y polvo). Lo usan la guardia del jugador (ServerFists), los duelos de los zombis (Duel) y el escudo (ServerShield)
@net.neoforged.fml.common.EventBusSubscriber(modid = ComfysCombat.MODID)
public final class CombatFx {
    private static final double SEND_RADIUS = 48.0;

    private CombatFx() {
    }

    // Parry (bloqueo perfecto): un "ting" metálico brillante con un golpe seco debajo
    public static void parry(ServerLevel level, Vec3 at, Entity attacker, Entity defender, boolean sword) {
        play(level, at, SoundEvents.ANVIL_LAND, 0.45f, 1.95f);
        play(level, at, SoundEvents.BELL_BLOCK, 0.55f, 1.7f);
        play(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.35f);
        play(level, at, SoundEvents.SHIELD_BLOCK, 0.7f, 1.45f);
        // (más fuerte y más metálico: un "TING" que se oye bien por encima del combate)
        play(level, at, SoundEvents.TRIDENT_HIT, 0.8f, 1.6f);
        play(level, at, SoundEvents.ANVIL_PLACE, 0.3f, 2.0f);
        play(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.6f, 1.25f);
        send(level, at, ClashFxPayload.PARRY, attacker, defender, sword);
    }

    // Parry BUENO: un "tang" metálico limpio, más corto y más grave que el "TING" del perfecto y sin el golpe seco de debajo (pero más
    // brillante que el "clang" de un bloqueo normal)
    public static void goodParry(ServerLevel level, Vec3 at, Entity attacker, Entity defender, boolean sword) {
        play(level, at, SoundEvents.ANVIL_LAND, 0.3f, 1.7f);
        play(level, at, SoundEvents.BELL_BLOCK, 0.3f, 1.35f);
        play(level, at, SoundEvents.SHIELD_BLOCK, 0.65f, 1.3f);
        play(level, at, SoundEvents.CHAIN_HIT, 0.7f, 1.4f);
        send(level, at, ClashFxPayload.GOOD_PARRY, attacker, defender, sword);
    }

    // Bloqueo normal: con arma, choque metálico corto; con los puños o el cuerpo, golpe seco
    public static void block(ServerLevel level, Vec3 at, Entity attacker, Entity defender, boolean sword) {
        if (sword) {
            // Un "CLANG" de hoja contra hoja: más corto y más bajo que el "TING" del parry perfecto. Todo el clang se afina junto un poco
            // más agudo o más grave cada vez (±12%), para que dos bloqueos seguidos no suenen igual
            float tone = 0.88f + level.random.nextFloat() * 0.24f;
            play(level, at, SoundEvents.ANVIL_LAND, 0.24f, 1.85f * tone);
            play(level, at, SoundEvents.CHAIN_HIT, 0.9f, 1.15f * tone);
            play(level, at, SoundEvents.SHIELD_BLOCK, 0.6f, 1.2f * tone);
            play(level, at, SoundEvents.SMITHING_TABLE_USE, 0.32f, 1.55f * tone);
        } else {
            play(level, at, SoundEvents.SHIELD_BLOCK, 0.9f, 0.85f);
            play(level, at, SoundEvents.PLAYER_ATTACK_WEAK, 0.8f, 0.8f);
        }
        send(level, at, ClashFxPayload.BLOCK, attacker, defender, sword);
    }

    // La guardia cede: se rompe con un crujido
    public static void guardBreak(ServerLevel level, Vec3 at, Entity attacker, Entity defender, boolean sword) {
        play(level, at, SoundEvents.SHIELD_BREAK, 1.0f, 0.9f);
        play(level, at, SoundEvents.ITEM_BREAK, 0.6f, 0.75f);
        play(level, at, SoundEvents.ANVIL_LAND, 0.3f, 0.8f);
        send(level, at, ClashFxPayload.GUARD_BREAK, attacker, defender, sword);
    }

    // Dos armas chocan: un estruendo metálico fuerte con chirrido
    public static void clash(ServerLevel level, Vec3 at, Entity attacker, Entity defender) {
        play(level, at, SoundEvents.ANVIL_PLACE, 1.0f, 1.55f);
        play(level, at, SoundEvents.ANVIL_LAND, 0.5f, 1.25f);
        play(level, at, SoundEvents.CHAIN_BREAK, 0.9f, 0.9f);
        play(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.9f, 0.7f);
        play(level, at, SoundEvents.BELL_BLOCK, 0.35f, 1.2f);
        send(level, at, ClashFxPayload.CLASH, attacker, defender, true);
    }

    // El escudo de Minecraft para un golpe (él ya pone su sonido): solo las chispas metálicas, en el lado por donde vino
    @net.neoforged.bus.api.SubscribeEvent
    static void onShieldBlock(net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent event) {
        if (!event.getBlocked() || !(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        Entity defender = event.getEntity();
        Entity attacker = event.getDamageSource().getEntity();
        Vec3 at = defender.position().add(0.0, defender.getBbHeight() * 0.65, 0.0);
        Vec3 from = event.getDamageSource().getSourcePosition();
        if (from != null) {
            Vec3 toward = new Vec3(from.x - defender.getX(), 0.0, from.z - defender.getZ());
            if (toward.lengthSqr() > 1.0E-4) {
                at = at.add(toward.normalize().scale(0.55));
            }
        }
        send(level, at, ClashFxPayload.BLOCK, attacker, defender, true);
    }

    private static void play(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch * (0.96f + level.random.nextFloat() * 0.08f));
    }

    private static void send(ServerLevel level, Vec3 at, int kind, Entity attacker, Entity defender, boolean sword) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, SEND_RADIUS, new ClashFxPayload(kind,
                attacker != null ? attacker.getId() : -1, defender != null ? defender.getId() : -1, sword, (float) at.x, (float) at.y,
                (float) at.z));
    }
}
