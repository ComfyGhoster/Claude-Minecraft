package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Swords;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

// QUÉ SE LLEVA EN LA MANO AL PICAR un bloque, para elegir la animación (ToolSwings). Se reconoce por las etiquetas del juego
// (minecraft:pickaxes, axes, shovels, hoes, swords) o por la clase del objeto, así valen también las herramientas de otros mods.
// La mano vacía y lo que no es un arma (bloques, comida, antorchas...) NO están aquí: se pican a puñetazos (MiningSwing / MiningMoves)
enum ToolKind {
    PICKAXE(true, false),
    AXE(true, true),
    SHOVEL(true, true),
    HOE(true, true),
    // La espada siempre a una mano (la otra equilibra o lleva su antorcha)
    SWORD(false, false),
    // Cualquier otro objeto con el que no se pelea a puñetazos (un tridente, unas tijeras, un arma de otro mod...): a una mano
    OTHER(false, false),
    // El MAZO: a dos manos (la otra mano agarra el mango), sin gesto propio con el botón derecho (ese botón lo alza para lanzarlo)
    MACE(true, false);

    // ¿Se puede coger a dos manos? (solo si la otra mano está vacía)
    final boolean twoHanded;
    // ¿Tiene un gesto propio al usarla sobre un bloque con el botón derecho? (arar, hacer un camino, descortezar)
    final boolean hasUse;

    ToolKind(boolean twoHanded, boolean hasUse) {
        this.twoHanded = twoHanded;
        this.hasUse = hasUse;
    }

    // null = a mano (puñetazos de MiningSwing) o nada en la mano
    static ToolKind of(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (Swords.isSword(stack)) {
            return SWORD;
        }
        if (Swords.isAxe(stack)) {
            return AXE;
        }
        if (Swords.isMace(stack)) {
            return MACE;
        }
        if (stack.is(ItemTags.PICKAXES) || stack.getItem() instanceof PickaxeItem) {
            return PICKAXE;
        }
        if (stack.is(ItemTags.SHOVELS) || stack.getItem() instanceof ShovelItem) {
            return SHOVEL;
        }
        if (stack.is(ItemTags.HOES) || stack.getItem() instanceof HoeItem) {
            return HOE;
        }
        return Fists.fightsWith(stack) ? null : OTHER;
    }

    // ¿ES LA HERRAMIENTA ADECUADA para este bloque? Con la lógica del juego, sin listas: la herramienta lo pica más rápido que la mano
    // (velocidad > 1, que es lo que dan las etiquetas mineable/pickaxe, mineable/axe...) o es la correcta para que suelte lo suyo. Un pico de
    // madera contra obsidiana es "su" bloque pero no le basta (no la rompe bien): cuenta como NO adecuado. Los bloques que se rompen al
    // instante (flores, hierba alta...) siempre valen: no hay golpe que pueda salir torpe
    static boolean suits(ItemStack stack, BlockState state, Level level, BlockPos pos) {
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness == 0.0f) {
            return true;
        }
        boolean correct = stack.isCorrectToolForDrops(state);
        if (state.requiresCorrectToolForDrops() && !correct) {
            return false;
        }
        return correct || stack.getDestroySpeed(state) > 1.0f;
    }

    // ¿Este bloque es lo que deja el gesto de usar la herramienta? (tierra arada, camino, tronco descortezado): así se reconoce, en los
    // OTROS jugadores, que su clic fue arar / hacer camino / descortezar (solo se ve su balanceo y el bloque que cambia)
    boolean isUseResult(BlockState state) {
        return switch (this) {
            case HOE -> state.is(Blocks.FARMLAND);
            case SHOVEL -> state.is(Blocks.DIRT_PATH);
            case AXE -> state.is(BlockTags.LOGS) && BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().startsWith("stripped_");
            default -> false;
        };
    }
}
