package com.comfyghoster.comfysworkshop.client;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (run/comfysworkshop-libro.txt): entra a un mundo de pruebas, abre el libro de recetas, elige una receta, la inspecciona,
// cambia de pestaña (pasar de página) y abre el visor de recetas, y fotografía cada paso (run/screenshots/comfysworkshop-*.png)
// Si el archivo dice "mesa": la prueba de la MESA DE TRABAJO (libro pequeño, herramientas de piedra, libro abierto en el centro, pasar
// páginas, cerrarlo) y la del libro de todos los objetos, con la COMPROBACIÓN de recetas (que no falte ninguna) en el registro
public final class DevBookTest {
    private static int ticks = -1;
    private static boolean tableOnly;
    private static WorkshopScreen table;
    private static int failures;

    // Las recetas que TIENEN que salir en los dos libros (las herramientas de piedra faltaban; el cofre, con Quark, también)
    private static final Item[] MUST_HAVE = { Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL, Items.STONE_HOE, Items.STONE_SWORD,
            Items.CHEST, Items.TORCH, Items.STONE_BRICK_SLAB, Items.CRAFTING_TABLE, Items.FURNACE, Items.LADDER };
    // Y estas tienen que ir en la pestaña "Equipo"
    private static final Item[] EQUIPMENT = { Items.STONE_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL, Items.STONE_HOE, Items.STONE_SWORD };

