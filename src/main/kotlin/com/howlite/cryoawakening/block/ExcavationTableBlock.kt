package com.howlite.cryoawakening.block

import com.howlite.cryoawakening.block.entity.ExcavationTableBlockEntity
import com.howlite.cryoawakening.excavation.ExcavationGame
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.Containers
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.phys.BlockHitResult

/**
 * ExcavationTableBlock (Table d'Excavation)
 *
 * Établi interactif permettant de dégager les blocs de Schiste Fossilisé et d'Ambre Glaciaire
 * à travers un mini-jeu sur grille 10×8 (façon Souterrain Pokémon) afin d'extraire des Spécimens Intacts.
 */
class ExcavationTableBlock(properties: Properties) : Block(properties), EntityBlock {

    init {
        registerDefaultState(
            stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
        )
    }

    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity =
        ExcavationTableBlockEntity(pos, state)

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState {
        return defaultBlockState()
            .setValue(FACING, context.horizontalDirection.opposite)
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
        if (!level.isClientSide && player is ServerPlayer) {
            val be = level.getBlockEntity(pos) as? ExcavationTableBlockEntity ?: return InteractionResult.PASS
            // Si le joueur tient un bloc fossile et que le slot d'entrée est libre/compatible, l'insère directement !
            if (ExcavationGame.getSlabTypeForStack(stack) != ExcavationGame.SLAB_NONE) {
                val existing = be.getItem(0)
                if (existing.isEmpty) {
                    val one = stack.copyWithCount(1)
                    if (!player.abilities.instabuild) {
                        stack.shrink(1)
                    }
                    be.setItem(0, one)
                    be.tryAutoStartFromInput()
                }
            }
            openTableForPlayer(player, be)
        }
        return InteractionResult.SUCCESS
    }

    override fun useWithoutItem(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        player: Player,
        hitResult: BlockHitResult
    ): InteractionResult {
        if (!level.isClientSide && player is ServerPlayer) {
            val be = level.getBlockEntity(pos) as? ExcavationTableBlockEntity ?: return InteractionResult.PASS
            be.tryAutoStartFromInput()
            openTableForPlayer(player, be)
        }
        return InteractionResult.SUCCESS
    }

    private fun openTableForPlayer(player: ServerPlayer, be: ExcavationTableBlockEntity) {
        player.openMenu(be)
        be.syncToPlayer(player)
    }

    override fun playerWillDestroy(level: Level, pos: BlockPos, state: BlockState, player: Player): BlockState {
        if (!level.isClientSide && !player.isCreative) {
            val be = level.getBlockEntity(pos) as? ExcavationTableBlockEntity
            if (be != null) {
                Containers.dropContents(level, pos, be)
            }
        }
        return super.playerWillDestroy(level, pos, state, player)
    }

    override fun rotate(state: BlockState, rotation: Rotation): BlockState {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    }

    override fun mirror(state: BlockState, mirror: Mirror): BlockState {
        return state.rotate(mirror.getRotation(state.getValue(FACING)))
    }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING)
    }

    companion object {
        val FACING: EnumProperty<Direction> = BlockStateProperties.HORIZONTAL_FACING
    }
}
