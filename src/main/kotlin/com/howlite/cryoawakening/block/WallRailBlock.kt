package com.howlite.cryoawakening.block

import com.mojang.serialization.MapCodec
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.RandomSource
import net.minecraft.util.StringRepresentable
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.ScheduledTickAccess
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.SimpleWaterloggedBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.BooleanProperty
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape

/**
 * WallRailBlock (Crémaillère Murale)
 *
 * Rail mural fin plaqué en acier brossé (palette CryoAwakening) pour l'Aérouage (Spinner).
 * - HORIZONTAL : rail droit fin centré sur le bloc
 * - ASCENDING_LEFT / ASCENDING_RIGHT : pente 45° alignée au pixel près entre le bloc bas et le bloc haut
 * - INNER_LEFT / INNER_RIGHT : virage intérieur à 90° sans raccord visible
 * - EXTEND_LEFT / EXTEND_RIGHT : prolongements d'angle extérieur pour envelopper proprement les piliers
 */
class WallRailBlock(properties: Properties) : Block(properties), SimpleWaterloggedBlock {

    enum class WallRailShape(private val serializedName: String) : StringRepresentable {
        HORIZONTAL("horizontal"),
        ASCENDING_LEFT("ascending_left"),
        ASCENDING_RIGHT("ascending_right"),
        INNER_LEFT("inner_left"),
        INNER_RIGHT("inner_right");

        override fun getSerializedName(): String = serializedName

        val isAscending: Boolean
            get() = this == ASCENDING_LEFT || this == ASCENDING_RIGHT

        val isInnerCorner: Boolean
            get() = this == INNER_LEFT || this == INNER_RIGHT
    }

    companion object {
        val CODEC: MapCodec<WallRailBlock> = simpleCodec(::WallRailBlock)
        val FACING: EnumProperty<Direction> = BlockStateProperties.HORIZONTAL_FACING
        val SHAPE: EnumProperty<WallRailShape> = EnumProperty.create("shape", WallRailShape::class.java)
        val EXTEND_LEFT: BooleanProperty = BooleanProperty.create("extend_left")
        val EXTEND_RIGHT: BooleanProperty = BooleanProperty.create("extend_right")
        val WATERLOGGED: BooleanProperty = BlockStateProperties.WATERLOGGED

        // Hitbox fine plaquée au mur (hauteur 8px : y=4..12, épaisseur 2px)
        private val SHAPE_SOUTH: VoxelShape = box(0.0, 4.0, 0.0, 16.0, 12.0, 2.5)
        private val SHAPE_NORTH: VoxelShape = box(0.0, 4.0, 13.5, 16.0, 12.0, 16.0)
        private val SHAPE_EAST: VoxelShape = box(0.0, 4.0, 0.0, 2.5, 12.0, 16.0)
        private val SHAPE_WEST: VoxelShape = box(13.5, 4.0, 0.0, 16.0, 12.0, 16.0)

        private val SHAPE_SOUTH_SLOPE: VoxelShape = box(0.0, 4.0, 0.0, 16.0, 16.0, 2.5)
        private val SHAPE_NORTH_SLOPE: VoxelShape = box(0.0, 4.0, 13.5, 16.0, 16.0, 16.0)
        private val SHAPE_EAST_SLOPE: VoxelShape = box(0.0, 4.0, 0.0, 2.5, 16.0, 16.0)
        private val SHAPE_WEST_SLOPE: VoxelShape = box(13.5, 4.0, 0.0, 16.0, 16.0, 16.0)

        fun isWallRail(state: BlockState): Boolean = state.block is WallRailBlock
    }

    init {
        registerDefaultState(
            stateDefinition.any()
                .setValue(FACING, Direction.SOUTH)
                .setValue(SHAPE, WallRailShape.HORIZONTAL)
                .setValue(EXTEND_LEFT, false)
                .setValue(EXTEND_RIGHT, false)
                .setValue(WATERLOGGED, false)
        )
    }

