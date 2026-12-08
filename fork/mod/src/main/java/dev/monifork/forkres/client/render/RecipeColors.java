package dev.monifork.forkres.client.render;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;

import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;

import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.List;
import java.util.Map;

/**
 * Colors for an effect, taken from the recipe a machine is running. GregTech syncs the running recipe
 * ({@code RecipeLogic.lastRecipe}, data tag included) to the client, so a render can show what the machine makes.
 *
 * <p>Order of precedence:
 * <ol>
 * <li>A list of 0xRRGGBB colors under {@value #DATA_KEY} in the recipe's data tag: an int array, a long array or a
 * list of numbers, so any way of writing it from KubeJS works ({@code .addData("forkres_colors", NBT.intArrayTag([...]))}
 * in a recipe, or the same on the copy a recipe modifier returns). Read on every call, never cached, so a modifier
 * may give each run its own colors.</li>
 * <li>The material colors of the recipe's item and fluid outputs, in output order, without repeats.</li>
 * <li>The fallback the caller passes.</li>
 * </ol>
 */
public final class RecipeColors {

    public static final String DATA_KEY = "forkres_colors";
    private static final int MAX_COLORS = 8;
    /**
     * Output colors by recipe object. Weak keys compared by identity (MapMaker), not by {@code GTRecipe.equals},
     * which compares only the id: a recipe modifier's copy with other outputs must not get the original's colors.
     */
    private static final Map<GTRecipe, int[]> OUTPUT_COLORS = new MapMaker().weakKeys().makeMap();

    private RecipeColors() {}

    public static int[] of(GTRecipe recipe, int[] fallback) {
        if (recipe == null) return fallback;
        int[] fromData = fromData(recipe.data);
        if (fromData.length > 0) return fromData;
        int[] colors = OUTPUT_COLORS.computeIfAbsent(recipe, RecipeColors::fromOutputs);
        return colors.length == 0 ? fallback : colors;
    }

    /** The colors in a recipe data tag, or an empty array. Public so a lane can test what its recipes carry. */
    public static int[] fromData(CompoundTag data) {
        if (data == null || !data.contains(DATA_KEY)) return new int[0];
        Tag tag = data.get(DATA_KEY);
        IntArrayList out = new IntArrayList();
        if (tag instanceof CollectionTag<?> list) { // IntArrayTag, LongArrayTag and ListTag are all CollectionTags
            for (Object element : list) {
                if (element instanceof NumericTag n && out.size() < MAX_COLORS) out.add(n.getAsInt() & 0xFFFFFF);
            }
        }
        return out.toIntArray();
    }

    private static int[] fromOutputs(GTRecipe recipe) {
        IntArrayList out = new IntArrayList();
        List<Content> items = recipe.outputs.get(ItemRecipeCapability.CAP);
        if (items != null) {
            for (Content c : items) {
                if (c.content instanceof Ingredient ing) {
                    for (ItemStack stack : ing.getItems()) {
                        MaterialStack ms = ChemicalHelper.getMaterialStack(stack);
                        if (ms != null && !ms.isEmpty()) add(out, ms.material());
                        break;
                    }
                }
            }
        }
        List<Content> fluids = recipe.outputs.get(FluidRecipeCapability.CAP);
        if (fluids != null) {
            for (Content c : fluids) {
                if (c.content instanceof FluidIngredient ing) {
                    for (FluidStack stack : ing.getStacks()) {
                        add(out, ChemicalHelper.getMaterial(stack.getFluid()));
                        break;
                    }
                }
            }
        }
        return out.toIntArray();
    }

    private static void add(IntArrayList out, Material material) {
        if (material == null || material.isNull() || out.size() >= MAX_COLORS) return;
        int rgb = material.getMaterialRGB() & 0xFFFFFF;
        if (!out.contains(rgb)) out.add(rgb);
    }
}
