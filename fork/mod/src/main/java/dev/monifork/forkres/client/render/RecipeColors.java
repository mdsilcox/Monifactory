package dev.monifork.forkres.client.render;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidStack;

import it.unimi.dsi.fastutil.ints.IntArrayList;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Colors for an effect, taken from the recipe a machine is running. GregTech syncs the running recipe
 * ({@code RecipeLogic.lastRecipe}) to the client, so a render can show what the machine makes.
 *
 * <p>Order of precedence:
 * <ol>
 * <li>An int array {@value #DATA_KEY} in the recipe's data tag (set it from KubeJS with
 * {@code .addData("forkres_colors", [0xRRGGBB, ...])}, or in a recipe modifier).</li>
 * <li>The material colors of the recipe's item and fluid outputs, in output order, without repeats.</li>
 * <li>The fallback the caller passes.</li>
 * </ol>
 */
public final class RecipeColors {

    public static final String DATA_KEY = "forkres_colors";
    private static final int MAX_COLORS = 8;
    private static final Map<GTRecipe, int[]> CACHE = new WeakHashMap<>();

    private RecipeColors() {}

    public static int[] of(GTRecipe recipe, int[] fallback) {
        if (recipe == null) return fallback;
        int[] colors = CACHE.computeIfAbsent(recipe, RecipeColors::compute);
        return colors.length == 0 ? fallback : colors;
    }

    private static int[] compute(GTRecipe recipe) {
        if (recipe.data != null && recipe.data.contains(DATA_KEY)) {
            int[] fromData = recipe.data.getIntArray(DATA_KEY);
            if (fromData.length > 0) return fromData;
        }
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
