package com.comfyghoster.comfysworkshop.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;

// El ÍNDICE DE RECETAS que comparten los dos libros (el de la mesa de trabajo y el libro de todos los objetos, tecla J) y el visor de
// recetas (tecla R / U). Aquí se decide qué recetas salen y cómo se colocan, en UN solo sitio, para que los dos libros enseñen lo mismo.
//
// Por qué faltaban recetas (como las herramientas de piedra o el cofre) y qué se hace ahora:
// - Antes se tiraban las recetas "especiales" (isSpecial). Minecraft lo usa para las que no tienen un resultado fijo (teñir armaduras,
//   fuegos artificiales...), pero algunos mods marcan así recetas normales: Quark cambia el cofre por una receta "especial" (cofre con
//   tablones mezclados) y entonces el cofre desaparecía. Ahora solo se quitan las especiales de MINECRAFT (dan algo que depende de lo
//   que pongas: teñir, ampliar un mapa...); las de otros mods salen si TIENEN un resultado y unos ingredientes de verdad.
// - Antes se tiraban las recetas "incompletas" (isIncomplete), que mira la lista de objetos que Minecraft GUARDA de cada ingrediente. Si
//   un ingrediente de etiqueta (#minecraft:planks, #quark:stone_tool_materials...) se leyó una vez antes de que las etiquetas estuvieran
//   cargadas, esa lista se queda vacía PARA SIEMPRE y la receta entera desaparecía. Ahora cada etiqueta se lee otra vez aquí (options).
// - Quark también cambia las herramientas de piedra por las suyas (aceptan más piedras) y las pone en la categoría "Varios": no salían en
//   la pestaña de equipo. Ahora las herramientas, armas y armaduras van siempre a "Equipo" (group).
// - Las recetas con forma que no son de Minecraft (de otros mods) se colocan bien en la cuadrícula aunque no hereden de ShapedRecipe.
// Se reconstruye solo cuando cambian las recetas o las etiquetas (al entrar a otro mundo, con /reload...)
final class RecipeIndex {
    // Una receta de FABRICAR lista para los libros: su resultado, sus 9 casillas (3 columnas x 3 filas; un hueco vacío = lista vacía) con
    // los objetos que valen en cada una, la pestaña donde va (edificación, equipo, redstone, varios) y el mod del resultado
    record Craft(RecipeHolder<CraftingRecipe> holder, ItemStack result, ItemStack[][] cells, CraftingBookCategory group, String namespace) {
        // Los ingredientes (las casillas que no están vacías)
        List<ItemStack[]> ingredients() {
            List<ItemStack[]> list = new ArrayList<>();
            for (ItemStack[] cell : cells) {
                if (cell.length > 0) {
                    list.add(cell);
                }
            }
            return list;
        }
    }

