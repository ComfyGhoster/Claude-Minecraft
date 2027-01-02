package com.comfyghoster.comfysatlas.feat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

// UN LOGRO de Minecraft (o de otro mod) para la sección de logros del libro. parent = el anterior que se puede ver (vacío = es una categoría: la raíz de su
// pestaña). steps = si son varias cosas y hay que hacerlas TODAS (visitar cada bioma...), sus nombres; si no, vacío
public record Feat(ResourceLocation id, Optional<ResourceLocation> parent, ResourceLocation category, int depth, DisplayInfo display, List<String> steps) {
    public static final StreamCodec<RegistryFriendlyByteBuf, Feat> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Feat::id,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), Feat::parent,
            ResourceLocation.STREAM_CODEC, Feat::category,
            ByteBufCodecs.VAR_INT, Feat::depth,
            DisplayInfo.STREAM_CODEC, Feat::display,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Feat::steps,
            Feat::new);

    // Todos los que se pueden ver, cada categoría seguida de los suyos y cada logro seguido de los que salen de él
    public static List<Feat> collect(AdvancementTree tree) {
        List<Feat> out = new ArrayList<>();
        for (AdvancementNode root : tree.roots()) {
            if (root.advancement().display().isPresent()) {
                walk(root, null, root.holder().id(), 0, out);
            }
        }
        return out;
    }

    private static void walk(AdvancementNode node, ResourceLocation parent, ResourceLocation category, int depth, List<Feat> out) {
        Optional<DisplayInfo> display = node.advancement().display();
        ResourceLocation from = parent;
        int next = depth;
        if (display.isPresent()) {
            List<List<String>> needed = node.advancement().requirements().requirements();
            List<String> steps = needed.size() > 1 && needed.stream().allMatch(any -> any.size() == 1) ? needed.stream().map(List::getFirst).toList() : List.of();
            from = node.holder().id();
            out.add(new Feat(from, Optional.ofNullable(parent), category, depth, display.get(), steps));
            next++;
        }
        List<AdvancementNode> children = new ArrayList<>();
        node.children().forEach(children::add);
        // (en el orden en que Minecraft los coloca, de arriba abajo)
        children.sort(Comparator.comparingDouble((AdvancementNode child) -> child.advancement().display().map(DisplayInfo::getY).orElse(0.0f))
                .thenComparing(child -> child.holder().id()));
        for (AdvancementNode child : children) {
            walk(child, from, category, next, out);
        }
    }
}
