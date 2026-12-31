package com.comfyghoster.comfysvegetation;

// Los tipos de arbolito: uno por cada madera de Minecraft, con SUS texturas de tronco y de hojas (las del arbol de ese bioma).
// tint: cómo se tiñen las hojas (BIOME = el color de follaje del bioma, como las hojas normales; EVERGREEN y BIRCH = el color
// fijo de abetos y abedules; NONE = sin teñir, como el cerezo)
public enum TreeTypes {
    OAK("oak", Tint.BIOME, false),
    SPRUCE("spruce", Tint.EVERGREEN, true),
    BIRCH("birch", Tint.BIRCH, false),
    JUNGLE("jungle", Tint.BIOME, false),
    ACACIA("acacia", Tint.BIOME, false),
    DARK_OAK("dark_oak", Tint.BIOME, false),
    CHERRY("cherry", Tint.NONE, false);

    public enum Tint { BIOME, EVERGREEN, BIRCH, NONE }

    public final String id;
    public final Tint tint;
    // Copa en forma de abeto (más estrecha arriba)
    public final boolean conifer;

    TreeTypes(String id, Tint tint, boolean conifer) {
        this.id = id;
        this.tint = tint;
        this.conifer = conifer;
    }

    // El arbusto (un bloque pequeño y frondoso) y el tronco delgado de los arbolitos
    public String blockName() {
        return id + "_bush";
    }

    public String trunkName() {
        return id + "_trunk";
    }
}