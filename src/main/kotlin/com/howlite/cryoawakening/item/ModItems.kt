package com.howlite.cryoawakening.item

import com.howlite.cryoawakening.CryoAwakening
import com.howlite.cryoawakening.entity.ModEntities
import net.minecraft.ChatFormatting
import net.minecraft.core.Registry
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.EquipmentSlotGroup
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.SpawnEggItem
import net.minecraft.world.item.component.ItemAttributeModifiers
import net.minecraft.world.item.equipment.ArmorMaterial
import net.minecraft.world.item.equipment.ArmorType

/**
 * Enregistrement et gestion de tous les items du mod Cryo Awakening,
 * incluant les 3 sets d'armures complets :
 * - Fossilized (Casque, Plastron, Jambières, Bottes)
 * - Primordial (Casque, Plastron, Jambières, Bottes)
 * - Apex Glacial (Casque, Plastron, Jambières, Bottes)
 */
object ModItems {

    private fun itemKey(name: String): ResourceKey<Item> =
        ResourceKey.create(Registries.ITEM, CryoAwakening.id(name))

    // --- Minerais & Matériaux ---
    val RAW_BISMUTH_KEY: ResourceKey<Item> = itemKey("raw_bismuth")
    val RAW_BISMUTH: Item = Item(Item.Properties().setId(RAW_BISMUTH_KEY))

    val RAW_TELLURIUM_KEY: ResourceKey<Item> = itemKey("raw_tellurium")
    val RAW_TELLURIUM: Item = Item(Item.Properties().setId(RAW_TELLURIUM_KEY))

    val TELLUROBISMUTHITE_INGOT_KEY: ResourceKey<Item> = itemKey("tellurobismuthite_ingot")
    val TELLUROBISMUTHITE_INGOT: Item = Item(Item.Properties().setId(TELLUROBISMUTHITE_INGOT_KEY))

    val BISMUTH_DROSS_KEY: ResourceKey<Item> = itemKey("bismuth_dross")
    val BISMUTH_DROSS: Item = Item(Item.Properties().setId(BISMUTH_DROSS_KEY))

    val DROSS_GLASS_LENS_KEY: ResourceKey<Item> = itemKey("dross_glass_lens")
    val DROSS_GLASS_LENS: Item = Item(Item.Properties().setId(DROSS_GLASS_LENS_KEY))

    val KALEIDOSCOPE_KEY: ResourceKey<Item> = itemKey("kaleidoscope")
    val KALEIDOSCOPE: Item = KaleidoscopeItem(Item.Properties().setId(KALEIDOSCOPE_KEY).stacksTo(1))

    val WRENCH_KEY: ResourceKey<Item> = itemKey("wrench")
    val WRENCH: Item = WrenchItem(Item.Properties().setId(WRENCH_KEY).stacksTo(1).durability(256))

    val GALE_MONOCLE_KEY: ResourceKey<Item> = itemKey("gale_monocle")
    val GALE_MONOCLE: Item = GaleMonocleItem(Item.Properties().setId(GALE_MONOCLE_KEY).stacksTo(1))

    val FOSSILIZED_LILAC_LEAF_KEY: ResourceKey<Item> = itemKey("fossilized_lilac_leaf")
    val FOSSILIZED_LILAC_LEAF: Item = Item(Item.Properties().setId(FOSSILIZED_LILAC_LEAF_KEY))

    // --- Items Gawker ---
    val GAWKER_FUR_KEY: ResourceKey<Item> = itemKey("gawker_fur")
    val GAWKER_FUR: Item = Item(Item.Properties().setId(GAWKER_FUR_KEY))

    val GAWK_BOMB_KEY: ResourceKey<Item> = itemKey("gawk_bomb")
    val GAWK_BOMB: Item = GawkBombItem(Item.Properties().setId(GAWK_BOMB_KEY).stacksTo(16))