    override fun codec(): MapCodec<out Block> = CODEC

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) {
        builder.add(FACING, SHAPE, EXTEND_LEFT, EXTEND_RIGHT, WATERLOGGED)
    }

    override fun getShape(
        state: BlockState,
        level: BlockGetter,
        pos: BlockPos,
        context: CollisionContext
    ): VoxelShape {
        val facing = state.getValue(FACING)
        val railShape = state.getValue(SHAPE)

        if (railShape.isInnerCorner) {
            val secondFacing = if (railShape == WallRailShape.INNER_LEFT) {
                facing.counterClockWise
            } else {
                facing.clockWise
            }
            return Shapes.or(shapeForFacing(facing, false), shapeForFacing(secondFacing, false))
        }

        return shapeForFacing(facing, railShape.isAscending)
    }

    override fun getCollisionShape(
        state: BlockState,
        level: BlockGetter,
        pos: BlockPos,
        context: CollisionContext
    ): VoxelShape = Shapes.empty()

    private fun shapeForFacing(facing: Direction, isSlope: Boolean): VoxelShape {
        return when (facing) {
            Direction.SOUTH -> if (isSlope) SHAPE_SOUTH_SLOPE else SHAPE_SOUTH
            Direction.NORTH -> if (isSlope) SHAPE_NORTH_SLOPE else SHAPE_NORTH
            Direction.EAST -> if (isSlope) SHAPE_EAST_SLOPE else SHAPE_EAST
            Direction.WEST -> if (isSlope) SHAPE_WEST_SLOPE else SHAPE_WEST
            else -> SHAPE_SOUTH
        }
    }

    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean {
        val facing = state.getValue(FACING)
        val supportPos = pos.relative(facing.opposite)
        return level.getBlockState(supportPos).isFaceSturdy(level, supportPos, facing)
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        val level = context.level
        val pos = context.clickedPos
        val fluidState = level.getFluidState(pos)

        val clickedFace = context.clickedFace
        val candidateFacings = if (clickedFace.axis.isHorizontal) {
            listOf(clickedFace) + context.nearestLookingDirections
                .filter { it.axis.isHorizontal && it != clickedFace }
                .map { it.opposite }
        } else {
            context.nearestLookingDirections
                .filter { it.axis.isHorizontal }
                .map { it.opposite }
        }

        for (facing in candidateFacings) {
            val baseState = defaultBlockState()
                .setValue(FACING, facing)
                .setValue(WATERLOGGED, fluidState.type == Fluids.WATER)
            if (baseState.canSurvive(level, pos)) {
                return applyAutoConnections(level, pos, baseState)
            }
        }
        return null
    }

    override fun updateShape(
        state: BlockState,
        level: LevelReader,
        ticks: ScheduledTickAccess,
        pos: BlockPos,
        directionToNeighbour: Direction,
        neighbourPos: BlockPos,
        neighbourState: BlockState,
        random: RandomSource
    ): BlockState {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        }

        if (!state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState()
        }

        return applyAutoConnections(level, pos, state)
    }

    override fun onPlace(
        state: BlockState,
        level: Level,
        pos: BlockPos,
        oldState: BlockState,
        movedByPiston: Boolean
    ) {
        if (!level.isClientSide && oldState.block != state.block) {
            updateRelatedNeighbours(level, pos, state.getValue(FACING))
        }
    }

    override fun affectNeighborsAfterRemoval(
        state: BlockState,
        level: ServerLevel,
        pos: BlockPos,
        movedByPiston: Boolean
    ) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston)
        updateRelatedNeighbours(level, pos, state.getValue(FACING))
    }

    /**
     * Met à jour tous les rails muraux potentiellement impactés (diagonales pour pentes 45°,
     * coins intérieurs et coins extérieurs autour d'un pilier).
     */
    private fun updateRelatedNeighbours(level: Level, pos: BlockPos, facing: Direction) {
        val left = facing.clockWise
        val right = facing.counterClockWise
        val supportPos = pos.relative(facing.opposite)

        val targets = listOf(
            pos.relative(left).above(),
            pos.relative(left).below(),
            pos.relative(right).above(),
            pos.relative(right).below(),
            pos.relative(left),
            pos.relative(right),
            pos.relative(facing),
            pos.relative(facing.opposite),
            supportPos.relative(left),
            supportPos.relative(right),
            pos.relative(facing).relative(left),
            pos.relative(facing).relative(right)
        )

        for (targetPos in targets) {
            val targetState = level.getBlockState(targetPos)
            if (targetState.block is WallRailBlock) {
                val updated = applyAutoConnections(level, targetPos, targetState)
                if (updated != targetState) {
                    level.setBlock(targetPos, updated, UPDATE_ALL)
                }
            }
        }
    }

    private fun applyAutoConnections(level: LevelReader, pos: BlockPos, state: BlockState): BlockState {
        val facing = state.getValue(FACING)
        val shape = computeAutoShape(level, pos, facing)

        val leftDir = facing.clockWise
        val rightDir = facing.counterClockWise
        val supportPos = pos.relative(facing.opposite)

        // Prolongement d'angle extérieur autour d'un pilier (uniquement pour les rails horizontaux/coins libres)
        val extendLeft = !shape.isAscending && shape != WallRailShape.INNER_LEFT &&
            hasRailWithFacing(level, supportPos.relative(leftDir), leftDir)
        val extendRight = !shape.isAscending && shape != WallRailShape.INNER_RIGHT &&
            hasRailWithFacing(level, supportPos.relative(rightDir), rightDir)

        return state
            .setValue(SHAPE, shape)
            .setValue(EXTEND_LEFT, extendLeft)
            .setValue(EXTEND_RIGHT, extendRight)
    }

    private fun computeAutoShape(level: LevelReader, pos: BlockPos, facing: Direction): WallRailShape {
        val leftDir = facing.clockWise        // x = 0 dans le modèle SOUTH
        val rightDir = facing.counterClockWise // x = 16 dans le modèle SOUTH

        // 1. Virage intérieur à 90° (INNER_LEFT / INNER_RIGHT)
        val frontPos = pos.relative(facing)
        val frontState = level.getBlockState(frontPos)
        if (isWallRail(frontState)) {
            val frontFacing = frontState.getValue(FACING)
            val leftWallPos = pos.relative(leftDir)
            if (frontFacing == rightDir && level.getBlockState(leftWallPos).isFaceSturdy(level, leftWallPos, rightDir)) {
                return WallRailShape.INNER_LEFT
            }
            val rightWallPos = pos.relative(rightDir)
            if (frontFacing == leftDir && level.getBlockState(rightWallPos).isFaceSturdy(level, rightWallPos, leftDir)) {
                return WallRailShape.INNER_RIGHT
            }
        }

        // 2. Pente 45° (auto-sloping aligné avec le rail 1 bloc plus haut)
        val leftUp = hasRailWithFacing(level, pos.relative(leftDir).above(), facing)
        val rightUp = hasRailWithFacing(level, pos.relative(rightDir).above(), facing)
        val leftSame = hasRailWithFacing(level, pos.relative(leftDir), facing)
        val rightSame = hasRailWithFacing(level, pos.relative(rightDir), facing)

        if (leftUp && !rightUp && !leftSame) {
            return WallRailShape.ASCENDING_LEFT
        }
        if (rightUp && !leftUp && !rightSame) {
            return WallRailShape.ASCENDING_RIGHT
        }

        // Continuation d'une pente en escalier
        val leftDown = hasRailWithFacing(level, pos.relative(leftDir).below(), facing)
        val rightDown = hasRailWithFacing(level, pos.relative(rightDir).below(), facing)
        if (leftUp && rightDown && !rightUp) {
            return WallRailShape.ASCENDING_LEFT
        }
        if (rightUp && leftDown && !leftUp) {
            return WallRailShape.ASCENDING_RIGHT
        }

        return WallRailShape.HORIZONTAL
    }

    private fun hasRailWithFacing(level: LevelReader, pos: BlockPos, facing: Direction): Boolean {
        val state = level.getBlockState(pos)
        return state.block is WallRailBlock && state.getValue(FACING) == facing
    }

    override fun getFluidState(state: BlockState): FluidState {
        return if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    }

    override fun rotate(state: BlockState, rotation: Rotation): BlockState {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    }

    override fun mirror(state: BlockState, mirror: Mirror): BlockState {
        val rotated = state.rotate(mirror.getRotation(state.getValue(FACING)))
        val mirroredShape = when (rotated.getValue(SHAPE)) {
            WallRailShape.ASCENDING_LEFT -> WallRailShape.ASCENDING_RIGHT
            WallRailShape.ASCENDING_RIGHT -> WallRailShape.ASCENDING_LEFT
            WallRailShape.INNER_LEFT -> WallRailShape.INNER_RIGHT
            WallRailShape.INNER_RIGHT -> WallRailShape.INNER_LEFT
            WallRailShape.HORIZONTAL -> WallRailShape.HORIZONTAL
        }
        return rotated
            .setValue(SHAPE, mirroredShape)
            .setValue(EXTEND_LEFT, state.getValue(EXTEND_RIGHT))
            .setValue(EXTEND_RIGHT, state.getValue(EXTEND_LEFT))
    }
}
