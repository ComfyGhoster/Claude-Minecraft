package com.comfyghoster.comfysworkshop;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod. Las del servidor están en la config del mundo (saves/<mundo>/serverconfig/comfysworkshop-server.toml)
public class Config {
    private static final ModConfigSpec.Builder SERVER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue DISABLE_VANILLA_TABLE = SERVER
            .comment("The normal Minecraft crafting table cannot be opened, so players must build the Workshop workbench "
                    + "(the 2x2 crafting grid of the inventory still works). Set to false to allow both")
            .define("disableVanillaCraftingTable", true);

    static final ModConfigSpec SERVER_SPEC = SERVER.build();

    // Las de cada jugador (config/comfysworkshop-client.toml)
    private static final ModConfigSpec.Builder CLIENT = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue SHOW_ALL_RECIPES = CLIENT
            .comment("Workbench recipe book: also list the recipes you cannot craft yet (every recipe of the workbench: first the ones "
                    + "you can craft, then the ones you know or that use something you carry). Changed with the switch at the top of the book")
            .define("showAllRecipes", false);

    public static final ModConfigSpec.BooleanValue BIG_BOOK = CLIENT
            .comment("Workbench recipe book: open it as a big two-page book in the middle of the screen (recipes on the left page, "
                    + "the chosen recipe on the right). Changed with the spyglass button next to the book; Esc closes it")
            .define("bigRecipeBook", false);

    static final ModConfigSpec CLIENT_SPEC = CLIENT.build();
}