    val GALE_BOOMERANG_ATTRIBUTES: ItemAttributeModifiers = ItemAttributeModifiers.builder()
        .add(
            Attributes.ATTACK_DAMAGE,
            AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, 4.0, AttributeModifier.Operation.ADD_VALUE),
            EquipmentSlotGroup.MAINHAND
        )
        .add(
            Attributes.ATTACK_SPEED,
            AttributeModifier(Item.BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE),
            EquipmentSlotGroup.MAINHAND
        )
        .build()

    val GALE_BOOMERANG_KEY: ResourceKey<Item> = itemKey("gale_boomerang")
    val GALE_BOOMERANG: Item = GaleBoomerangItem(
        Item.Properties()
            .setId(GALE_BOOMERANG_KEY)
            .stacksTo(1)
            .durability(384)
            .enchantable(15)
            .attributes(GALE_BOOMERANG_ATTRIBUTES)
    )

    val CLAWSHOT_KEY: ResourceKey<Item> = itemKey("clawshot")
    val CLAWSHOT: Item = ClawshotItem(
        Item.Properties()
            .setId(CLAWSHOT_KEY)
            .stacksTo(1)
            .durability(512)
            .enchantable(15)
    )

    val SPINNER_KEY: ResourceKey<Item> = itemKey("spinner")
    val SPINNER: Item = SpinnerItem(
        Item.Properties()
            .setId(SPINNER_KEY)
            .stacksTo(1)
            .enchantable(15)
    )

    val INFILTRATION_PEARL_KEY: ResourceKey<Item> = itemKey("infiltration_pearl")
    val INFILTRATION_PEARL: Item = InfiltrationPearlItem(
        Item.Properties()
            .setId(INFILTRATION_PEARL_KEY)
            .stacksTo(16)
    )

    // --- Excavation & Fossiles Intacts (Phase 1 Réanimation) ---
    val EXCAVATION_CHISEL_KEY: ResourceKey<Item> = itemKey("excavation_chisel")
    val EXCAVATION_CHISEL: Item = ExcavationChiselItem(
        Item.Properties()
            .setId(EXCAVATION_CHISEL_KEY)
            .stacksTo(1)
            .durability(256)
    )

    val FOSSIL_FRAGMENTS_KEY: ResourceKey<Item> = itemKey("fossil_fragments")
    val FOSSIL_FRAGMENTS: Item = Item(Item.Properties().setId(FOSSIL_FRAGMENTS_KEY))

    val INTACT_LILAC_FOSSIL_KEY: ResourceKey<Item> = itemKey("intact_lilac_fossil")
    val INTACT_LILAC_FOSSIL: Item = IntactSpecimenItem(
        Item.Properties().setId(INTACT_LILAC_FOSSIL_KEY).stacksTo(16),
        "tooltip.cryo-awakening.specimen.flora",
        "tooltip.cryo-awakening.specimen.lilac",
        ChatFormatting.LIGHT_PURPLE
    )

    val INTACT_LUMESH_SPORE_KEY: ResourceKey<Item> = itemKey("intact_lumesh_spore")
    val INTACT_LUMESH_SPORE: Item = IntactSpecimenItem(
        Item.Properties().setId(INTACT_LUMESH_SPORE_KEY).stacksTo(16),
        "tooltip.cryo-awakening.specimen.flora",
        "tooltip.cryo-awakening.specimen.lumesh",
        ChatFormatting.GOLD
    )

    val INTACT_RIMEBLOOM_MOSS_KEY: ResourceKey<Item> = itemKey("intact_rimebloom_moss")
    val INTACT_RIMEBLOOM_MOSS: Item = IntactSpecimenItem(
        Item.Properties().setId(INTACT_RIMEBLOOM_MOSS_KEY).stacksTo(16),
        "tooltip.cryo-awakening.specimen.flora",
        "tooltip.cryo-awakening.specimen.rimebloom",
        ChatFormatting.GREEN
    )

    val INTACT_THAWER_FOSSIL_KEY: ResourceKey<Item> = itemKey("intact_thawer_fossil")
    val INTACT_THAWER_FOSSIL: Item = IntactSpecimenItem(
        Item.Properties().setId(INTACT_THAWER_FOSSIL_KEY).stacksTo(16),
        "tooltip.cryo-awakening.specimen.fauna",
        "tooltip.cryo-awakening.specimen.thawer",
        ChatFormatting.AQUA
    )

    val INTACT_SPROUTER_FOSSIL_KEY: ResourceKey<Item> = itemKey("intact_sprouter_fossil")
    val INTACT_SPROUTER_FOSSIL: Item = IntactSpecimenItem(
        Item.Properties().setId(INTACT_SPROUTER_FOSSIL_KEY).stacksTo(16),
        "tooltip.cryo-awakening.specimen.fauna",
        "tooltip.cryo-awakening.specimen.sprouter",
        ChatFormatting.GREEN
    )

    val GAWKER_SPAWN_EGG_KEY: ResourceKey<Item> = itemKey("gawker_spawn_egg")
    val GAWKER_SPAWN_EGG: Item = SpawnEggItem(
        Item.Properties()
            .setId(GAWKER_SPAWN_EGG_KEY)
            .spawnEgg(ModEntities.GAWKER)
    )

    val THAWER_SPAWN_EGG_KEY: ResourceKey<Item> = itemKey("thawer_spawn_egg")
    val THAWER_SPAWN_EGG: Item = SpawnEggItem(
        Item.Properties()
            .setId(THAWER_SPAWN_EGG_KEY)
            .spawnEgg(ModEntities.THE_THAWER)
    )

    val SPROUTER_SPAWN_EGG_KEY: ResourceKey<Item> = itemKey("sprouter_spawn_egg")
    val SPROUTER_SPAWN_EGG: Item = SpawnEggItem(
        Item.Properties()
            .setId(SPROUTER_SPAWN_EGG_KEY)
            .spawnEgg(ModEntities.THE_SPROUTER)
    )

    // --- Items Lumesh & Flore ---
    val LUMESH_SEED_KEY: ResourceKey<Item> = itemKey("lumesh_seed")
    val LUMESH_SEED: Item = net.minecraft.world.item.BlockItem(
        com.howlite.cryoawakening.ModBlocks.LUMESH_STEM,
        Item.Properties().setId(LUMESH_SEED_KEY).stacksTo(64)
    )

    val ORANGE_LUMESH_SLICE_KEY: ResourceKey<Item> = itemKey("orange_lumesh_slice")
    val ORANGE_LUMESH_SLICE: Item = Item(
        Item.Properties()
            .setId(ORANGE_LUMESH_SLICE_KEY)
            .food(net.minecraft.world.food.FoodProperties(4, 0.6f, false))
    )

    val ORANGE_LUMESH_HULL_KEY: ResourceKey<Item> = itemKey("orange_lumesh_hull")
    val ORANGE_LUMESH_HULL: Item = Item(Item.Properties().setId(ORANGE_LUMESH_HULL_KEY).stacksTo(64))

    val YELLOW_LUMESH_SLICE_KEY: ResourceKey<Item> = itemKey("yellow_lumesh_slice")
    val YELLOW_LUMESH_SLICE: Item = Item(
        Item.Properties()
            .setId(YELLOW_LUMESH_SLICE_KEY)
            .food(net.minecraft.world.food.FoodProperties(4, 0.6f, false))
    )

    val YELLOW_LUMESH_HULL_KEY: ResourceKey<Item> = itemKey("yellow_lumesh_hull")
    val YELLOW_LUMESH_HULL: Item = Item(Item.Properties().setId(YELLOW_LUMESH_HULL_KEY).stacksTo(64))

    private fun createArmor(name: String, material: ArmorMaterial, armorType: ArmorType): Pair<ResourceKey<Item>, Item> {
        val key = itemKey(name)
        val item = Item(
            Item.Properties()
                .setId(key)
                .humanoidArmor(material, armorType)
        )
        return Pair(key, item)
    }

    // --- Set 1 : Fossilized (Tier 1) ---
    val FOSSILIZED_HELMET_KEY: ResourceKey<Item> = itemKey("fossilized_helmet")
    val FOSSILIZED_HELMET: Item = GeoArmorItem(
        Item.Properties().setId(FOSSILIZED_HELMET_KEY).humanoidArmor(ModArmorMaterials.FOSSILIZED, ArmorType.HELMET)
    )

    val FOSSILIZED_CHESTPLATE_KEY: ResourceKey<Item> = itemKey("fossilized_chestplate")
    val FOSSILIZED_CHESTPLATE: Item = Item(Item.Properties().setId(FOSSILIZED_CHESTPLATE_KEY).humanoidArmor(ModArmorMaterials.FOSSILIZED, ArmorType.CHESTPLATE))

    val FOSSILIZED_LEGGINGS_KEY: ResourceKey<Item> = itemKey("fossilized_leggings")
    val FOSSILIZED_LEGGINGS: Item = Item(Item.Properties().setId(FOSSILIZED_LEGGINGS_KEY).humanoidArmor(ModArmorMaterials.FOSSILIZED, ArmorType.LEGGINGS))

    val FOSSILIZED_BOOTS_KEY: ResourceKey<Item> = itemKey("fossilized_boots")
    val FOSSILIZED_BOOTS: Item = Item(Item.Properties().setId(FOSSILIZED_BOOTS_KEY).humanoidArmor(ModArmorMaterials.FOSSILIZED, ArmorType.BOOTS))

    // --- Set 2 : Primordial (Tier 2) ---
    val PRIMORDIAL_HELMET_KEY: ResourceKey<Item> = itemKey("primordial_helmet")
    val PRIMORDIAL_HELMET: Item = Item(Item.Properties().setId(PRIMORDIAL_HELMET_KEY).humanoidArmor(ModArmorMaterials.PRIMORDIAL, ArmorType.HELMET))

    val PRIMORDIAL_CHESTPLATE_KEY: ResourceKey<Item> = itemKey("primordial_chestplate")
    val PRIMORDIAL_CHESTPLATE: Item = Item(Item.Properties().setId(PRIMORDIAL_CHESTPLATE_KEY).humanoidArmor(ModArmorMaterials.PRIMORDIAL, ArmorType.CHESTPLATE))

    val PRIMORDIAL_LEGGINGS_KEY: ResourceKey<Item> = itemKey("primordial_leggings")
    val PRIMORDIAL_LEGGINGS: Item = Item(Item.Properties().setId(PRIMORDIAL_LEGGINGS_KEY).humanoidArmor(ModArmorMaterials.PRIMORDIAL, ArmorType.LEGGINGS))

    val PRIMORDIAL_BOOTS_KEY: ResourceKey<Item> = itemKey("primordial_boots")
    val PRIMORDIAL_BOOTS: Item = Item(Item.Properties().setId(PRIMORDIAL_BOOTS_KEY).humanoidArmor(ModArmorMaterials.PRIMORDIAL, ArmorType.BOOTS))

    // --- Set 3 : Apex Glacial (Tier 3) ---
    val APEX_GLACIAL_HELMET_KEY: ResourceKey<Item> = itemKey("apex_glacial_helmet")
    val APEX_GLACIAL_HELMET: Item = Item(Item.Properties().setId(APEX_GLACIAL_HELMET_KEY).humanoidArmor(ModArmorMaterials.APEX_GLACIAL, ArmorType.HELMET))

    val APEX_GLACIAL_CHESTPLATE_KEY: ResourceKey<Item> = itemKey("apex_glacial_chestplate")
    val APEX_GLACIAL_CHESTPLATE: Item = Item(Item.Properties().setId(APEX_GLACIAL_CHESTPLATE_KEY).humanoidArmor(ModArmorMaterials.APEX_GLACIAL, ArmorType.CHESTPLATE))

    val APEX_GLACIAL_LEGGINGS_KEY: ResourceKey<Item> = itemKey("apex_glacial_leggings")
    val APEX_GLACIAL_LEGGINGS: Item = Item(Item.Properties().setId(APEX_GLACIAL_LEGGINGS_KEY).humanoidArmor(ModArmorMaterials.APEX_GLACIAL, ArmorType.LEGGINGS))

    val APEX_GLACIAL_BOOTS_KEY: ResourceKey<Item> = itemKey("apex_glacial_boots")
    val APEX_GLACIAL_BOOTS: Item = Item(Item.Properties().setId(APEX_GLACIAL_BOOTS_KEY).humanoidArmor(ModArmorMaterials.APEX_GLACIAL, ArmorType.BOOTS))

    // Liste de toutes les pièces d'armure enregistrées
    val ALL_ARMOR_ITEMS: List<Item> = listOf(
        FOSSILIZED_HELMET, FOSSILIZED_CHESTPLATE, FOSSILIZED_LEGGINGS, FOSSILIZED_BOOTS,
        PRIMORDIAL_HELMET, PRIMORDIAL_CHESTPLATE, PRIMORDIAL_LEGGINGS, PRIMORDIAL_BOOTS,
        APEX_GLACIAL_HELMET, APEX_GLACIAL_CHESTPLATE, APEX_GLACIAL_LEGGINGS, APEX_GLACIAL_BOOTS
    )

    /**
     * Tiers d'armure pour la mécanique de bonus de set complet
     */
    enum class ArmorTier {
        FOSSILIZED,
        PRIMORDIAL,
        APEX_GLACIAL
    }

    /**
     * Détermine si le joueur porte un set complet d'armure du mod et renvoie le tier correspondant.
     * Renvoie null si le set est incomplet ou constitué d'armures mixtes.
     */
    fun getEquippedFullSetTier(player: Player): ArmorTier? {
        val head = player.getItemBySlot(EquipmentSlot.HEAD).item
        val chest = player.getItemBySlot(EquipmentSlot.CHEST).item
        val legs = player.getItemBySlot(EquipmentSlot.LEGS).item
        val feet = player.getItemBySlot(EquipmentSlot.FEET).item

        return when {
            head == FOSSILIZED_HELMET && chest == FOSSILIZED_CHESTPLATE &&
            legs == FOSSILIZED_LEGGINGS && feet == FOSSILIZED_BOOTS -> ArmorTier.FOSSILIZED

            head == PRIMORDIAL_HELMET && chest == PRIMORDIAL_CHESTPLATE &&
            legs == PRIMORDIAL_LEGGINGS && feet == PRIMORDIAL_BOOTS -> ArmorTier.PRIMORDIAL

            head == APEX_GLACIAL_HELMET && chest == APEX_GLACIAL_CHESTPLATE &&
            legs == APEX_GLACIAL_LEGGINGS && feet == APEX_GLACIAL_BOOTS -> ArmorTier.APEX_GLACIAL

            else -> null
        }
    }

    /**
     * Enregistre tous les items d'armure dans le registre BuiltInRegistries.ITEM
     */
    fun register() {
        // Minerais & Matériaux
        Registry.register(BuiltInRegistries.ITEM, RAW_BISMUTH_KEY, RAW_BISMUTH)
        Registry.register(BuiltInRegistries.ITEM, RAW_TELLURIUM_KEY, RAW_TELLURIUM)
        Registry.register(BuiltInRegistries.ITEM, TELLUROBISMUTHITE_INGOT_KEY, TELLUROBISMUTHITE_INGOT)
        Registry.register(BuiltInRegistries.ITEM, BISMUTH_DROSS_KEY, BISMUTH_DROSS)
        Registry.register(BuiltInRegistries.ITEM, DROSS_GLASS_LENS_KEY, DROSS_GLASS_LENS)
        Registry.register(BuiltInRegistries.ITEM, KALEIDOSCOPE_KEY, KALEIDOSCOPE)
        Registry.register(BuiltInRegistries.ITEM, WRENCH_KEY, WRENCH)
        Registry.register(BuiltInRegistries.ITEM, GALE_MONOCLE_KEY, GALE_MONOCLE)
        Registry.register(BuiltInRegistries.ITEM, FOSSILIZED_LILAC_LEAF_KEY, FOSSILIZED_LILAC_LEAF)
        Registry.register(BuiltInRegistries.ITEM, GAWKER_FUR_KEY, GAWKER_FUR)
        Registry.register(BuiltInRegistries.ITEM, GAWK_BOMB_KEY, GAWK_BOMB)
        Registry.register(BuiltInRegistries.ITEM, GALE_BOOMERANG_KEY, GALE_BOOMERANG)
        Registry.register(BuiltInRegistries.ITEM, CLAWSHOT_KEY, CLAWSHOT)
        Registry.register(BuiltInRegistries.ITEM, SPINNER_KEY, SPINNER)
        Registry.register(BuiltInRegistries.ITEM, INFILTRATION_PEARL_KEY, INFILTRATION_PEARL)
        Registry.register(BuiltInRegistries.ITEM, EXCAVATION_CHISEL_KEY, EXCAVATION_CHISEL)
        Registry.register(BuiltInRegistries.ITEM, FOSSIL_FRAGMENTS_KEY, FOSSIL_FRAGMENTS)
        Registry.register(BuiltInRegistries.ITEM, INTACT_LILAC_FOSSIL_KEY, INTACT_LILAC_FOSSIL)
        Registry.register(BuiltInRegistries.ITEM, INTACT_LUMESH_SPORE_KEY, INTACT_LUMESH_SPORE)
        Registry.register(BuiltInRegistries.ITEM, INTACT_RIMEBLOOM_MOSS_KEY, INTACT_RIMEBLOOM_MOSS)
        Registry.register(BuiltInRegistries.ITEM, INTACT_THAWER_FOSSIL_KEY, INTACT_THAWER_FOSSIL)
        Registry.register(BuiltInRegistries.ITEM, INTACT_SPROUTER_FOSSIL_KEY, INTACT_SPROUTER_FOSSIL)
        Registry.register(BuiltInRegistries.ITEM, GAWKER_SPAWN_EGG_KEY, GAWKER_SPAWN_EGG)
        Registry.register(BuiltInRegistries.ITEM, THAWER_SPAWN_EGG_KEY, THAWER_SPAWN_EGG)
        Registry.register(BuiltInRegistries.ITEM, SPROUTER_SPAWN_EGG_KEY, SPROUTER_SPAWN_EGG)

        // Items Lumesh & Flore
        Registry.register(BuiltInRegistries.ITEM, LUMESH_SEED_KEY, LUMESH_SEED)
        Registry.register(BuiltInRegistries.ITEM, ORANGE_LUMESH_SLICE_KEY, ORANGE_LUMESH_SLICE)
        Registry.register(BuiltInRegistries.ITEM, ORANGE_LUMESH_HULL_KEY, ORANGE_LUMESH_HULL)
        Registry.register(BuiltInRegistries.ITEM, YELLOW_LUMESH_SLICE_KEY, YELLOW_LUMESH_SLICE)
        Registry.register(BuiltInRegistries.ITEM, YELLOW_LUMESH_HULL_KEY, YELLOW_LUMESH_HULL)

        // Set Fossilized
        Registry.register(BuiltInRegistries.ITEM, FOSSILIZED_HELMET_KEY, FOSSILIZED_HELMET)
        Registry.register(BuiltInRegistries.ITEM, FOSSILIZED_CHESTPLATE_KEY, FOSSILIZED_CHESTPLATE)
        Registry.register(BuiltInRegistries.ITEM, FOSSILIZED_LEGGINGS_KEY, FOSSILIZED_LEGGINGS)
        Registry.register(BuiltInRegistries.ITEM, FOSSILIZED_BOOTS_KEY, FOSSILIZED_BOOTS)

        // Set Primordial
        Registry.register(BuiltInRegistries.ITEM, PRIMORDIAL_HELMET_KEY, PRIMORDIAL_HELMET)
        Registry.register(BuiltInRegistries.ITEM, PRIMORDIAL_CHESTPLATE_KEY, PRIMORDIAL_CHESTPLATE)
        Registry.register(BuiltInRegistries.ITEM, PRIMORDIAL_LEGGINGS_KEY, PRIMORDIAL_LEGGINGS)
        Registry.register(BuiltInRegistries.ITEM, PRIMORDIAL_BOOTS_KEY, PRIMORDIAL_BOOTS)

        // Set Apex Glacial
        Registry.register(BuiltInRegistries.ITEM, APEX_GLACIAL_HELMET_KEY, APEX_GLACIAL_HELMET)
        Registry.register(BuiltInRegistries.ITEM, APEX_GLACIAL_CHESTPLATE_KEY, APEX_GLACIAL_CHESTPLATE)
        Registry.register(BuiltInRegistries.ITEM, APEX_GLACIAL_LEGGINGS_KEY, APEX_GLACIAL_LEGGINGS)
        Registry.register(BuiltInRegistries.ITEM, APEX_GLACIAL_BOOTS_KEY, APEX_GLACIAL_BOOTS)
    }
}
