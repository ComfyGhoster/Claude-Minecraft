package com.comfyghoster.comfysvegetation.client;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Config;
import com.comfyghoster.comfysvegetation.Glide;
import com.comfyghoster.comfysvegetation.Payloads;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL PLANEO EN EL CLIENTE: la tecla Planear (G), el movimiento del jugador propio mientras planea con la hoja o flota con pétalos, y
// lo que se sabe de los demás jugadores (para su animación y la hoja sobre la cabeza)
@EventBusSubscriber(modid = ComfysVegetation.MODID, value = Dist.CLIENT)
public final class GlideClient {
    public static final KeyMapping GLIDE_KEY = new KeyMapping("key." + ComfysVegetation.MODID + ".glide", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G, "key.categories." + ComfysVegetation.MODID);

    // Modo de cada jugador que se ve (id de entidad -> Glide.LEAF / PETALS)
    private static final Map<Integer, Integer> MODES = new HashMap<>();
    // El jugador propio: ticks en el modo, si ya pasó lo más alto del lanzamiento, y ticks seguidos subiendo por aire caliente
    private static int ticks;
    private static boolean pastApex;
    private static int updraftTicks;
    // Lo que tarda en abrirse/cerrarse la hoja (para la animación y el dibujo), por jugador
    private static final Map<Integer, float[]> OPEN = new HashMap<>();

    private GlideClient() {
    }

    public static int mode(AbstractClientPlayer player) {
        return MODES.getOrDefault(player.getId(), Glide.NONE);
    }

    // Lo abierta que está la hoja/los pétalos (0 a 1), suavizado entre ticks
    public static float open(AbstractClientPlayer player, float partial) {
        float[] o = OPEN.get(player.getId());
        return o == null ? 0.0f : Mth.lerp(partial, o[1], o[0]);
    }

    public static void onSync(Payloads.GlideSync payload) {
        if (payload.mode() == Glide.NONE) {
            MODES.remove(payload.entityId());
        } else {
            MODES.put(payload.entityId(), payload.mode());
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && payload.entityId() == mc.player.getId()) {
            ticks = 0;
            updraftTicks = 0;
            if (payload.mode() != Glide.PETALS) {
                pastApex = false;
            }
        }
    }

