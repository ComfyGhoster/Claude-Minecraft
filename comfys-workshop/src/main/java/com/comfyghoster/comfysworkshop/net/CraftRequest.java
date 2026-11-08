package com.comfyghoster.comfysworkshop.net;

import java.util.List;
import java.util.Optional;

import com.comfyghoster.comfysworkshop.ComfysWorkshop;
import com.comfyghoster.comfysworkshop.menu.WorkshopMenu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.network.handling.IPayloadContext;

// Mensaje del cliente al servidor: "fabrícame esta receta" (all = tantas veces como pueda)
// El servidor lo comprueba TODO otra vez (nunca se fía del cliente): que tenga la mesa abierta, que la receta exista, que sea de
// crafteo y que tenga los materiales. Después usa el mismo sistema que el libro de recetas de Minecraft para colocar los
// ingredientes y recoge el resultado con un shift+clic en la casilla de resultado
public record CraftRequest(ResourceLocation recipeId, boolean all) implements CustomPacketPayload {
    public static final Type<CraftRequest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysWorkshop.MODID, "craft"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CraftRequest> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, CraftRequest::recipeId,
            ByteBufCodecs.BOOL, CraftRequest::all,
            CraftRequest::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CraftRequest request, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !(player.containerMenu instanceof WorkshopMenu menu)) {
                return;
            }
            Optional<RecipeHolder<?>> found = player.server.getRecipeManager().byKey(request.recipeId());
            if (found.isEmpty() || found.get().value().getType() != RecipeType.CRAFTING) {
                return;
            }
            RecipeHolder<?> holder = found.get();
            StackedContents contents = new StackedContents();
            player.getInventory().fillStackedContents(contents);
            if (!contents.canCraft(holder.value(), null)) {
                return;
            }
            // El servidor solo coloca recetas "desbloqueadas": se desbloquea esta (también aparece en el libro normal)
            player.awardRecipes(List.of(holder));
            menu.handlePlacement(request.all(), holder, player);
            // Casilla 0 = resultado. Shift+clic lo mueve al inventario, y repite mientras queden materiales en la cuadrícula
            menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
            menu.broadcastChanges();
        });
    }
}
