package com.howlite.cryoawakening

import com.howlite.cryoawakening.event.FossilPostureCombatHandler
import com.howlite.cryoawakening.event.GawkerCarryHandler
import com.howlite.cryoawakening.item.ModItems
import com.howlite.cryoawakening.worldgen.biome.ModBiomes
import com.howlite.cryoawakening.worldgen.feature.ModFeatures
import net.fabricmc.api.ModInitializer
import net.minecraft.resources.Identifier
import org.slf4j.LoggerFactory

object CryoAwakening : ModInitializer {
	const val MOD_ID: String = "cryo-awakening"

	val LOGGER = LoggerFactory.getLogger(MOD_ID)

	override fun onInitialize() {
		ModParticleTypes.register()
		ModSounds.register()
		ModBlocks.register()
		ModItems.register()
		com.howlite.cryoawakening.recipe.ModRecipes.register()
		com.howlite.cryoawakening.entity.ModEntities.register()
		FossilPostureCombatHandler.register()
		GawkerCarryHandler.register() // Enregistre le payload et le receiver
		com.howlite.cryoawakening.event.BoomerangServerHandler.register() // Enregistre le payload et receiver du Gale Boomerang
		com.howlite.cryoawakening.event.PipeExhaustServerHandler.register() // Enregistre le payload et receiver du Pipe Exhaust
		com.howlite.cryoawakening.event.ClawshotServerHandler.register() // Enregistre le payload et receiver du Clawshot (mou / rappel)
		com.howlite.cryoawakening.event.SpinnerServerHandler.register() // Enregistre le payload et receiver de l'Aérouage (saut / boost)
		com.howlite.cryoawakening.event.InfiltrationServerHandler.register() // Enregistre le système d'Infiltration Pearl (style TOTK Ascend)
		com.howlite.cryoawakening.event.ExcavationServerHandler.register() // Enregistre la Table d'Excavation et le mini-jeu de fossiles
		net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry.clientboundPlay().register(
			com.howlite.cryoawakening.network.OpenEcosystemBenchPayload.ID,
			com.howlite.cryoawakening.network.OpenEcosystemBenchPayload.CODEC
		)
		ModFeatures.register()       // WorldGen : Features custom (PillaredIceCave, etc.)
		ModBiomes.register()         // WorldGen : Biomes custom + BiomeModifications (CryoCaverns, etc.)

		LOGGER.info("Cryo Awakening initialized!")
	}

	fun id(path: String): Identifier
		= Identifier.fromNamespaceAndPath(MOD_ID, path)
}
