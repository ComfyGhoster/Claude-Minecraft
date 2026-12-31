package com.comfyghoster.comfystimber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

// El dato del tocón: qué tronco era (para dibujarlo con su madera y soltarlo al romperlo)
public class StumpBlockEntity extends BlockEntity {
    private BlockState log = Blocks.OAK_LOG.defaultBlockState();

    public StumpBlockEntity(BlockPos pos, BlockState state) {
        super(ComfysTimber.STUMP_ENTITY.get(), pos, state);
    }

    public BlockState log() {
        return log;
    }

    public void setLog(BlockState state) {
        log = state;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("log", NbtUtils.writeBlockState(log));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("log")) {
            log = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("log"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
