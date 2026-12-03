package com.howlite.cryoawakening.block

import com.howlite.cryoawakening.ModBlocks
import com.howlite.cryoawakening.entity.ModEntities
import com.howlite.cryoawakening.item.ModItems
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.RandomSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.component.TooltipDisplay
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.VoxelShape
import java.util.function.Consumer

/**
 * PrehistoricEggBlock
 *
 * Bloc d'œuf préhistorique 3D inspiré de l'Œuf de Sniffer pour The Thawer et The Sprouter.
 * - Forme 3D ovale posable dans les grottes (12×14×12 px).
 * - L'Œuf de The Thawer incube progressivement (hatch 0 -> 1 -> 2 -> éclosion en The Thawer !).
 * - Clic droit avec une tranche de Lumesh réchauffe et accélère immédiatement l'incubation d'un palier.
 */
class PrehistoricEggBlock(
    properties: Properties,
    val speciesId: String,
    private val isThawer: Boolean
) : Block(properties) {

    init {
        registerDefaultState(
            stateDefinition.any().setValue(HATCH, 0)
        )
    }

    override fun getShape(
        state: BlockState,
        level: BlockGetter,
        pos: BlockPos,
        context: CollisionContext
    ): VoxelShape = SHAPE

    override fun randomTick(state: BlockState, level: ServerLevel, pos: BlockPos, random: RandomSource) {
        val below = level.getBlockState(pos.below())
        val boosted = if (isThawer) {
            below.`is`(ModBlocks.RIMECRUST) || below.`is`(ModBlocks.RIMECRUST_LICHEN) ||
                below.`is`(ModBlocks.ORANGE_LUMESH) || below.`is`(ModBlocks.YELLOW_LUMESH)
        } else {
            below.`is`(ModBlocks.RIMECRUST_LICHEN) || below.`is`(ModBlocks.RIMEBLOOM_GRASS) ||
                below.`is`(ModBlocks.RIMECRUST) || below.`is`(Blocks.MOSS_BLOCK)
        }
        val chance = if (boosted) 0.45f else 0.18f
        if (random.nextFloat() < chance) {
            advanceHatch(level, pos, state)
        }
    }

    override fun useItemOn(
        stack: ItemStack,
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hand: InteractionHand,
        hitResult: BlockHitResult
    ): InteractionResult {
        val isAccelerator = if (isThawer) {
            stack.`is`(ModItems.ORANGE_LUMESH_SLICE) || stack.`is`(ModItems.YELLOW_LUMESH_SLICE)
        } else {
            stack.`is`(net.minecraft.world.item.Items.BONE_MEAL) || stack.`is`(ModItems.LUMESH_SEED)
        }
        if (isAccelerator) {
            if (!level.isClientSide && level is ServerLevel) {
                if (!player.abilities.instabuild) {
                    stack.shrink(1)
                }
                advanceHatch(level, pos, state)
            }
            return InteractionResult.SUCCESS
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hitResult)
    }

    private fun advanceHatch(level: ServerLevel, pos: BlockPos, state: BlockState) {
        val stage = state.getValue(HATCH)
        if (stage < 2) {
            level.setBlock(pos, state.setValue(HATCH, stage + 1), UPDATE_ALL)
            level.playSound(null, pos, SoundEvents.SNIFFER_EGG_CRACK, SoundSource.BLOCKS, 1.0f, 0.95f + stage * 0.12f)
            val mainParticle = if (isThawer) ParticleTypes.FLAME else ParticleTypes.HAPPY_VILLAGER
            level.sendParticles(mainParticle, pos.x + 0.5, pos.y + 0.6, pos.z + 0.5, 8, 0.25, 0.2, 0.25, 0.02)
            level.sendParticles(ParticleTypes.GLOW, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5, 6, 0.2, 0.15, 0.2, 0.01)
        } else {
            // Éclosion de The Thawer ou The Sprouter !
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), UPDATE_ALL)
            level.playSound(null, pos, SoundEvents.SNIFFER_EGG_HATCH, SoundSource.BLOCKS, 1.2f, if (isThawer) 0.85f else 1.1f)
            val burstParticle = if (isThawer) ParticleTypes.FLAME else ParticleTypes.HAPPY_VILLAGER
            level.sendParticles(ParticleTypes.CLOUD, pos.x + 0.5, pos.y + 0.6, pos.z + 0.5, 16, 0.45, 0.35, 0.45, 0.04)
            level.sendParticles(burstParticle, pos.x + 0.5, pos.y + 0.6, pos.z + 0.5, 16, 0.4, 0.3, 0.4, 0.04)

            val spawned = if (isThawer) {
                ModEntities.THE_THAWER.spawn(level, pos, EntitySpawnReason.BREEDING)
            } else {
                ModEntities.THE_SPROUTER.spawn(level, pos, EntitySpawnReason.BREEDING)
            }
            if (spawned != null) {
                spawned.setPos(pos.x + 0.5, pos.y.toDouble(), pos.z + 0.5)
            }
        }
    }

    override fun animateTick(state: BlockState, level: Level, pos: BlockPos, random: RandomSource) {
        if (random.nextInt(5) == 0) {
            val px = pos.x + 0.25 + random.nextDouble() * 0.5
            val py = pos.y + 0.25 + random.nextDouble() * 0.65
            val pz = pos.z + 0.25 + random.nextDouble() * 0.5
            val particle = if (isThawer) ParticleTypes.SMALL_FLAME else ParticleTypes.HAPPY_VILLAGER
            level.addParticle(particle, px, py, pz, 0.0, 0.02, 0.0)
        }
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(HATCH)
    }

    companion object {
        val HATCH: IntegerProperty = BlockStateProperties.HATCH
        val SHAPE: VoxelShape = box(2.0, 0.0, 2.0, 14.0, 14.0, 14.0)
    }
}

/**
 * PrehistoricEggBlockItem
 *
 * BlockItem dédié avec tooltip immersif pour les œufs réanimés de The Thawer et The Sprouter.
 */
class PrehistoricEggBlockItem(
    block: Block,
    properties: Item.Properties,
    private val roleKey: String,
    private val accentColor: ChatFormatting
) : BlockItem(block, properties) {

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun appendHoverText(
        stack: ItemStack,
        context: TooltipContext,
        display: TooltipDisplay,
        builder: Consumer<Component>,
        tooltipFlag: TooltipFlag
    ) {
        builder.accept(CommonComponents.EMPTY)
        builder.accept(Component.translatable("tooltip.cryo-awakening.egg.revived").withStyle(accentColor))
        builder.accept(Component.translatable(roleKey).withStyle(ChatFormatting.GRAY))
        super.appendHoverText(stack, context, display, builder, tooltipFlag)
    }
}
