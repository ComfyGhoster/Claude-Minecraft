package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.Arrays;
import java.util.Locale;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.duel.ZombieFeedGoal;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-zombihambre.txt): un zombi malherido peleando contigo, 1) con pan: se aparta o corre, y come; 2) sin comida y con un cerdo
// cerca: lo caza y se come su carne; 3) sano y con pan: no hace nada de eso; 4) malherido, sin comida y con un cerdo CON NOMBRE: no lo toca
public final class DevHungryZombieTest {
    private static final int EACH = 260;
    private static final String[] NAMES = { "herido con un cerdo cerca", "herido con cerdo con nombre", "sano con pan", "herido con pan" };
    private static int ticks = -1;
    private static Husk zombie;
    private static Pig pig;
    private static float top;
    private static double far;
    private static int ateAt;
    private static int shots;

    private DevHungryZombieTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-zombihambre.txt").exists()) {
                ticks = 0;
                DevFastTest.openWorld(mc, "comfyscombat-zombihambre");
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
        int s = ticks - 60;
        if (s < 0) {
            return;
        }
        int run = s / EACH;
        int in = s % EACH;
        if (run >= NAMES.length) {
            mc.stop();
            return;
        }
        var server = mc.getSingleplayerServer();
        if (in == 0) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (zombie != null && in > 5) {
            // (mirando siempre al zombi, para las fotos)
            player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, zombie.getEyePosition());
        }
        server.execute(() -> step(server.getPlayerList().getPlayer(player.getUUID()), run, in));
        if (zombie != null && !zombie.getOffhandItem().isEmpty() && shots < 6 && in % 8 == 0) {
            Screenshot.grab(mc.gameDirectory, "zombihambre-" + run + "-" + shots++ + ".png", mc.getMainRenderTarget(), message -> {
            });
        }
    }

    private static void step(ServerPlayer p, int run, int in) {
        if (in == 0) {
            p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
            p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 10.0f);
            p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000.0);
            p.setHealth(1000.0f);
            zombie = EntityType.HUSK.create(p.serverLevel());
            zombie.moveTo(0.5, -60.0, 3.0, 180.0f, 0.0f);
            zombie.setPersistenceRequired();
            p.serverLevel().addFreshEntity(zombie);
            ZombieFeedGoal.setFood(zombie, run >= 2 ? new ItemStack(Items.BREAD) : ItemStack.EMPTY);
            zombie.setHealth(run == 2 ? 20.0f : 6.0f);
            zombie.setTarget(p);
            pig = null;
            if (run < 2) {
                pig = EntityType.PIG.create(p.serverLevel());
                pig.moveTo(6.5, -60.0, 6.5, 0.0f, 0.0f);
                if (run == 1) {
                    pig.setCustomName(net.minecraft.network.chat.Component.literal("Lola"));
                }
                p.serverLevel().addFreshEntity(pig);
            }
            // (cazando siempre que pueda, para no depender de la suerte)
            com.comfyghoster.comfyscombat.Config.MOB_HUNT_CHANCE.set(1.0);
            Arrays.fill(ZombieFeedGoal.STATS, 0);
            top = zombie.getHealth();
            far = 0.0;
            ateAt = -1;
            shots = 0;
            return;
        }
        p.setHealth(1000.0f);
        top = Math.max(top, zombie.getHealth());
        far = Math.max(far, zombie.distanceTo(p));
        if (ateAt < 0 && ZombieFeedGoal.STATS[0] > 0) {
            ateAt = in;
        }
        if (in == EACH - 1) {
            ComfysCombat.LOGGER.info(String.format(Locale.ROOT, "[DevHungryZombieTest] %s: comio %d veces (la primera a los %d ticks), vida maxima alcanzada %.1f, se alejo hasta %.1f, cacerias %d, animales cazados %d, al final a %.1f bloques de ti y %s, cerdo %s",
                    NAMES[run], ZombieFeedGoal.STATS[0], ateAt, top, far, ZombieFeedGoal.STATS[1], ZombieFeedGoal.STATS[2], zombie.distanceTo(p),
                    zombie.getTarget() == p ? "atacandote" : "sin atacarte", pig == null ? "-" : pig.isAlive() ? "vivo" : "muerto"));
        }
    }
}
