package com.howlite.cryoawakening.client.compat.jei

import net.minecraft.world.item.ItemStack

/**
 * Modèle de recette JEI pour le Bio-Réanimateur Éolien (Cryo Reviver).
 */
data class CryoReviverJeiRecipe(
    val specimens: List<ItemStack>,
    val catalysts: List<ItemStack>,
    val output: ItemStack,
    val windCost: Int,
    val reviveTimeTicks: Int,
    val accentRgb: Int
)
