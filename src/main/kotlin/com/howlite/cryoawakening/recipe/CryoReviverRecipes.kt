package com.howlite.cryoawakening.recipe

import com.howlite.cryoawakening.ModBlocks
import com.howlite.cryoawakening.item.ModItems
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * Modèle de recette interne pour le Bio-Réanimateur Éolien (Cryo Reviver).
 *
 * Associe un Spécimen Intact (slot 0) + un Catalyseur biologique/minéral (slot 1)
 * + de l'énergie Vent pour réanimer la flore ou les œufs de faune préhistorique.
 */
data class CryoReviverRecipe(
    val id: String,
    val specimenMatcher: (ItemStack) -> Boolean,
    val catalystMatcher: (ItemStack) -> Boolean,
    val specimenList: List<ItemStack>,
    val catalystList: List<ItemStack>,
    val output: ItemStack,
    val windCost: Int,
    val reviveTimeTicks: Int,
    val accentRgb: Int
) {
    fun matches(specimen: ItemStack, catalyst: ItemStack): Boolean {
        if (specimen.isEmpty || catalyst.isEmpty) return false
        return specimenMatcher(specimen) && catalystMatcher(catalyst)
    }
}

/**
 * Registre centralisé des recettes du Bio-Réanimateur Éolien (utilisé par le serveur, le client et JEI).
 */
object CryoReviverRecipes {

