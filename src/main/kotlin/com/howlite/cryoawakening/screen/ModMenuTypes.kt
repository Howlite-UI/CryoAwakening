package com.howlite.cryoawakening.screen

import com.howlite.cryoawakening.CryoAwakening
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.flag.FeatureFlagSet
import net.minecraft.world.inventory.MenuType

object ModMenuTypes {

    val BREEZE_FOUNDRY: MenuType<BreezeFoundryMenu> =
        MenuType(::BreezeFoundryMenu, FeatureFlagSet.of())

    val EXCAVATION_TABLE: MenuType<ExcavationTableMenu> =
        MenuType(::ExcavationTableMenu, FeatureFlagSet.of())

    val CRYO_REVIVER: MenuType<CryoReviverMenu> =
        MenuType(::CryoReviverMenu, FeatureFlagSet.of())

    fun register() {
        Registry.register(
            BuiltInRegistries.MENU,
            CryoAwakening.id("breeze_foundry"),
            BREEZE_FOUNDRY
        )
        Registry.register(
            BuiltInRegistries.MENU,
            CryoAwakening.id("excavation_table"),
            EXCAVATION_TABLE
        )
        Registry.register(
            BuiltInRegistries.MENU,
            CryoAwakening.id("cryo_reviver"),
            CRYO_REVIVER
        )
    }
}
