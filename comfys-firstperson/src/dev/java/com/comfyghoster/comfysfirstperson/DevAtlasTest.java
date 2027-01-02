package com.comfyghoster.comfysfirstperson;

import java.io.File;
import java.nio.file.Files;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

// PRUEBA (con run/comfysfirstperson-atlas.txt): el Atlas de Comfy's Atlas a dos manos en primera persona (mirando al frente y abajo) y en
// tercera persona. Mientras el juego sigue abierto, cada vez que cambia run/atlas-ajustes.txt (líneas "clave=valor": BOOK_* de Poses o
// rotX/offX/... de AtlasItemRenderer) se aplican los valores y se repiten las capturas fp-atlas-<n>-*.png. Con "fin" en el archivo, se cierra
final class DevAtlasTest {
    private static long lastModified = -1L;
    private static int round;
    private static int shotStart = -1;

    private DevAtlasTest() {
    }

    // Con run/atlas-abrir.txt además: sacarlo del bolsillo y abrirlo, en primera persona y por delante (fp-abrir-<vista>-<tick>.png)
    private static void openTest(Minecraft mc, net.minecraft.client.player.LocalPlayer p, int t) {
        int view = t / 60;
        int in = t % 60;
        if (view == 2) {
            // Corriendo, saltando y mirando arriba y abajo: el libro no se tiene que mover de la pantalla
            if (in == 0) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(10.0f);
            }
            mc.options.keyUp.setDown(in >= 8 && in < 40);
            mc.options.keySprint.setDown(in >= 8 && in < 40);
            mc.options.keyJump.setDown(in >= 28 && in < 34);
            if (in >= 42) {
                p.setXRot(in < 50 ? -35.0f : 55.0f);
            }
            if (in == 6 || in == 16 || in == 19 || in == 22 || in == 25 || in == 31 || in == 34 || in == 48 || in == 56) {
                DevFirstPersonTest.shot(mc, "abrir-corre-" + in);
            }
            return;
        }
        if (view > 2) {
            mc.stop();
            return;
        }
        if (in == 0) {
            mc.options.setCameraType(view == 0 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            p.setXRot(view == 0 ? 20.0f : 5.0f);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        } else if (in == 12) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
        }
        if (in >= 46) {
            try {
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] {} {}: {}", view, in, Class.forName("com.comfyghoster.comfysatlas.client.BookLife")
                        .getMethod("debug", net.minecraft.client.player.AbstractClientPlayer.class, boolean.class).invoke(null, p, false));
            } catch (ReflectiveOperationException e) {
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] sin libro: {}", e.toString());
            }
        }
        if (in >= 14 && in <= 44 && (in - 14) % 3 == 0 || in == 56) {
            DevFirstPersonTest.shot(mc, "abrir-" + (view == 0 ? "ojos-" : "frente-") + in);
        }
    }

    // Con run/atlas-agachado.txt: agacharse con el libro abierto en las manos, desde los ojos, de frente y de lado (fp-agachado-<vista>-<tick>.png)
    private static void crouchTest(Minecraft mc, net.minecraft.client.player.LocalPlayer p, int t) {
        int view = t / 90, in = t % 90;
        if (view == 4) {
            // EL CUERPO con el libro, desde los ojos: de pie mirando al frente y abajo; y agachado, igual (el libro, en el pecho)
            if (in == 0) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            mc.options.keyShift.setDown(in >= 45 && in < 80);
            p.setXRot(in < 20 || in >= 50 && in < 60 ? 10.0f : in < 32 || in >= 60 && in < 70 ? 50.0f : 80.0f);
            if (in == 18 || in == 30 || in == 42 || in == 47 || in == 49 || in == 58 || in == 68 || in == 78 || in == 83 || in == 88) {
                DevFirstPersonTest.shot(mc, "cuerpo-" + in);
            }
            return;
        }
        if (view > 4) {
            mc.stop();
            return;
        }
        if (view >= 2) {
            // La M con el libro ya en la mano: a la cara y fundido; y Escape
            if (in == 0) {
                mc.options.setCameraType(view == 2 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
                p.setXRot(view == 2 ? 12.0f : 0.0f);
            } else if (in == 30) {
                net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_M, 0));
            } else if (in == 52 && mc.screen != null) {
                // (dentro del libro no lo cierra)
                mc.screen.mouseClicked(mc.screen.width / 2.0, mc.screen.height / 2.0, 0);
                mc.screen.mouseReleased(mc.screen.width / 2.0, mc.screen.height / 2.0, 0);
            } else if (in == 58 && mc.screen != null) {
                // (y fuera, sí: en la segunda vuelta, con Escape)
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] clic fuera con {}", mc.screen.getClass().getSimpleName());
                if (view == 2) {
                    mc.screen.mouseClicked(2.0, 2.0, 0);
                } else {
                    mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
                }
            } else if (in == 80) {
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] después: pantalla {}", mc.screen);
            }
            if (in >= 30 && in <= 43 || in >= 58 && in <= 70) {
                DevFirstPersonTest.shot(mc, "cara-" + (view == 2 ? "ojos-" : "fuera-") + in);
            }
            return;
        }
        if (in == 0) {
            mc.options.setCameraType(view == 0 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            p.setXRot(view == 0 ? 12.0f : 0.0f);
            p.getInventory().selected = 1;
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }
        mc.options.keyShift.setDown(in >= 44 && in < 70);
        if (view == 1) {
            // (a partir de ahí, medio de lado)
            float turn = in >= 58 ? 60.0f : 0.0f;
            p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.getYRot() + turn;
        }
        if (in == 42 || in == 47 || in == 50 || in == 56 || in == 66 || in == 73 || in == 84) {
            DevFirstPersonTest.shot(mc, "agachado-" + (view == 0 ? "ojos-" : "fuera-") + in);
        }
    }

    // Con run/atlas-leer.txt: la tecla M con espada y escudo, desde los ojos y por delante (fp-leer-<vista>-<tick>.png); en la tercera vuelta, un clic mientras lo saca
    private static void readTest(Minecraft mc, net.minecraft.client.player.LocalPlayer p, int t) {
        int view = t / 80;
        int in = t % 80;
        if (view == 5) {
            // Con el Atlas ya abierto en la mano, la M: no se repite la apertura
            if (in == 0) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(20.0f);
                p.getInventory().selected = 1;
            } else if (in == 46) {
                net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_M, 0));
            } else if (in == 62 && mc.screen != null) {
                mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
            }
            if (in >= 46 && in <= 72) {
                DevFirstPersonTest.shot(mc, "leer-mano-" + in);
            }
            return;
        }
        if (view > 5) {
            mc.stop();
            return;
        }
        if (view > 2) {
            // Con el Atlas en la mano, pasa a la espada
            if (in == 0) {
                mc.options.setCameraType(view == 4 ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
                p.setXRot(view == 4 ? 5.0f : 20.0f);
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var sp = server.getPlayerList().getPlayers().get(0);
                    sp.getInventory().clearContent();
                    sp.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                    sp.getInventory().setItem(1, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
                });
                p.getInventory().selected = 1;
            } else if (in == 46) {
                p.getInventory().selected = 0;
            }
            if (in >= 44 && in <= 64) {
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] {} {}: se ve {}, inventario {}", view, in, p.getMainHandItem(), p.getInventory().getSelected());
                DevFirstPersonTest.shot(mc, "leer-cambio-" + (view == 4 ? "frente-" : "ojos-") + in);
            }
            return;
        }
        if (in == 0) {
            mc.options.setCameraType(view == 1 ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            p.setXRot(view == 1 ? 5.0f : 20.0f);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var sp = server.getPlayerList().getPlayers().get(0);
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
                // (el libro, guardado en la mochila)
                sp.getInventory().setItem(20, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
            });
        } else if (in == 16) {
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_M, 0));
        } else if (in == 22 && view == 2) {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.client.event.InputEvent.MouseButton.Pre(0, 1, 0));
        } else if (in == 48 && mc.screen != null) {
            mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
        }
        if (in >= 14 && in <= 74) {
            var sp = mc.getSingleplayerServer().getPlayerList().getPlayers().get(0);
            ComfysFirstPerson.LOGGER.info("[DevAtlasTest] {} {}: se ve {} + {}, inventario {}, servidor {} + {}, pantalla {}", view, in, p.getMainHandItem(), p.getOffhandItem(),
                    p.getInventory().getSelected(), sp.getMainHandItem(), sp.getOffhandItem(), mc.screen == null ? "no" : mc.screen.getClass().getSimpleName());
        }
        if (view < 2 && in >= 15 && in <= 75 && (in < 32 || in > 46 && in % 2 == 1)) {
            DevFirstPersonTest.shot(mc, "leer-" + (view == 0 ? "ojos-" : "frente-") + in);
        }
    }

    static void tick(Minecraft mc, int t) {
        mc.options.pauseOnLostFocus = false;
        if (new File(mc.gameDirectory, "atlas-agachado.txt").exists() && t >= 60) {
            if (mc.screen != null && !mc.screen.getClass().getSimpleName().equals("AtlasScreen")) {
                mc.setScreen(null);
            }
            crouchTest(mc, mc.player, t - 60);
            return;
        }
        if (new File(mc.gameDirectory, "atlas-leer.txt").exists() && t >= 60) {
            readTest(mc, mc.player, t - 60);
            return;
        }
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        var p = mc.player;
        if (t == 20) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.setYRot(0.0f);
            p.setXRot(10.0f);
        }
        if (t < 60) {
            return;
        }
        if (new File(mc.gameDirectory, "atlas-abrir.txt").exists()) {
            openTest(mc, p, t - 60);
            return;
        }
        File f = new File(mc.gameDirectory, "atlas-ajustes.txt");
        if (shotStart < 0 && t % 10 == 0) {
            long m = f.exists() ? f.lastModified() : 0L;
            if (m != lastModified) {
                lastModified = m;
                if (apply(f)) {
                    mc.stop();
                    return;
                }
                round++;
                shotStart = t;
            }
        }
        if (shotStart < 0) {
            return;
        }
        int s = t - shotStart + offset;
        // (la ventana de pruebas no captura el ratón: el golpe se repite a mano mientras se "pica")
        if (mc.options.keyAttack.isDown() && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                && mc.gameMode.continueDestroyBlock(hit.getBlockPos(), hit.getDirection())) {
            p.swing(InteractionHand.MAIN_HAND);
        }
        String n = "atlas-" + round + "-";
        if (s >= 246 && s < 270) {
            DevFirstPersonTest.shot(mc, n + "puno-" + s);
        } else if (s >= 302 && s < 334) {
            DevFirstPersonTest.shot(mc, n + "lado-" + s);
        } else if (s >= 346 && s < 366) {
            DevFirstPersonTest.shot(mc, n + "suelo-" + s);
        }
        if (s >= 1200) {
            for (int[] r : new int[][] { { 1219, 14 }, { 1259, 14 }, { 1299, 24 }, { 1349, 24 }, { 1389, 24 }, { 1440, 12 }, { 1470, 12 }, { 1500, 16 }, { 1530, 12 }, { 1560, 12 } }) {
                if (s >= r[0] && s < r[0] + r[1]) {
                    DevFirstPersonTest.shot(mc, n + "tajada-" + s);
                }
            }
            var c = moves(p);
            if (!c.isEmpty()) {
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] s={} {} bloque={}", s, c, mc.hitResult.getType());
            }
        }
        if (side) {
            // (el cuerpo de perfil a la cámara)
            p.yBodyRot = p.yBodyRotO = p.yHeadRot = p.yHeadRotO = p.getYRot() - 70.0f;
        }
        if (s == 1430 || s == 1460 || s == 1490 || s == 1520 || s == 1550 || s == 1580) {
            blocks(mc, 1, net.minecraft.world.level.block.Blocks.AIR);
        }
        switch (s) {
            case 0 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(10.0f);
            }
            case 15 -> DevFirstPersonTest.shot(mc, n + "frente");
            case 16 -> p.setXRot(45.0f);
            case 30 -> DevFirstPersonTest.shot(mc, n + "abajo");
            case 31 -> p.setXRot(-30.0f);
            case 45 -> DevFirstPersonTest.shot(mc, n + "arriba");
            case 46 -> {
                p.setXRot(15.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 60 -> DevFirstPersonTest.shot(mc, n + "3p");
            // Corriendo y saltando: el libro tiene que quedar en el mismo sitio de la pantalla en todas
            case 61 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(10.0f);
                p.setYRot(0.0f);
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 72, 75, 78 -> DevFirstPersonTest.shot(mc, n + "corre-" + s);
            case 79 -> mc.options.keyJump.setDown(true);
            case 82, 85, 88, 91, 94 -> DevFirstPersonTest.shot(mc, n + "salta-" + s);
            case 95 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 101, 105 -> DevFirstPersonTest.shot(mc, n + "3p-" + s);
            case 106 -> {
                mc.options.keyJump.setDown(false);
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            // Una pared delante
            case 116 -> blocks(mc, 1, net.minecraft.world.level.block.Blocks.STONE);
            case 130 -> DevFirstPersonTest.shot(mc, n + "pared");
            // Picar con pico, hacha y pala
            case 131 -> {
                blocks(mc, 1, net.minecraft.world.level.block.Blocks.AIR);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.OBSIDIAN);
                p.setXRot(20.0f);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
            }
            case 150, 180, 210 -> mc.options.keyAttack.setDown(true);
            case 158, 160, 162, 164, 166 -> DevFirstPersonTest.shot(mc, n + "pico-" + s);
            case 188, 190, 192, 194, 196 -> DevFirstPersonTest.shot(mc, n + "hacha-" + s);
            case 218, 220, 222, 224, 226 -> DevFirstPersonTest.shot(mc, n + "pala-" + s);
            case 168 -> {
                mc.options.keyAttack.setDown(false);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            }
            case 198 -> {
                mc.options.keyAttack.setDown(false);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_SHOVEL));
            }
            case 228 -> mc.options.keyAttack.setDown(false);
            // Picar a mano: primera persona al frente y al suelo, y de lado en tercera
            case 232 -> {
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.STONE);
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
            case 244, 300, 344 -> mc.options.keyAttack.setDown(true);
            case 290, 340, 392 -> mc.options.keyAttack.setDown(false);
            case 292 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                side = true;
            }
            case 342 -> p.setXRot(75.0f);
            case 394 -> {
                side = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(
                        ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
            }
            // La F (inventario) cierra el mapa
            case 402 -> {
                openAtlas(mc);
                boolean open = mc.screen != null;
                if (open) {
                    var key = mc.options.keyInventory.getKey();
                    mc.screen.keyPressed(key.getValue(), 0, 0);
                }
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] mapa abierto={} y tras la tecla del inventario cerrado={}", open, mc.screen == null);
            }
            // Antorcha: la pose de reposo sigue, con ella en cualquiera de las dos manos
            case 404 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                p.setXRot(5.0f);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.TORCH));
            }
            case 434 -> DevFirstPersonTest.shot(mc, n + "antorcha-derecha");
            case 435 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.TORCH));
            }
            case 465 -> DevFirstPersonTest.shot(mc, n + "antorcha-izquierda");
            case 466 -> p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            case 490 -> DevFirstPersonTest.shot(mc, n + "sin-antorcha");
            // La voz: 30 segundos picando obsidiana a mano, contando los gruñidos
            case 491 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.OBSIDIAN);
                if (!listening) {
                    listening = true;
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.sound.PlaySoundEvent.class, e -> {
                        if (e.getOriginalSound() != null && e.getOriginalSound().getLocation().getNamespace().equals("comfysvoice")) {
                            ComfysFirstPerson.LOGGER.info("[DevAtlasTest] voz {} en {}", e.getName(), mc.level == null ? 0 : mc.level.getGameTime());
                        }
                    });
                }
            }
            case 500 -> mc.options.keyAttack.setDown(true);
            case 1100 -> {
                mc.options.keyAttack.setDown(false);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(
                        ResourceLocation.fromNamespaceAndPath("comfysatlas", "atlas"))));
            }
            // TAJADAS: un toque a la hierba (primera persona y de lado), clics seguidos, y tierra manteniendo pulsado
            case 1200 -> {
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.setYRot(0.0f);
                p.setXRot(35.0f);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.SHORT_GRASS);
            }
            case 1220, 1260, 1300, 1306, 1313 -> tap(mc);
            case 1240, 1280 -> {
                side = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.SHORT_GRASS);
            }
            case 1335 -> {
                side = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(20.0f);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.DIRT);
            }
            case 1350, 1390 -> mc.options.keyAttack.setDown(true);
            case 1374, 1414 -> {
                mc.options.keyAttack.setDown(false);
                mc.gameMode.stopDestroyBlock();
                side = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.DIRT);
            }
            // COLOCAR: al frente y al suelo, en primera persona y de lado; varios seguidos; y un cofre (no cuenta)
            case 1430 -> {
                side = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                blocks(mc, 3, net.minecraft.world.level.block.Blocks.STONE);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64));
                serverItem(mc);
                p.setXRot(15.0f);
            }
            case 1441, 1471, 1531, 1561, 1591 -> use(mc);
            case 1501, 1505, 1509 -> use(mc);
            case 1460 -> {
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                side = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 1490 -> {
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                side = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(48.0f);
            }
            case 1520 -> {
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                p.setXRot(55.0f);
            }
            case 1550 -> {
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                side = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 1580 -> {
                side = false;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.setXRot(20.0f);
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.CHEST);
            }
            case 1600 -> {
                blocks(mc, 2, net.minecraft.world.level.block.Blocks.AIR);
                blocks(mc, 3, net.minecraft.world.level.block.Blocks.AIR);
                side = false;
                shotStart = -1;
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] ronda {} hecha", round);
            }
            case 1110 -> {
                p.setXRot(10.0f);
                shotStart = -1;
                ComfysFirstPerson.LOGGER.info("[DevAtlasTest] ronda {} hecha", round);
            }
            default -> {
            }
        }
    }

    private static boolean side;
    // ("solo=tajadas" en el archivo: directamente la parte de las tajadas a la hierba)
    private static int offset;

    private static void serverItem(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> server.getPlayerList().getPlayers().get(0).setItemInHand(InteractionHand.MAIN_HAND,
                new ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 64)));
    }

    private static void use(Minecraft mc) {
        call(mc, "startUseItem");
        ComfysFirstPerson.LOGGER.info("[DevAtlasTest] clic derecho sobre {}", mc.level.getBlockState(((net.minecraft.world.phys.BlockHitResult) mc.hitResult).getBlockPos()));
    }

    private static void tap(Minecraft mc) {
        call(mc, "startAttack");
    }

    private static void call(Minecraft mc, String name) {
        try {
            var m = Minecraft.class.getDeclaredMethod(name);
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            ComfysFirstPerson.LOGGER.warn("[DevAtlasTest] sin clic: {}", e.toString());
        }
    }
    private static boolean listening;

    // Qué golpe a mano está en marcha en Combat
    private static String moves(net.minecraft.client.player.AbstractClientPlayer p) {
        try {
            var swing = Class.forName("com.comfyghoster.comfyscombat.client.MiningSwing");
            var layerOf = swing.getDeclaredMethod("layerOf", net.minecraft.client.player.AbstractClientPlayer.class);
            layerOf.setAccessible(true);
            Object layer = layerOf.invoke(null, p);
            Object placing = Class.forName("com.comfyghoster.comfyscombat.client.PlaceSwing").getMethod("placingArm",
                    net.minecraft.client.player.AbstractClientPlayer.class).invoke(null, p);
            if (!placing.equals(0)) {
                return "COLOCANDO brazo " + placing;
            }
            var move = layer.getClass().getDeclaredField("move");
            var age = layer.getClass().getDeclaredField("moveAge");
            move.setAccessible(true);
            age.setAccessible(true);
            return move.get(layer) == null ? "" : move.get(layer) + " " + age.getInt(layer);
        } catch (ReflectiveOperationException e) {
            return e.toString();
        }
    }

    private static void openAtlas(Minecraft mc) {
        try {
            var screen = Class.forName("com.comfyghoster.comfysatlas.client.screen.AtlasScreen").getDeclaredConstructor();
            screen.setAccessible(true);
            mc.setScreen((net.minecraft.client.gui.screens.Screen) screen.newInstance());
        } catch (ReflectiveOperationException e) {
            ComfysFirstPerson.LOGGER.warn("[DevAtlasTest] no se abre el mapa: {}", e.toString());
        }
    }

    // Una pared de 3x3 al sur, a esa distancia
    private static void blocks(Minecraft mc, int distance, net.minecraft.world.level.block.Block block) {
        var c = mc.player.blockPosition();
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            for (int x = -1; x <= 1; x++) {
                for (int y = 0; y <= 2; y++) {
                    server.overworld().setBlockAndUpdate(c.offset(x, y, distance), block.defaultBlockState());
                }
            }
        });
    }

    // (true = "fin")
    private static boolean apply(File f) {
        if (!f.exists()) {
            return false;
        }
        try {
            for (String line : Files.readAllLines(f.toPath())) {
                line = line.trim();
                if (line.equals("fin")) {
                    return true;
                }
                int eq = line.indexOf('=');
                if (eq <= 0 || line.startsWith("#")) {
                    continue;
                }
                String key = line.substring(0, eq).trim();
                if (key.equals("solo")) {
                    offset = 1200;
                    continue;
                }
                float value = Float.parseFloat(line.substring(eq + 1).trim());
                String cls = key.equals(key.toUpperCase(java.util.Locale.ROOT)) ? "com.comfyghoster.comfysfirstperson.client.Poses"
                        : "com.comfyghoster.comfysatlas.client.AtlasItemRenderer";
                var field = Class.forName(cls).getDeclaredField(key);
                field.setAccessible(true);
                field.setFloat(null, value);
            }
        } catch (Exception e) {
            ComfysFirstPerson.LOGGER.warn("[DevAtlasTest] ajustes: {}", e.toString());
        }
        return false;
    }
}