    val RECIPES: List<CryoReviverRecipe> by lazy {
        listOf(
            // 1. Flore — Lilas Ancien (depuis Spécimen Intact)
            CryoReviverRecipe(
                id = "ancient_lilac_from_specimen",
                specimenMatcher = { it.`is`(ModItems.INTACT_LILAC_FOSSIL) },
                catalystMatcher = { it.`is`(Items.BONE_MEAL) || it.`is`(ModItems.FOSSIL_FRAGMENTS) },
                specimenList = listOf(ItemStack(ModItems.INTACT_LILAC_FOSSIL)),
                catalystList = listOf(ItemStack(Items.BONE_MEAL), ItemStack(ModItems.FOSSIL_FRAGMENTS)),
                output = ItemStack(ModBlocks.ANCIENT_LILAC_SAPLING_ITEM, 1),
                windCost = 240,
                reviveTimeTicks = 120,
                accentRgb = 0xC084FC
            ),
            // 2. Flore — Lilas Ancien (depuis Feuille de Lilas Fossilisée brossée)
            CryoReviverRecipe(
                id = "ancient_lilac_from_leaf",
                specimenMatcher = { it.`is`(ModItems.FOSSILIZED_LILAC_LEAF) },
                catalystMatcher = { it.`is`(Items.BONE_MEAL) || it.`is`(ModItems.FOSSIL_FRAGMENTS) },
                specimenList = listOf(ItemStack(ModItems.FOSSILIZED_LILAC_LEAF)),
                catalystList = listOf(ItemStack(Items.BONE_MEAL), ItemStack(ModItems.FOSSIL_FRAGMENTS)),
                output = ItemStack(ModBlocks.ANCIENT_LILAC_SAPLING_ITEM, 1),
                windCost = 320,
                reviveTimeTicks = 160,
                accentRgb = 0xC084FC
            ),
            // 3. Flore — Graines de Lumesh lumineuses
            CryoReviverRecipe(
                id = "lumesh_seeds",
                specimenMatcher = { it.`is`(ModItems.INTACT_LUMESH_SPORE) },
                catalystMatcher = { it.`is`(Items.GLOWSTONE_DUST) || it.`is`(ModItems.RAW_BISMUTH) },
                specimenList = listOf(ItemStack(ModItems.INTACT_LUMESH_SPORE)),
                catalystList = listOf(ItemStack(Items.GLOWSTONE_DUST), ItemStack(ModItems.RAW_BISMUTH)),
                output = ItemStack(ModItems.LUMESH_SEED, 2),
                windCost = 280,
                reviveTimeTicks = 140,
                accentRgb = 0xFB923C
            ),
            // 4. Flore — Givrecroûte à Lichen vivante (depuis Mousse de Rimebloom Intacte)
            CryoReviverRecipe(
                id = "rimecrust_lichen",
                specimenMatcher = { it.`is`(ModItems.INTACT_RIMEBLOOM_MOSS) },
                catalystMatcher = {
                    it.`is`(Items.BONE_MEAL) || it.`is`(ModBlocks.RIMECRUST_ITEM) || it.`is`(ModItems.FOSSIL_FRAGMENTS)
                },
                specimenList = listOf(ItemStack(ModItems.INTACT_RIMEBLOOM_MOSS)),
                catalystList = listOf(
                    ItemStack(Items.BONE_MEAL),
                    ItemStack(ModBlocks.RIMECRUST_ITEM),
                    ItemStack(ModItems.FOSSIL_FRAGMENTS)
                ),
                output = ItemStack(ModBlocks.RIMECRUST_LICHEN_ITEM, 4),
                windCost = 200,
                reviveTimeTicks = 100,
                accentRgb = 0x34D399
            ),
            // 5. Flore — Herbe de Rimebloom (culture enrichie au jus de Lumesh)
            CryoReviverRecipe(
                id = "rimebloom_grass",
                specimenMatcher = { it.`is`(ModBlocks.RIMECRUST_LICHEN_ITEM) },
                catalystMatcher = {
                    it.`is`(ModItems.ORANGE_LUMESH_SLICE) || it.`is`(ModItems.YELLOW_LUMESH_SLICE)
                },
                specimenList = listOf(ItemStack(ModBlocks.RIMECRUST_LICHEN_ITEM)),
                catalystList = listOf(
                    ItemStack(ModItems.ORANGE_LUMESH_SLICE),
                    ItemStack(ModItems.YELLOW_LUMESH_SLICE)
                ),
                output = ItemStack(ModBlocks.RIMEBLOOM_GRASS_ITEM, 2),
                windCost = 160,
                reviveTimeTicks = 80,
                accentRgb = 0x2DD4BF
            ),
            // 6. Faune — Œuf de The Thawer (créature style Sniffer dégeleuse)
            CryoReviverRecipe(
                id = "thawer_egg",
                specimenMatcher = { it.`is`(ModItems.INTACT_THAWER_FOSSIL) },
                catalystMatcher = {
                    it.`is`(ModItems.TELLUROBISMUTHITE_INGOT) ||
                        it.`is`(ModItems.ORANGE_LUMESH_SLICE) ||
                        it.`is`(ModItems.YELLOW_LUMESH_SLICE)
                },
                specimenList = listOf(ItemStack(ModItems.INTACT_THAWER_FOSSIL)),
                catalystList = listOf(
                    ItemStack(ModItems.TELLUROBISMUTHITE_INGOT),
                    ItemStack(ModItems.ORANGE_LUMESH_SLICE),
                    ItemStack(ModItems.YELLOW_LUMESH_SLICE)
                ),
                output = ItemStack(ModBlocks.THAWER_EGG_ITEM, 1),
                windCost = 600,
                reviveTimeTicks = 240,
                accentRgb = 0x38BDF8
            ),
            // 7. Faune — Œuf de The Sprouter (créature style Sniffer semeuse de flore)
            CryoReviverRecipe(
                id = "sprouter_egg",
                specimenMatcher = { it.`is`(ModItems.INTACT_SPROUTER_FOSSIL) },
                catalystMatcher = {
                    it.`is`(ModBlocks.ANCIENT_LILAC_SAPLING_ITEM) ||
                        it.`is`(ModItems.LUMESH_SEED) ||
                        it.`is`(ModBlocks.RIMECRUST_LICHEN_ITEM)
                },
                specimenList = listOf(ItemStack(ModItems.INTACT_SPROUTER_FOSSIL)),
                catalystList = listOf(
                    ItemStack(ModBlocks.ANCIENT_LILAC_SAPLING_ITEM),
                    ItemStack(ModItems.LUMESH_SEED),
                    ItemStack(ModBlocks.RIMECRUST_LICHEN_ITEM)
                ),
                output = ItemStack(ModBlocks.SPROUTER_EGG_ITEM, 1),
                windCost = 600,
                reviveTimeTicks = 240,
                accentRgb = 0x4ADE80
            ),
            // 8. Recyclage de Fragments Fossiles en Petits Buissons de Lichen
            CryoReviverRecipe(
                id = "lichen_bush_from_fragments",
                specimenMatcher = { it.`is`(ModItems.FOSSIL_FRAGMENTS) },
                catalystMatcher = { it.`is`(ModBlocks.RIMECRUST_ITEM) || it.`is`(Items.BONE_MEAL) },
                specimenList = listOf(ItemStack(ModItems.FOSSIL_FRAGMENTS)),
                catalystList = listOf(ItemStack(ModBlocks.RIMECRUST_ITEM), ItemStack(Items.BONE_MEAL)),
                output = ItemStack(ModBlocks.SMALL_LICHEN_BUSH_ITEM, 2),
                windCost = 120,
                reviveTimeTicks = 60,
                accentRgb = 0x5EEAD4
            )
        )
    }

    fun findRecipe(specimen: ItemStack, catalyst: ItemStack): CryoReviverRecipe? {
        if (specimen.isEmpty || catalyst.isEmpty) return null
        return RECIPES.firstOrNull { it.matches(specimen, catalyst) }
    }

    fun findRecipeIndex(specimen: ItemStack, catalyst: ItemStack): Int {
        if (specimen.isEmpty || catalyst.isEmpty) return -1
        return RECIPES.indexOfFirst { it.matches(specimen, catalyst) }
    }

    fun isValidSpecimen(stack: ItemStack): Boolean {
        if (stack.isEmpty) return false
        return RECIPES.any { it.specimenMatcher(stack) }
    }

    fun isValidCatalyst(stack: ItemStack): Boolean {
        if (stack.isEmpty) return false
        return RECIPES.any { it.catalystMatcher(stack) }
    }
}