    // ¡La flor nos lanza! Hacia arriba (unos 15 bloques con fuerza 1; antes 9), conservando algo del avance
    public static void onLaunch(Payloads.Launch payload) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x * 0.3, 1.75 * payload.power(), v.z * 0.3);
        player.hasImpulse = true;
        pastApex = false;
        ticks = 0;
        MODES.put(player.getId(), Glide.PETALS);
        DevVegetationTest.launched();
    }

    // La tecla: en el AIRE abre o cierra la hoja (en el suelo no hace nada: G sigue llamando a Asha en Comfy's Companions)
    @SubscribeEvent
    static void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getAction() != GLFW.GLFW_PRESS || mc.screen != null || mc.player == null || !GLIDE_KEY.matches(event.getKey(), event.getScanCode())) {
            return;
        }
        toggle(mc.player);
    }

    public static void toggle(LocalPlayer player) {
        int mode = mode(player);
        if (mode == Glide.LEAF) {
            PacketDistributor.sendToServer(new Payloads.GlideRequest(Glide.NONE));
            MODES.remove(player.getId());
        } else if (mode == Glide.NONE && !player.onGround() && !player.isInWater() && !player.onClimbable() && !player.isPassenger()
                && Config.GLIDING.get() && !Glide.findGlider(player).isEmpty()) {
            PacketDistributor.sendToServer(new Payloads.GlideRequest(Glide.LEAF));
            // Se abre ya en nuestra pantalla (el servidor lo confirma o lo deshace)
            MODES.put(player.getId(), Glide.LEAF);
            ticks = 0;
            updraftTicks = 0;
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        // (las pulsaciones se atienden en onKey; aquí solo se vacían para que no se acumulen)
        while (GLIDE_KEY.consumeClick()) {
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            MODES.clear();
            OPEN.clear();
            return;
        }
        // Lo abierto de cada jugador sube y baja suave; partículas de pétalos alrededor de quien flota
        for (AbstractClientPlayer player : mc.level.players()) {
            int mode = mode(player);
            float[] o = OPEN.computeIfAbsent(player.getId(), k -> new float[2]);
            o[1] = o[0];
            o[0] += ((mode != Glide.NONE ? 1.0f : 0.0f) - o[0]) * (mode != Glide.NONE ? 0.35f : 0.25f);
            if (mode == Glide.PETALS && player.tickCount % 3 == 0) {
                mc.level.addParticle(ParticleTypes.CHERRY_LEAVES, player.getX() + (player.getRandom().nextDouble() - 0.5) * 1.2,
                        player.getY() + 2.0 + player.getRandom().nextDouble() * 0.4, player.getZ() + (player.getRandom().nextDouble() - 0.5) * 1.2,
                        0.0, 0.0, 0.0);
            }
        }
        OPEN.entrySet().removeIf(e -> e.getValue()[0] < 0.001f && !MODES.containsKey(e.getKey()));
    }

    // El movimiento del jugador propio, antes de que Minecraft lo mueva en este tick
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player) || player != Minecraft.getInstance().player) {
            return;
        }
        int mode = mode(player);
        if (mode == Glide.NONE) {
            return;
        }
        ticks++;
        boolean end = (player.onGround() && ticks > 6) || player.isInWater() || player.isInLava() || player.isPassenger()
                || player.isFallFlying() || player.onClimbable() || player.getAbilities().flying;
        if (mode == Glide.LEAF && Glide.findGlider(player).isEmpty()) {
            end = true;
        }
        if (end) {
            MODES.remove(player.getId());
            PacketDistributor.sendToServer(new Payloads.GlideRequest(Glide.NONE));
            return;
        }
        Vec3 v = player.getDeltaMovement();
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw);
        double fz = Mth.cos(yaw);
        player.fallDistance = 0.0f;
        if (mode == Glide.LEAF) {
            // Avanza hacia donde mira (más deprisa con la tecla de avanzar, más despacio con la de retroceder) y cae despacio
            float push = player.input == null ? 0.0f : player.input.forwardImpulse;
            double speed = Config.GLIDE_SPEED.get() * (0.75 + 0.35 * push);
            double hx = Mth.lerp(0.12, v.x, fx * speed);
            double hz = Mth.lerp(0.12, v.z, fz * speed);
            double vy = Math.max(v.y, -Config.GLIDE_FALL_SPEED.get());
            // Aire caliente de un fuego o una hoguera debajo: sube (como mucho 3 segundos seguidos)
            if (Config.UPDRAFTS.get() && updraftTicks < 60 && hotAirBelow(player)) {
                updraftTicks++;
                vy = Math.min(vy + 0.07, 0.28);
            } else if (!hotAirBelow(player)) {
                updraftTicks = Math.max(0, updraftTicks - 2);
            }
            player.setDeltaMovement(hx, vy, hz);
        } else if (mode == Glide.PETALS) {
            if (!pastApex) {
                // Subiendo por el lanzamiento: nada que hacer hasta lo más alto
                if (v.y <= 0.0 && ticks > 2) {
                    pastApex = true;
                    ticks = 0;
                }
                return;
            }
            // Flotando con los pétalos: cae muy despacio y se deja llevar hacia donde mira, SIN límite de tiempo: los pétalos aguantan
            // hasta tocar el suelo (o el agua)
            double speed = 0.17;
            double hx = Mth.lerp(0.1, v.x, fx * speed);
            double hz = Mth.lerp(0.1, v.z, fz * speed);
            player.setDeltaMovement(hx, Math.max(v.y, -0.06), hz);
        }
    }

    // ¿Hay una hoguera encendida o fuego hasta 12 bloques debajo?
    private static boolean hotAirBelow(LocalPlayer player) {
        BlockPos.MutableBlockPos pos = player.blockPosition().mutable();
        for (int i = 0; i < 12; i++) {
            pos.move(0, -1, 0);
            BlockState state = player.level().getBlockState(pos);
            if (state.getBlock() instanceof BaseFireBlock || (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT))) {
                return true;
            }
            if (!state.isAir() && state.isCollisionShapeFullBlock(player.level(), pos)) {
                return false;
            }
        }
        return false;
    }
}
