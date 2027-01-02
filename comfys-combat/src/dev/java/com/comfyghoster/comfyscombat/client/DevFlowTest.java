package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.ServerGuard;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-flujo.txt), con datos en el registro ("[DevFlowTest]"):
//  1) EL GIRO EN EL AIRE: se carga, se salta y se suelta; cuántos ticks pasan hasta que gira, y cuántos habrían pasado con la regla de antes
//  2) LA LUZ DE LAS ESTELAS al sol, bajo hojas, de noche, de noche con una antorcha y encerrado, con un tajo y una foto en cada sitio
//  3) PUÑOS CONTRA FILO: el daño que pasa al cubrirse y al hacer parry contra un husk con y sin espada, a puño y con espada
//  4) LOS PASOS DE BOXEO: fotos andando en guardia hacia delante y de lado
public final class DevFlowTest {
    private static final int CASE = 62;
    private static int ticks = -1;
    private static int releasedAt = -1;
    private static boolean spun;
    private static boolean oldDone;

    private DevFlowTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-flujo.txt").exists()) {
                ticks = 0;
                DevFastTest.openWorld(mc, "comfyscombat-flujo");
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 20) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            give(mc, new ItemStack(Items.IRON_SWORD));
        }
        player.setXRot(0.0f);
        int spins = t - 40;
        if (spins >= 0 && spins < CASE * 4) {
            player.setYRot(0.0f);
            spin(mc, player, spins / CASE, spins % CASE);
            return;
        }
        int light = spins - CASE * 4;
        if (light >= 0 && light < 200) {
            light(mc, player, light / 40, light % 40);
            return;
        }
        int guard = light - 200;
        if (guard >= 0 && guard < 240) {
            guard(mc, guard / 40, guard % 40);
            return;
        }
        int walk = guard - 240;
        if (walk >= 0 && walk < 120) {
            walk(mc, player, walk / 30, walk % 30);
        } else if (walk >= 120 && walk < 240) {
            bow(mc, player, (walk - 120) / 60, (walk - 120) % 60);
        } else if (walk == 245) {
            mc.stop();
        }
    }

    // 0 = salto normal, 1 = doble salto, 2 = volando, 3 = salto con el gran giro
    private static void spin(Minecraft mc, LocalPlayer player, int which, int in) {
        Options o = mc.options;
        int hold = which == 3 ? CASE - 16 : 8 + Config.spinChargeTicks() + 4;
        int jump = Math.min(hold, CASE - 20);
        if (in == 0) {
            releasedAt = -1;
            spun = false;
            oldDone = false;
        }
        if (which == 2) {
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = in < CASE - 4;
            player.setDeltaMovement(0.0, in < 10 ? 0.3 : 0.0, 0.2);
        }
        o.keyAttack.setDown(in >= 1 && in < jump + 3);
        o.keyJump.setDown(which != 2 && in >= jump && in < jump + 2 || which == 1 && in == jump + 4);
        if (which == 1) {
            o.keyAttack.setDown(in >= 1 && in < jump + 7);
        }
        int release = which == 1 ? jump + 7 : jump + 3;
        if (in == release) {
            releasedAt = in;
        }
        if (releasedAt >= 0) {
            var action = SpinAnimator.currentAction(player);
            if (!spun && action != null && !action.isChargeStart()) {
                spun = true;
                log("giro caso=" + which + " AHORA sale " + (in - releasedAt) + " ticks después (" + action + ", en el suelo=" + player.onGround() + ")");
            }
            if (!oldDone && !MovementsCompat.isEvading(player) && !MovementsCompat.isEvadePressed()) {
                oldDone = true;
                log("giro caso=" + which + " ANTES habría salido " + (in - releasedAt) + " ticks después");
            }
        }
    }

    private static void light(Minecraft mc, LocalPlayer player, int place, int in) {
        String[] names = { "sol", "hojas", "noche", "noche-antorcha", "cueva" };
        if (in == 0) {
            mc.options.keyAttack.setDown(false);
            server(mc, p -> {
                var level = p.serverLevel();
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                p.teleportTo(level, 0.5, -60.0, 0.5, 0.0f, 0.0f);
                level.setDayTime(place >= 2 && place != 4 ? 18000L : 6000L);
                Block roof = place == 1 ? Blocks.OAK_LEAVES : place == 4 ? Blocks.STONE : Blocks.AIR;
                for (BlockPos pos : BlockPos.betweenClosed(-7, -56, -7, 7, -56, 7)) {
                    level.setBlockAndUpdate(pos, roof.defaultBlockState());
                }
                for (BlockPos pos : BlockPos.betweenClosed(-7, -60, -7, 7, -57, 7)) {
                    boolean wall = Math.abs(pos.getX()) == 7 || Math.abs(pos.getZ()) == 7;
                    level.setBlockAndUpdate(pos, (place == 4 && wall ? Blocks.STONE : Blocks.AIR).defaultBlockState());
                }
                if (place == 3) {
                    level.setBlockAndUpdate(new BlockPos(2, -60, 1), Blocks.TORCH.defaultBlockState());
                }
            });
        }
        player.setYRot(0.0f);
        if (in == 30) {
            log("luz " + names[place] + " = " + com.comfyghoster.comfyscore.api.client.WorldLight.at(mc.level, player.position().add(0.0, player.getBbHeight() * 0.7, 0.0)));
            FistAnimator.playStrike(player, Strike.TWO_HAND_SWEEP, 80, 1);
        }
        if (in == 35) {
            shot(mc, "luz-" + names[place]);
        }
    }

    // El arco tensado al saltar: la altura del salto sin arco y con él, y cuánto tarda en volver al suelo (flota al bajar)
    private static double floor;
    private static double top;
    private static int air;

    private static void bow(Minecraft mc, LocalPlayer player, int which, int in) {
        if (in == 0) {
            give(mc, which == 0 ? ItemStack.EMPTY : new ItemStack(Items.BOW));
            server(mc, p -> p.getInventory().add(new ItemStack(Items.ARROW, 8)));
            floor = player.getY();
            top = 0.0;
            air = 0;
        }
        mc.options.keyUse.setDown(which == 1 && in >= 8 && in < 58);
        mc.options.keyJump.setDown(in >= 20 && in < 22);
        top = Math.max(top, player.getY() - floor);
        air += player.onGround() ? 0 : 1;
        if (in == 59) {
            log((which == 0 ? "salto sin arco" : "salto tensando el arco") + ": sube " + String.format(java.util.Locale.ROOT, "%.2f", top) + " bloques, " + air
                    + " ticks en el aire");
        }
    }

    // {con espada el husk, parry, con espada el jugador}
    private static final boolean[][] GUARDS = { { true, false, false }, { true, true, false }, { false, false, false }, { false, true, false },
            { true, false, true }, { true, true, true } };

    private static void guard(Minecraft mc, int which, int in) {
        boolean[] c = GUARDS[which];
        if (in == 0) {
            give(mc, c[2] ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
            server(mc, p -> {
                p.serverLevel().setDayTime(6000L);
                for (BlockPos pos : which > 0 ? java.util.List.<BlockPos>of() : BlockPos.betweenClosed(-7, -60, -7, 7, -56, 7)) {
                    p.serverLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                }
                p.setHealth(p.getMaxHealth());
                p.invulnerableTime = 0;
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
            });
        }
        if (in == 10 && !c[1] || in == 28 && c[1]) {
            server(mc, p -> ServerGuard.devGuard(p, true));
            FistAnimator.playGuard(mc.player);
        }
        if (in == 29) {
            server(mc, p -> {
                Husk husk = EntityType.HUSK.create(p.serverLevel());
                husk.setNoAi(true);
                husk.moveTo(0.5, -60.0, 2.0, 180.0f, 0.0f);
                if (c[0]) {
                    husk.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                }
                p.serverLevel().addFreshEntity(husk);
                float before = p.getHealth();
                p.hurt(p.damageSources().mobAttack(husk), 8.0f);
                log("guardia: husk " + (c[0] ? "con espada" : "a puño") + ", jugador " + (c[2] ? "con espada" : "a puño") + ", "
                        + (c[1] ? "PARRY" : "bloqueo") + ": de 8 de daño pasa " + (before - p.getHealth()));
                husk.discard();
                ServerGuard.devGuard(p, false);
            });
        }
        // (la segunda, en primera persona)
        if (in == 20) {
            mc.options.setCameraType(which == 1 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
        }
        if (in == 32 || in == 37) {
            shot(mc, "guardia-" + which + (in == 37 ? "-texto" : ""));
        }
    }

    private static void walk(Minecraft mc, LocalPlayer player, int which, int in) {
        if (in == 0) {
            give(mc, ItemStack.EMPTY);
            FistAnimator.playGuard(player);
            mc.options.setCameraType(which == 3 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
        }
        player.setYRot(which == 0 ? 50.0f : 0.0f);
        mc.options.keyUp.setDown(which != 1 && which != 2);
        mc.options.keyLeft.setDown(which == 1);
        mc.options.keyDown.setDown(which == 2);
        if (in >= 14 && in < 26 && in % 3 == 2) {
            shot(mc, "pasos-" + which + "-" + in);
        }
        if (in == 29) {
            mc.options.keyUp.setDown(false);
            mc.options.keyLeft.setDown(false);
            mc.options.keyDown.setDown(false);
        }
    }

    private static void give(Minecraft mc, ItemStack stack) {
        mc.player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        server(mc, p -> p.setItemInHand(InteractionHand.MAIN_HAND, stack.copy()));
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void log(String text) {
        ComfysCombat.LOGGER.info("[DevFlowTest] {}", text);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-flujo-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