    private DevBookTest() {
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            failures++;
        }
        ComfysWorkshop.LOGGER.info("[DevBookTest] {} {}", ok ? "OK   " : "FALLA", what);
    }

    private static String name(Item item) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
    }

    // Cuenta las recetas del índice por tipo y por pestaña, y cuántas se perdían con el filtro de antes (y cuáles)
    private static void recipeChecks(Minecraft mc) {
        List<RecipeIndex.Craft> crafts = RecipeIndex.crafting();
        List<RecipeHolder<CraftingRecipe>> all = mc.level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
        int shaped = 0;
        int shapeless = 0;
        int special = 0;
        int other = 0;
        Map<CraftingBookCategory, Integer> groups = new EnumMap<>(CraftingBookCategory.class);
        List<String> rescued = new ArrayList<>();
        for (RecipeIndex.Craft craft : crafts) {
            CraftingRecipe recipe = craft.holder().value();
            if (recipe.isSpecial()) {
                special++;
            } else if (recipe instanceof ShapedRecipe) {
                shaped++;
            } else if (recipe instanceof ShapelessRecipe) {
                shapeless++;
            } else {
                other++;
            }
            groups.merge(craft.group(), 1, Integer::sum);
            if (!RecipeIndex.oldFilterKept(recipe)) {
                rescued.add(craft.holder().id() + " -> " + name(craft.result().getItem()));
            }
        }
        int oldKept = 0;
        for (RecipeHolder<CraftingRecipe> holder : all) {
            if (RecipeIndex.oldFilterKept(holder.value())) {
                oldKept++;
            }
        }
        ComfysWorkshop.LOGGER.info("[DevBookTest] Recetas de fabricar del juego: {}. En el índice ahora: {} (con forma {}, sin forma {}, "
                + "\"especiales\" con resultado fijo {}, de otros tipos {}). Con el filtro de antes: {}", all.size(), crafts.size(), shaped,
                shapeless, special, other, oldKept);
        ComfysWorkshop.LOGGER.info("[DevBookTest] Por pestaña: {}", groups);
        ComfysWorkshop.LOGGER.info("[DevBookTest] Recetas que el filtro de antes perdía y ahora salen: {}", rescued.size());
        for (int i = 0; i < Math.min(25, rescued.size()); i++) {
            ComfysWorkshop.LOGGER.info("[DevBookTest]   + {}", rescued.get(i));
        }
        for (Item item : MUST_HAVE) {
            RecipeIndex.Craft found = null;
            for (RecipeIndex.Craft craft : crafts) {
                if (craft.result().is(item)) {
                    found = craft;
                    break;
                }
            }
            check(found != null, "índice: " + name(item) + (found == null ? ""
                    : " (" + found.holder().id() + ": su categoría " + found.holder().value().category() + " -> pestaña " + found.group()
                            + (RecipeIndex.oldFilterKept(found.holder().value()) ? "" : "; el filtro de antes la PERDÍA") + ")"));
        }
        for (Item item : EQUIPMENT) {
            boolean ok = false;
            for (RecipeIndex.Craft craft : crafts) {
                if (craft.result().is(item) && craft.group() == CraftingBookCategory.EQUIPMENT) {
                    ok = true;
                }
            }
            check(ok, "pestaña Equipo: " + name(item));
        }
    }

    // La mesa: el libro pequeño con su arte nuevo, las herramientas de piedra con el buscador en la pestaña de equipo, el libro abierto
    // en el centro (abriéndose, abierto, pasando una página, con una receta elegida y el ratón sobre otra), cerrándose, y el libro de
    // todos los objetos buscando "stone". Deja la config como estaba (sin "Todo" y con el libro pequeño)
    private static void tableTest(Minecraft mc, int t) {
        if (t == 60) {
            var inv = mc.player.getInventory();
            inv.clearContent();
            inv.setItem(0, new ItemStack(Items.OAK_PLANKS, 12));
            inv.setItem(1, new ItemStack(Items.STICK, 6));
            inv.setItem(2, new ItemStack(Items.IRON_INGOT, 1));
            inv.setItem(3, new ItemStack(Items.COBBLESTONE, 5));
            inv.setItem(4, new ItemStack(Items.COAL, 2));
            // (la cámara de la mesa necesita saber dónde está la mesa: aquí, una de mentira delante del jugador)
            com.comfyghoster.comfysworkshop.TableTarget.set(mc.player.blockPosition().north(3), net.minecraft.core.Direction.SOUTH);
            var menu = new com.comfyghoster.comfysworkshop.menu.WorkshopMenu(0, inv);
            table = new WorkshopScreen(menu, inv, net.minecraft.network.chat.Component.literal("Mesa de trabajo"));
            mc.setScreen(table);
            table.devBigBook(false);
            table.devShowAll(false);
            table.devMouseAway();
        } else if (t == 70) {
            recipeChecks(mc);
        } else if (t == 95) {
            ComfysWorkshop.LOGGER.info("[DevBookTest] libro pequeño: {}", table.devState());
            shot(mc, "mesa-1-libro");
        } else if (t == 97) {
            // Con "Todo": todas las recetas de la mesa. En la pestaña de equipo y buscando "stone": las herramientas de piedra
            table.devShowAll(true);
            for (Item item : MUST_HAVE) {
                check(table.devHas(item), "mesa (con Todo): " + name(item) + " en la pestaña " + table.devGroup(item));
            }
            table.devTab("equipment");
            table.devSearch("stone");
        } else if (t == 125) {
            ComfysWorkshop.LOGGER.info("[DevBookTest] equipo + \"stone\": {}", table.devState());
            shot(mc, "mesa-2-piedra");
        } else if (t == 127) {
            table.devSearch("");
            table.devTab("all");
            table.devZoom();
        } else if (t == 133) {
            shot(mc, "mesa-3-abriendo");
        } else if (t == 141) {
            shot(mc, "mesa-4-tapa");
        } else if (t == 165) {
            ComfysWorkshop.LOGGER.info("[DevBookTest] libro abierto: {}", table.devState());
            shot(mc, "mesa-5-abierto");
        } else if (t == 167) {
            table.devTurn(1);
        } else if (t == 170) {
            // La hoja pasando, en tres momentos: levantándose, de canto y cayendo
            shot(mc, "mesa-6a-pasando");
        } else if (t == 173) {
            shot(mc, "mesa-6b-pasando");
        } else if (t == 176) {
            shot(mc, "mesa-6c-pasando");
        } else if (t == 190) {
            // Se elige una receta de la página 2 y se deja el ratón sobre otra (se ve su nombre)
            table.devHoverGrid(9, true);
            table.devHoverGrid(20, false);
        } else if (t == 205) {
            ComfysWorkshop.LOGGER.info("[DevBookTest] página 2 con receta: {}", table.devState());
            shot(mc, "mesa-7-receta");
        } else if (t == 207) {
            table.devMouseAway();
            table.devEscape();
        } else if (t == 214) {
            shot(mc, "mesa-8-cerrando");
        } else if (t == 245) {
            ComfysWorkshop.LOGGER.info("[DevBookTest] de vuelta: {}", table.devState());
            shot(mc, "mesa-9-pequeno");
        } else if (t == 247) {
            // Se deja la config como estaba: libro pequeño y sin "Todo"
            table.devBigBook(false);
            table.devShowAll(false);
            mc.setScreen(null);
        } else if (t == 255) {
            // El libro de todos los objetos (tecla J): mismas recetas, buscando "stone"
            RecipeBookScreen.open();
            if (mc.screen instanceof RecipeBookScreen book) {
                ComfysWorkshop.LOGGER.info("[DevBookTest] libro de todos los objetos: {} recetas", book.devTotal());
                for (Item item : MUST_HAVE) {
                    check(book.devHas(item), "libro de todos los objetos: " + name(item));
                }
                book.devSearch("stone");
                check(book.devSelectItem(Items.STONE_PICKAXE), "libro de todos los objetos: buscando \"stone\" sale el pico de piedra");
            } else {
                check(false, "no se abrió el libro de todos los objetos");
            }
        } else if (t == 285) {
            shot(mc, "libro-todos-piedra");
        } else if (t == 287) {
            if (mc.screen instanceof RecipeBookScreen book) {
                book.devSearch("");
            }
            ComfysWorkshop.LOGGER.info("[DevBookTest] COMPROBACIÓN DE RECETAS: {}", failures == 0 ? "todo bien" : failures + " FALLOS");
        } else if (t == 295) {
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysworkshop-" + name + ".png", mc.getMainRenderTarget(), m -> {
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File marker = new File(mc.gameDirectory, "comfysworkshop-libro.txt");
            if (mc.screen instanceof TitleScreen && marker.exists()) {
                ticks = 0;
                // (si el archivo dice "mesa": solo la prueba de la mesa de trabajo)
                try {
                    tableOnly = java.nio.file.Files.readString(marker.toPath()).trim().equals("mesa");
                } catch (java.io.IOException e) {
                    tableOnly = false;
                }
                String name = "comfysworkshop-libro";
                if (mc.getLevelSource().levelExists(name)) {
                    mc.createWorldOpenFlows().openWorld(name, () -> mc.setScreen(new TitleScreen()));
                } else {
                    GameRules rules = new GameRules();
                    LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                            WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(5L, false, false),
                            registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                                    .createWorldDimensions(),
                            new TitleScreen());
                }
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 60 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (tableOnly) {
            tableTest(mc, t);
            return;
        }
        RecipeBookScreen book = mc.screen instanceof RecipeBookScreen b ? b : null;
        if (t == 60) {
            RecipeBookScreen.open();
        } else if (t == 90) {
            shot(mc, "1-libro");
        } else if (t == 92 && book != null) {
            book.devSelect(3);
        } else if (t == 100) {
            shot(mc, "2-animando");
        } else if (t == 130) {
            shot(mc, "3-elegida");
        } else if (t == 132 && book != null) {
            book.devInspect(true);
        } else if (t == 165) {
            shot(mc, "4-inspeccion");
        } else if (t == 167 && book != null) {
            book.devInspect(false);
        } else if (t == 190 && book != null) {
            book.devTab(2);
        } else if (t == 200) {
            shot(mc, "5-pagina-a-medias");
        } else if (t == 240) {
            shot(mc, "6-pestana");
        } else if (t == 242 && book != null) {
            RecipePopupScreen.open(book, book.devHovered(), false);
        } else if (t == 270) {
            shot(mc, "7-visor");
        } else if (t == 275) {
            // El crafteo libre de la mesa (con un menú "de mentira" en el cliente y unos objetos puestos en la cuadrícula)
            mc.setScreen(null);
            var inv = mc.player.getInventory();
            var menu = new com.comfyghoster.comfysworkshop.menu.WorkshopMenu(0, inv);
            menu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS, 4));
            menu.getSlot(2).set(new ItemStack(Items.OAK_PLANKS));
            menu.getSlot(5).set(new ItemStack(Items.IRON_SWORD));
            menu.getSlot(8).set(new ItemStack(Items.OAK_DOOR, 3));
            menu.getSlot(0).set(new ItemStack(Items.OAK_DOOR, 3));
            inv.setItem(0, new ItemStack(Items.DIAMOND, 12));
            WorkshopScreen screen = new WorkshopScreen(menu, inv, net.minecraft.network.chat.Component.literal("Mesa"));
            mc.setScreen(screen);
            screen.devGrid();
        } else if (t == 330) {
            shot(mc, "8-mesa-libre");
        } else if (t == 345 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
