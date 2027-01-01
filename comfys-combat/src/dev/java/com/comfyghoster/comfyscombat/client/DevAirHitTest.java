package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-pegaraire.txt): pegar en el aire con clics de verdad, uno cada 3 ticks, a puño y con espada, con el ritmo de antes y con
// el de ahora. Cuenta los golpes que SALEN antes de tocar el suelo en un salto normal, y los ticks que tarda en salir uno tras un dash en el aire
public final class DevAirHitTest {
    private static final int EACH = 50;
    private static int ticks = -1;
    private static int hits;
    private static int clicks;
    private static int firstHit;
    private static long lastStep;
    private static int air;
    private static net.minecraft.world.entity.animal.IronGolem husk;

    private DevAirHitTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-pegaraire.txt").exists()) {
                ticks = 0;
                DevFastTest.openWorld(mc, "comfyscombat-pegaraire");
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
        // {espada, dash, ritmo de antes}; cada caso, dos veces
        int kind = run / 2;
        if (kind >= 8) {
            mc.stop();
            return;
        }
        boolean sword = (kind & 1) != 0;
        boolean dash = (kind & 2) != 0;
        FistController.devSlowAir = (kind & 4) == 0;
        if (in == 0) {
            player.setItemInHand(InteractionHand.MAIN_HAND, sword ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
            mc.getSingleplayerServer().execute(() -> {
                var p = mc.getSingleplayerServer().getPlayerList().getPlayer(player.getUUID());
                p.setItemInHand(InteractionHand.MAIN_HAND, sword ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
                // (un blanco que no se mueve, con mucha vida: así se ve si el servidor da por buenos los golpes)
                if (husk != null) {
                    husk.discard();
                }
                husk = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(p.serverLevel());
                husk.setNoAi(true);
                husk.moveTo(0.5, -60.0, 2.6, 180.0f, 0.0f);
                p.serverLevel().addFreshEntity(husk);
            });
            hits = clicks = air = 0;
            firstHit = -1;
        }
        KeyMapping.set(mc.options.keyJump.getKey(), in >= 20 && in < 22);
        if (dash && (in == 23 || in == 24)) {
            KeyMapping key = java.util.Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.comfysmovements.dash")).findFirst().orElseThrow();
            key.setDown(in == 23);
            if (in == 23) {
                KeyMapping.click(key.getKey());
            }
        }
        int from = dash ? 28 : 22;
        if (in >= from && !player.onGround()) {
            air++;
            if ((in - from) % 3 == 0) {
                KeyMapping.click(mc.options.keyAttack.getKey());
                clicks++;
            }
        }
        if (FistController.state == FistController.State.STRIKING && FistController.stepStartedAt != lastStep) {
            lastStep = FistController.stepStartedAt;
            if (!player.onGround()) {
                hits++;
                if (firstHit < 0) {
                    firstHit = in - from;
                }
            }
        }
        if (in == EACH - 1) {
            ComfysCombat.LOGGER.info("[DevAirHitTest] {} {} {}: {} clics en {} ticks de aire -> {} golpes, el primero a los {} ticks, daño hecho {}",
                    FistController.devSlowAir ? "ANTES" : "AHORA", sword ? "espada" : "puños", dash ? "tras dash" : "salto", clicks, air, hits, firstHit, husk.getMaxHealth() - husk.getHealth());
        }
    }
}
