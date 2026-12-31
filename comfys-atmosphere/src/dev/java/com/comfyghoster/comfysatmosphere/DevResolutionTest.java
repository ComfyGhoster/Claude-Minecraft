package com.comfyghoster.comfysatmosphere;

import java.util.UUID;

import com.comfyghoster.comfysatmosphere.post.Resolution;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import org.lwjgl.glfw.GLFW;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). Prueba "resol" (run/comfysatmosphere-resol.txt; ver DevTests)
// LA RESOLUCION 3D (2026-12-30). Cada caso dura 24 ticks: se pone, y en el 22 se captura al acabar un fotograma (con la interfaz)
final class DevResolutionTest {
    private DevResolutionTest() {
    }

    private record Case(String name, int percent, boolean all, Runnable extra) {
    }

    private static String pending = "";
    private static boolean hooked;
    private static boolean pause;
    private static boolean inventory;
    private static final Minecraft MC = Minecraft.getInstance();

    // (con run/comfysatmosphere-resol2.txt: solo la espuma a 200 % y el contorno brillante)
    private static final java.util.List<Case> CASES = new java.io.File(MC.gameDirectory, "comfysatmosphere-resol2.txt").exists() ? pond() : java.util.List.of(
            new Case("100", 100, false, () -> { }),
            new Case("75", 75, false, () -> { }),
            new Case("50", 50, false, () -> { }),
            new Case("25", 25, false, () -> { }),
            new Case("200", 200, false, () -> { }),
            new Case("50-inventario", 50, false, () -> inventory = true),
            new Case("50-pausa", 50, false, () -> pause = true),
            new Case("50-todo", 50, true, () -> { }),
            new Case("75-todo-inventario", 75, true, () -> inventory = true),
            new Case("75-todo-pausa", 75, true, () -> pause = true),
            new Case("50-tercera-brillo", 50, false, () -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT)),
            new Case("50-ventana", 50, false, () -> GLFW.glfwSetWindowSize(MC.getWindow().getWindow(), 1101, 733)),
            new Case("50-ventana-todo", 50, true, () -> { }),
            new Case("100-ventana", 100, true, () -> { }),
            new Case("50-recarga", 50, false, () -> MC.reloadResourcePacks()),
            new Case("50-recarga2", 50, false, () -> { }),
            new Case("50-recarga3", 50, false, () -> { }),
            new Case("100-fin", 100, false, () -> { }));

    private static java.util.List<Case> pond() {
        java.util.List<Case> out = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            out.add(new Case("a" + i + "-100", 100, false, () -> Config.SHORE_FOAM.set(true)));
        }
        for (int i = 0; i < 5; i++) {
            out.add(new Case("b" + i + "-200", 200, false, () -> { }));
        }
        for (int i = 0; i < 3; i++) {
            out.add(new Case("c" + i + "-200-sin", 200, false, () -> Config.SHORE_FOAM.set(false)));
        }
        return out;
    }

    // Una charca con orilla de arena delante del jugador (para la espuma)
    private static void buildPond(net.minecraft.server.level.ServerPlayer p) {
        net.minecraft.core.BlockPos o = p.blockPosition();
        for (int x = -10; x <= 10; x++) {
            for (int z = -3; z <= 18; z++) {
                for (int y = -4; y <= 8; y++) {
                    boolean water = Math.abs(x) < 8 && z > 1 && z < 14 && y < 0 && y > -4;
                    p.serverLevel().setBlock(o.offset(x, y, z), (y >= 0 ? net.minecraft.world.level.block.Blocks.AIR : water
                            ? net.minecraft.world.level.block.Blocks.WATER : net.minecraft.world.level.block.Blocks.SAND).defaultBlockState(), 2);
                }
            }
        }
    }

    static void run(Minecraft mc, MinecraftServer server, UUID id, int s) {
        if (s == 0) {
            if (!hooked) {
                hooked = true;
                NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> {
                    if (!pending.isEmpty()) {
                        ComfysAtmosphere.LOGGER.info("[DevTests] resol {}: {} fps · en el fotograma: {} · gui {}x{}", pending, mc.getFps(),
                                Resolution.stats(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                        shot(mc, "resol-" + pending);
                        pending = "";
                    }
                });
            }
            Config.GRAPHICS_PRESET.set(Config.GraphicsPreset.MAXIMUM);
            GLFW.glfwRestoreWindow(mc.getWindow().getWindow());
            GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1600, 900);
            travel(server, id, net.minecraft.world.level.biome.Biomes.FOREST, 3500L);
            mc.options.hideGui = false;
            onServer(server, id, p -> {
                p.getInventory().add(new ItemStack(Items.DIAMOND_SWORD));
                p.getInventory().add(new ItemStack(Items.TORCH, 12));
                p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 99999));
            });
            return;
        }
        if (s == 60 && new java.io.File(MC.gameDirectory, "comfysatmosphere-resol2.txt").exists()) {
            onServer(server, id, p -> buildPond(p));
        }
        int at = s - 240;
        if (at < 0) {
            return;
        }
        int i = at / 24;
        int k = at % 24;
        if (i >= CASES.size()) {
            Config.RESOLUTION_SCALE.set(100);
            mc.stop();
            return;
        }
        Case c = CASES.get(i);
        if (k == 0) {
            pause = false;
            inventory = false;
            Config.RESOLUTION_SCALE.set(c.percent());
            Config.RESOLUTION_INTERFACE.set(c.all());
            c.extra().run();
        } else if (k == 22) {
            pending = c.name();
        }
        // (DevTests cierra las pantallas en cada tick: se vuelven a abrir)
        if (inventory) {
            mc.setScreen(new InventoryScreen(mc.player));
        } else if (pause) {
            mc.setScreen(new PauseScreen(true) {
                @Override
                public boolean isPauseScreen() {
                    return false;
                }
            });
        }
    }
}
