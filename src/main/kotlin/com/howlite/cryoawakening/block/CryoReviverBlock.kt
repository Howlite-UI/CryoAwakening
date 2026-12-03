package com.howlite.cryoawakening.block

import com.howlite.cryoawakening.block.entity.CryoReviverBlockEntity
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.util.RandomSource
import net.minecraft.world.Containers
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.BooleanProperty
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.phys.BlockHitResult

/**
 * CryoReviverBlock (Bio-Réanimateur Éolien)
 *
 * Machine alimentée au Vent (branchée aux Gale Pipes) qui réanime les Spécimens Intacts
 * en pousses/graines de flore ancienne et en œufs de The Thawer & The Sprouter.
 * Possède une chambre vitrée centrale dans laquelle le spécimen lévite et tourne en 3D.
 */
class CryoReviverBlock(properties: Properties) : Block(properties), EntityBlock {

    init {
        registerDefaultState(
            stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(ACTIVE, false)
        )
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity =
        CryoReviverBlockEntity(pos, state)

    override fun <T : BlockEntity> getTicker(
        level: Level,
        state: BlockState,
        blockEntityType: BlockEntityType<T>
    ): BlockEntityTicker<T>? {
        return if (!level.isClientSide) {
            BlockEntityTicker { lvl, pos, st, be ->
                if (be is CryoReviverBlockEntity) {
                    CryoReviverBlockEntity.serverTick(lvl, pos, st, be)
                }
            }
        } else null
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState {
        return defaultBlockState()
            .setValue(FACING, context.horizontalDirection.opposite)
            .setValue(ACTIVE, false)
    }

    override fun useWithoutItem(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hitResult: BlockHitResult
    ): InteractionResult {
        if (!level.isClientSide) {
            val be = level.getBlockEntity(pos) as? CryoReviverBlockEntity
            if (be != null) {
                player.openMenu(be)
            }
        }
        return InteractionResult.SUCCESS
    }

    override fun playerWillDestroy(level: Level, pos: BlockPos, state: BlockState, player: Player): BlockState {
        if (!level.isClientSide && !player.isCreative) {
            val be = level.getBlockEntity(pos) as? CryoReviverBlockEntity
            if (be != null) {
                Containers.dropContents(level, pos, be)
            }
        }
        return super.playerWillDestroy(level, pos, state, player)
    }

    override fun animateTick(state: BlockState, level: Level, pos: BlockPos, random: RandomSource) {
        if (state.getValue(ACTIVE)) {
            val cx = pos.x + 0.5
            val cy = pos.y + 0.55
            val cz = pos.z + 0.5
            val angle = random.nextDouble() * Math.PI * 2.0
            val r = 0.24 + random.nextDouble() * 0.14
            level.addParticle(
                ParticleTypes.GLOW,
                cx + kotlin.math.cos(angle) * r,
                cy + (random.nextDouble() - 0.5) * 0.3,
                cz + kotlin.math.sin(angle) * r,
                -kotlin.math.sin(angle) * 0.02,
                0.03,
                kotlin.math.cos(angle) * 0.02
            )
            if (random.nextInt(3) == 0) {
                level.addParticle(
                    ParticleTypes.HAPPY_VILLAGER,
                    cx + (random.nextDouble() - 0.5) * 0.45,
                    pos.y + 0.92,
                    cz + (random.nextDouble() - 0.5) * 0.45,
                    0.0, 0.04, 0.0
                )
            }
        }
    }

    override fun rotate(state: BlockState, rotation: Rotation): BlockState =
        state.setValue(FACING, rotation.rotate(state.getValue(FACING)))

    override fun mirror(state: BlockState, mirror: Mirror): BlockState =
        state.rotate(mirror.getRotation(state.getValue(FACING)))

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING, ACTIVE)
    }

    companion object {
        val FACING: EnumProperty<Direction> = BlockStateProperties.HORIZONTAL_FACING
        val ACTIVE: BooleanProperty = BooleanProperty.create("active")
    }
}
