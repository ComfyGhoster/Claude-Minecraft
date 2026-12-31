package com.comfyghoster.comfysvegetation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// El tronco delgado de los arbolitos (4 píxeles de grosor). Está en la etiqueta minecraft:logs: así las hojas de la copa lo
// cuentan como tronco y no se caen. Al romperlo suelta palitos.
// OJO con el mod Separated Leaves (está en el modpack): con él, cada hoja solo se sostiene con el tronco de SU árbol según sus
// reglas (data/<mod>/separated_leaves/*.json), y nuestro tronco no estaba en ninguna: la copa entera se secaba y el arbolito se
// quedaba en un palo. Por eso el mod trae sus propias reglas en data/comfysvegetation/separated_leaves/ (una por madera)
public class SmallTrunkBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(6.0, 0.0, 6.0, 10.0, 16.0, 10.0);

    public SmallTrunkBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}