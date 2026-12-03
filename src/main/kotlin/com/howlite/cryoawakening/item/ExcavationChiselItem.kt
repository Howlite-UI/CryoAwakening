package com.howlite.cryoawakening.item

import com.howlite.cryoawakening.ModBlocks
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import java.util.function.Consumer

/**
 * ExcavationChiselItem (Burin d'Excavation)
 *
 * Outil de précision en Tellurobismuthite indispensable pour extraire intacts les blocs
 * de Schiste Fossilisé (Fossilized Shale) et d'Ambre Glaciaire (Glacial Amber) dans les grottes.
 * Une pioche normale brise ces blocs en simples Fragments Fossiles.
 */
class ExcavationChiselItem(properties: Properties) : Item(properties) {

    companion object {
        fun isFossilBlock(state: BlockState): Boolean {
            return state.`is`(ModBlocks.FOSSILIZED_SHALE) || state.`is`(ModBlocks.GLACIAL_AMBER)
        }
    }

    override fun getDestroySpeed(stack: ItemStack, state: BlockState): Float {
        return when {
            isFossilBlock(state) -> 8.5f
            state.`is`(ModBlocks.SHIVERING_SHALE_STONE) ||
                state.`is`(ModBlocks.FROZEN_FLYSCH) ||
                state.`is`(ModBlocks.BLUE_FROZEN_FLYSCH) ||
                state.`is`(Blocks.ICE) ||
                state.`is`(Blocks.PACKED_ICE) ||
                state.`is`(Blocks.BLUE_ICE) -> 5.5f
            else -> super.getDestroySpeed(stack, state)
        }
    }

    override fun isCorrectToolForDrops(stack: ItemStack, state: BlockState): Boolean {
        return isFossilBlock(state) || super.isCorrectToolForDrops(stack, state)
    }

    override fun mineBlock(
        stack: ItemStack,
        level: Level,
        state: BlockState,
        pos: BlockPos,
        miningEntity: LivingEntity
    ): Boolean {
        if (!level.isClientSide && state.getDestroySpeed(level, pos) != 0.0f) {
            stack.hurtAndBreak(1, miningEntity, EquipmentSlot.MAINHAND)
            if (isFossilBlock(state) && level is ServerLevel) {
                level.playSound(
                    null,
                    pos,
                    SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.BLOCKS,
                    0.85f,
                    1.35f
                )
                level.sendParticles(
                    ParticleTypes.GLOW,
                    pos.x + 0.5, pos.y + 0.5, pos.z + 0.5,
                    10, 0.3, 0.3, 0.3, 0.02
                )
            }
        }
        return true
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun appendHoverText(
        stack: ItemStack,
        context: TooltipContext,
        display: TooltipDisplay,
        builder: Consumer<Component>,
        tooltipFlag: TooltipFlag
    ) {
        builder.accept(CommonComponents.EMPTY)
        builder.accept(
            Component.translatable("item.cryo-awakening.excavation_chisel.desc")
                .withStyle(ChatFormatting.GRAY)
        )
        builder.accept(
            Component.translatable("item.cryo-awakening.excavation_chisel.usage")
                .withStyle(ChatFormatting.AQUA)
        )
        super.appendHoverText(stack, context, display, builder, tooltipFlag)
    }
}
