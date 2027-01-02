package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;
import com.mojang.authlib.GameProfile;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-estocadas.txt): las ESTOCADAS DIRIGIDAS. Tres zombis en abanico; la ráfaga de esgrima, la estocada, y las del tridente, en tercera
// y en primera persona, y las de OTRO jugador (un RemotePlayer: lo que vería alguien en un servidor). En cada pinchazo apunta a quién va y cuántos grados se
// desvía la punta del arma de ese enemigo; al final, el daño que ha recibido cada zombi (el golpe real, del servidor)
public final class DevStabTest {
    private record Part(String name, Item item, int combo, int step, boolean first, boolean remote, boolean close, boolean sweep) {
        Part(String name, Item item, int combo, int step, boolean first, boolean remote) {
            this(name, item, combo, step, first, remote, false, false);
        }
    }

    private static final Part[] PARTS = { new Part("rafaga", Items.IRON_SWORD, Combo.FENCING.id, 2, false, false),
            new Part("cerca-sin-barrer", Items.IRON_SWORD, Combo.FENCING.id, 2, false, false, true, false),
            new Part("cerca-barriendo", Items.IRON_SWORD, Combo.FENCING.id, 2, false, false, true, true),
            new Part("rafaga-primera", Items.IRON_SWORD, Combo.FENCING.id, 2, true, false), new Part("doble", Items.TRIDENT, Combo.TIDE_CURRENT.id, 1, false, false),
            new Part("doble-primera", Items.TRIDENT, Combo.TIDE_CURRENT.id, 1, true, false), new Part("baja", Items.TRIDENT, Combo.TIDE_FLOW.id, 1, false, false),
            new Part("otro-rafaga", Items.IRON_SWORD, Combo.FENCING.id, 2, false, true), new Part("otro-doble", Items.TRIDENT, Combo.TIDE_CURRENT.id, 1, false, true) };
    private static final int EACH = 62;
    private static int ticks = -1;
    private static RemotePlayer other;
    private static double startedAt;
    private static int next;
    private static final List<Integer> ZOMBIES = new ArrayList<>();
    private static String seen = "";
    private static String series = "";
    private static AbstractClientPlayer sampling;
    private static Strike sampled;
    private static double lastT;

