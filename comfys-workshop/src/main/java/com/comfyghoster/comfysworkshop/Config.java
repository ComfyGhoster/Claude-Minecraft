package com.comfyghoster.comfysworkshop;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones del mod. Las del servidor están en la config del mundo (saves/<mundo>/serverconfig/comfysworkshop-server.toml)
public class Config {
    private static final ModConfigSpec.Builder SERVER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue DISABLE_VANILLA_TABLE = SERVER
            .comment("The normal Minecraft crafting table cannot be opened, so players must build the Workshop workbench "
                    + "(the 2x2 crafting grid of the inventory still works). Set to false to allow both")
            .define("disableVanillaCraftingTable", true);

    static final ModConfigSpec SERVER_SPEC = SERVER.build();}