    // Una receta cualquiera para el visor (R / U): su tipo (para el rótulo), los objetos de cada casilla (3 x 3; las que no son de
    // fabricar van en una fila) y lo que da
    record View(String type, ItemStack[][] cells, ItemStack result) {
        boolean uses(ItemStack stack) {
            for (ItemStack[] cell : cells) {
                for (ItemStack option : cell) {
                    if (ItemStack.isSameItem(option, stack)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

    // Lo que se sabe de la última vez que se miraron las recetas
    private static RecipeManager cachedFor;
    private static boolean dirty = true;
    private static final List<Craft> CRAFTS = new ArrayList<>();
    private static final List<View> ALL = new ArrayList<>();
    // Lo que se ha resuelto ya de cada ingrediente (para no leer las etiquetas mil veces)
    private static final Map<Ingredient, ItemStack[]> OPTIONS = new IdentityHashMap<>();
    // Para las recetas con forma de otros mods: el método getWidth de su clase (o null si no tiene)
    private static final Map<Class<?>, Method> WIDTH_METHODS = new HashMap<>();
    private static final ItemStack[] NONE = new ItemStack[0];

    private RecipeIndex() {
    }

    // Lo llaman los eventos (RecipeViewerEvents) cuando llegan recetas o etiquetas nuevas
    static void invalidate() {
        dirty = true;
    }

    private static void ensure() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            CRAFTS.clear();
            ALL.clear();
            cachedFor = null;
            return;
        }
        RecipeManager manager = mc.level.getRecipeManager();
        if (manager == cachedFor && !dirty) {
            return;
        }
        cachedFor = manager;
        dirty = false;
        CRAFTS.clear();
        ALL.clear();
        OPTIONS.clear();
        RegistryAccess access = mc.level.registryAccess();
        for (RecipeHolder<CraftingRecipe> holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            try {
                Craft craft = craft(holder, access);
                if (craft != null) {
                    CRAFTS.add(craft);
                }
            } catch (RuntimeException e) {
                // (una receta rara de otro mod que no se deja leer: se salta)
            }
        }
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            try {
                View view = view(holder, access);
                if (view != null) {
                    ALL.add(view);
                }
            } catch (RuntimeException e) {
                // (igual que arriba)
            }
        }
    }

    // --- Las recetas de fabricar (los dos libros) ---------------------------------------------------------------------

    // Todas las recetas de fabricar que caben en la cuadrícula de 3 x 3 de la mesa
    static List<Craft> crafting() {
        ensure();
        return Collections.unmodifiableList(CRAFTS);
    }

    // Convierte una receta en una Craft, o devuelve null si no se puede fabricar en la mesa (sin resultado, sin ingredientes, más
    // grande que 3 x 3, o con un ingrediente que no admite ningún objeto)
    private static Craft craft(RecipeHolder<CraftingRecipe> holder, RegistryAccess access) {
        CraftingRecipe recipe = holder.value();
        // Las "especiales" de Minecraft dan algo que depende de lo que pongas (ampliar un mapa, teñir...): no se enseñan. Las de otros mods
        // con un resultado fijo (como el cofre de Quark) sí
        if (recipe.isSpecial() && "minecraft".equals(holder.id().getNamespace())) {
            return null;
        }
        ItemStack result = recipe.getResultItem(access);
        if (result == null || result.isEmpty()) {
            return null;
        }
        ItemStack[][] cells = layout(recipe);
        if (cells == null) {
            return null;
        }
        String namespace = BuiltInRegistries.ITEM.getKey(result.getItem()).getNamespace();
        return new Craft(holder, result.copy(), cells, group(recipe, result), namespace);
    }

    // Coloca los ingredientes en la cuadrícula de 3 x 3 (null si la receta no vale para la mesa)
    private static ItemStack[][] layout(CraftingRecipe recipe) {
        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty() || ingredients.size() > 9 || !recipe.canCraftInDimensions(3, 3)) {
            return null;
        }
        int width = width(recipe, ingredients.size());
        if (width <= 0 || width > 3) {
            return null;
        }
        ItemStack[][] cells = new ItemStack[9][];
        java.util.Arrays.fill(cells, NONE);
        boolean any = false;
        for (int i = 0; i < ingredients.size(); i++) {
            int cell = (i / width) * 3 + (i % width);
            if (cell >= 9) {
                return null;
            }
            Ingredient ingredient = ingredients.get(i);
            if (ingredient == null || ingredient.isEmpty()) {
                continue;
            }
            ItemStack[] options = options(ingredient);
            if (options.length == 0) {
                // Un ingrediente que no admite NINGÚN objeto (una etiqueta vacía de verdad): no se puede fabricar
                return null;
            }
            cells[cell] = options;
            any = true;
        }
        return any ? cells : null;
    }

    // Cuántas columnas tiene la receta: las de Minecraft con forma lo dicen; las de otros mods con forma suelen tener también un método
    // getWidth (se busca una vez por clase); las demás (sin forma) se colocan de 3 en 3
    private static int width(CraftingRecipe recipe, int size) {
        if (recipe instanceof ShapedRecipe shaped) {
            return shaped.getWidth();
        }
        Method method = WIDTH_METHODS.computeIfAbsent(recipe.getClass(), type -> {
            try {
                Method found = type.getMethod("getWidth");
                return found.getReturnType() == int.class ? found : null;
            } catch (NoSuchMethodException | SecurityException e) {
                return null;
            }
        });
        if (method != null) {
            try {
                int width = (int) method.invoke(recipe);
                if (width > 0 && width <= 3) {
                    return width;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                // (si falla, se colocan de 3 en 3)
            }
        }
        return Math.min(3, size);
    }

    // La pestaña de la mesa donde va la receta: la categoría que le da su receta... salvo que sea "Varios" y el resultado sea una herramienta,
    // un arma o una armadura (Quark pone sus herramientas de piedra en "Varios"): esas van a "Equipo"
    static CraftingBookCategory group(CraftingRecipe recipe, ItemStack result) {
        CraftingBookCategory category;
        try {
            category = recipe.category();
        } catch (RuntimeException e) {
            category = null;
        }
        if (category == null) {
            category = CraftingBookCategory.MISC;
        }
        if (category == CraftingBookCategory.MISC && isEquipment(result)) {
            return CraftingBookCategory.EQUIPMENT;
        }
        return category;
    }

    private static boolean isEquipment(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof TieredItem || item instanceof ArmorItem || item instanceof ShieldItem || item instanceof ProjectileWeaponItem
                || item instanceof TridentItem || item instanceof ShearsItem || item instanceof FishingRodItem || item instanceof FlintAndSteelItem
                || item instanceof MaceItem || stack.has(DataComponents.TOOL);
    }

    // Los objetos que valen en un ingrediente, leídos de nuevo: las etiquetas se miran AHORA (no la lista que guardó Minecraft, que puede
    // haberse quedado vacía), y se quitan las barreras "Empty Tag" que pone NeoForge cuando una etiqueta estaba vacía
    static ItemStack[] options(Ingredient ingredient) {
        ItemStack[] cached = OPTIONS.get(ingredient);
        if (cached != null) {
            return cached;
        }
        List<ItemStack> found = new ArrayList<>();
        try {
            if (ingredient.isCustom()) {
                // (ingredientes especiales de NeoForge o de otros mods: ellos saben sus objetos)
                for (ItemStack stack : ingredient.getItems()) {
                    found.add(stack);
                }
            } else {
                for (Ingredient.Value value : ingredient.getValues()) {
                    if (value instanceof Ingredient.TagValue tag) {
                        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag.tag())) {
                            found.add(new ItemStack(holder));
                        }
                    } else {
                        found.addAll(value.getItems());
                    }
                }
            }
        } catch (RuntimeException e) {
            found.clear();
        }
        if (found.isEmpty()) {
            // Último intento: lo que Minecraft tenga guardado
            try {
                found.addAll(java.util.Arrays.asList(ingredient.getItems()));
            } catch (RuntimeException e) {
                // (nada)
            }
        }
        List<ItemStack> clean = new ArrayList<>();
        java.util.Set<Item> seen = new java.util.HashSet<>();
        for (ItemStack stack : found) {
            if (stack == null || stack.isEmpty() || isEmptyTagMarker(stack)) {
                continue;
            }
            // (el mismo objeto dos veces, una sola)
            if (stack.getComponentsPatch().isEmpty() && !seen.add(stack.getItem())) {
                continue;
            }
            clean.add(stack);
        }
        ItemStack[] result = clean.toArray(ItemStack[]::new);
        OPTIONS.put(ingredient, result);
        return result;
    }