    // En cada fotograma, lo que se ve: {tiempo del golpe, adónde va la punta, lo que alcanza}; y en cada pinchazo, a quién tocaba
    private static void onFrame(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_PARTICLES || sampling == null || !StabGuide.isGuiding(sampling, sampled)) {
            return;
        }
        double t = StabGuide.elapsed(sampling);
        if (t < lastT) {
            lastT = 0.0;
            next = 0;
        }
        if (next < sampled.impactCount() && t >= sampled.impactTick(next)) {
            LivingEntity target = StabGuide.target(sampling, next);
            seen += (target == null ? "nadie " : "Z" + ZOMBIES.indexOf(target.getId()) + "(" + miss(sampling, target, sampled) + ") ");
            Minecraft mc = Minecraft.getInstance();
            String file = "estocada-" + PARTS[(ticks - 50) / EACH].name + "-" + next + ".png";
            Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), message -> {
            });
            next++;
        }
        if (t - lastT >= 0.33 && t <= sampled.length && ZOMBIES.size() == 3 && sampling.level().getEntity(ZOMBIES.get(1)) instanceof LivingEntity z) {
            lastT = t;
            series += String.format(java.util.Locale.ROOT, "%.1f:%s ", t, miss(sampling, z, sampled).replaceAll(".*punta a ", ""));
        }
    }

    private DevStabTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(DevStabTest::onFrame);
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-estocadas.txt").exists()) {
                ticks = 0;
                DevFastTest.openWorld(mc, "comfyscombat-estocadas");
            }
            return;
        }
        var player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        int s = ticks - 50;
        if (s >= 0 && s % EACH == 0) {
            sampling = null;
            lastT = 0.0;
        }
        if (s < 0) {
            return;
        }
        if (s / EACH >= PARTS.length) {
            mc.stop();
            return;
        }
        Part part = PARTS[s / EACH];
        int in = s % EACH;
        var server = mc.getSingleplayerServer();
        if (in == 0) {
            seen = "";
            next = 99;
            mc.options.setCameraType(part.first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            Item held = part.remote ? Items.AIR : part.item;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(held));
            if (other != null) {
                mc.level.removeEntity(other.getId(), Entity.RemovalReason.DISCARDED);
                other = null;
            }
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                var level = p.serverLevel();
                level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(60), e -> e != p).forEach(Entity::discard);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(held));
                p.setInvulnerable(true);
                p.teleportTo(level, 0.5, -60.0, part.remote ? -3.5 : 0.5, 0.0f, 8.0f);
                ZOMBIES.clear();
                double[] x = { -1.7, 0.1, 1.8 };
                double ahead = part.remote ? 0.0 : part.step == 0 ? 0.0 : part.step * 0.9;
                // (cerca: donde acaba tras avanzar con los dos primeros golpes, a un palmo)
                if (part.close) {
                    ahead = 0.9;
                    x = new double[] { -1.1, 0.0, 1.1 };
                }
                double[] z = { 1.8 + ahead, 2.5 + ahead, 1.5 + ahead };
                for (int i = 0; i < 3; i++) {
                    Zombie zombie = EntityType.ZOMBIE.create(level);
                    zombie.moveTo(0.5 + x[i], -60.0, 0.5 + z[i], 180.0f, 0.0f);
                    zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
                    zombie.setHealth(400.0f);
                    zombie.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0);
                    zombie.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                    zombie.setSilent(true);
                    level.addFreshEntity(zombie);
                    ZOMBIES.add(zombie.getId());
                }
            });
        }
        if (part.remote && in == 5) {
            other = new RemotePlayer(mc.level, new GameProfile(UUID.nameUUIDFromBytes("otro".getBytes()), "Alex9"));
            other.setId(987654);
            other.moveTo(0.5, -60.0, 0.5, 0.0f, 0.0f);
            other.yBodyRot = other.yBodyRotO = other.yHeadRot = other.yHeadRotO = 0.0f;
            other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(part.item));
            mc.level.addEntity(other);
        }
        if (part.sweep && in >= 15) {
            player.setYRot((float) (22.0 * Math.sin(in * 0.75)));
        }
        AbstractClientPlayer who = part.remote ? other : player;
        if (in == 30) {
            next = 0;
            if (part.remote) {
                // (lo mismo que llega por la red)
                ClientPayloadHandler.onFistAnim(new com.comfyghoster.comfyscombat.FistAnimPayload(other.getId(),
                        com.comfyghoster.comfyscombat.FistAction.STRIKE.ordinal(), part.combo, part.step, ZOMBIES.get(1)));
            } else {
                // (el servidor comprueba el orden: se dan los golpes desde el primero)
                FistController.startStep(player, part.combo, 0);
            }
            startedAt = part.remote || part.step == 0 ? HitStop.localTime(who.getId(), FxClock.now()) : -1.0;
        }
        if (!part.remote && in > 30 && startedAt < 0.0) {
            if (FistController.state == FistController.State.STRIKING && FistController.step == part.step) {
                startedAt = HitStop.localTime(who.getId(), FxClock.now());
            } else if (in % 2 == 0) {
                net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
            }
        }
        Strike strike = Strike.of(part.combo, part.step);
        sampling = in > 30 ? who : null;
        sampled = strike;
        if (in == EACH - 1) {
            StringBuilder hurt = new StringBuilder();
            for (int id : ZOMBIES) {
                if (mc.level.getEntity(id) instanceof LivingEntity zombie) {
                    hurt.append(Math.round(400.0f - zombie.getHealth())).append(' ');
                }
            }
            ComfysCombat.LOGGER.info("[DevStabTest] {}: pinchazos {}| dano a cada zombi {} | {}", part.name, seen, hurt, series);
            series = "";
        }
    }

    // Grados que se desvía la punta del enemigo, vista desde arriba (de pie: la animación entera, con todas las capas)
    private static String miss(AbstractClientPlayer player, LivingEntity target, Strike strike) {
        if (target == null) {
            return "-";
        }
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        var stack = dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAnimLayer(player);
        Vec3f arm = stack.get3DTransform("rightArm", TransformType.ROTATION, partial, Vec3f.ZERO);
        Vec3f at = stack.get3DTransform("rightArm", TransformType.POSITION, partial, new Vec3f(-5.0f, 2.0f, 0.0f));
        Vec3f bend = stack.get3DTransform("rightArm", TransformType.BEND, partial, Vec3f.ZERO);
        Vec3f item = stack.get3DTransform("rightItem", TransformType.ROTATION, partial, Vec3f.ZERO);
        Vec3f body = stack.get3DTransform("body", TransformType.ROTATION, partial, Vec3f.ZERO);
        Quaternionf turned = new Quaternionf().rotationZYX(arm.getZ(), arm.getY(), arm.getX());
        Vector3f hand = new Quaternionf().rotationX(bend.getY()).transform(new Vector3f(-1.0f, 6.0f, -2.0f)).add(0.0f, 4.0f, 0.0f);
        turned.transform(hand).add(at.getX(), at.getY(), at.getZ());
        Vector3f blade = new Quaternionf(turned).rotateX(bend.getY()).rotateX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI)
                .mul(new Quaternionf().rotationZYX(item.getZ(), item.getY(), item.getX())).transform(new Vector3f(0.0f, 1.0f, 0.0f));
        // (la punta: la mano más la hoja)
        Vector3f tip = new Vector3f(blade).mul(14.0f).add(hand);
        new Quaternionf().rotationZYX(body.getZ(), -body.getY(), -body.getX()).transform(tip);
        double left = Math.toDegrees(Math.atan2(tip.x, -tip.z));
        Vec3 to = target.position().subtract(player.position());
        double wanted = net.minecraft.util.Mth.wrapDegrees(player.yBodyRot - Math.toDegrees(Math.atan2(-to.x, to.z)));
        return String.format(java.util.Locale.ROOT, "enemigo a %.0f, punta a %.0f/%.0f", wanted, left, Math.hypot(tip.x, tip.z));
    }
}