    // La barrera con nombre "Empty Tag: ..." que NeoForge mete en un ingrediente de una etiqueta vacía
    private static boolean isEmptyTagMarker(ItemStack stack) {
        if (!stack.is(Items.BARRIER)) {
            return false;
        }
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        return name != null && name.getString().startsWith("Empty Tag: ");
    }

    // ¿Valdría este objeto para esa casilla?
    static boolean accepts(ItemStack[] cell, ItemStack stack) {
        for (ItemStack option : cell) {
            if (ItemStack.isSameItem(option, stack)) {
                return true;
            }
        }
        return false;
    }

    // --- Diagnóstico (solo para la prueba de desarrollo) ---------------------------------------------------------------

    // ¿La habría enseñado el código de ANTES? (para contar en la prueba cuántas recetas se perdían y cuáles)
    static boolean oldFilterKept(CraftingRecipe recipe) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (recipe.isSpecial() || recipe.isIncomplete() || !recipe.canCraftInDimensions(3, 3)) {
                return false;
            }
            return !recipe.getResultItem(mc.level.registryAccess()).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // --- El visor de recetas (R / U) ------------------------------------------------------------------------------------

    private static View view(RecipeHolder<?> holder, RegistryAccess access) {
        Recipe<?> recipe = holder.value();
        ItemStack result = recipe.getResultItem(access);
        if (result == null || result.isEmpty()) {
            return null;
        }
        ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        String type = typeId == null ? "crafting" : typeId.getPath();
        ItemStack[][] cells;
        if (recipe instanceof CraftingRecipe crafting) {
            // Las de fabricar, igual que en los libros
            if (crafting.isSpecial() && "minecraft".equals(holder.id().getNamespace())) {
                return null;
            }
            cells = layout(crafting);
            if (cells == null) {
                return null;
            }
        } else {
            // Hornos, cortapiedras, herrería...: los ingredientes en una fila (en el medio)
            List<Ingredient> ingredients = recipe.getIngredients();
            if (ingredients.isEmpty() || ingredients.size() > 3) {
                return null;
            }
            cells = new ItemStack[9][];
            java.util.Arrays.fill(cells, NONE);
            for (int i = 0; i < ingredients.size(); i++) {
                Ingredient ingredient = ingredients.get(i);
                if (ingredient == null || ingredient.isEmpty()) {
                    continue;
                }
                ItemStack[] options = options(ingredient);
                if (options.length == 0) {
                    return null;
                }
                cells[3 + i + (ingredients.size() == 1 ? 1 : 0)] = options;
            }
        }
        return new View(type, cells, result.copy());
    }

    // Las recetas que dan este objeto
    static List<View> making(ItemStack stack) {
        ensure();
        List<View> found = new ArrayList<>();
        for (View view : ALL) {
            if (ItemStack.isSameItem(view.result(), stack)) {
                found.add(view);
            }
        }
        return found;
    }

    // Las recetas en las que este objeto es un ingrediente
    static List<View> uses(ItemStack stack) {
        ensure();
        List<View> found = new ArrayList<>();
        for (View view : ALL) {
            if (view.uses(stack)) {
                found.add(view);
            }
        }
        return found;
    }
}
