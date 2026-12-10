package com.howlite.cryoawakening.entity

import com.geckolib.animatable.GeoEntity
import com.geckolib.animatable.instance.AnimatableInstanceCache
import com.geckolib.animatable.manager.AnimatableManager
import com.geckolib.util.GeckoLibUtil
import com.howlite.cryoawakening.block.WallRailBlock
import com.howlite.cryoawakening.block.WallRailBlock.WallRailShape
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.BlockTags
import net.minecraft.util.Mth
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.MoverType
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.attributes.AttributeSupplier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.BaseRailBlock
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.RailShape
import net.minecraft.world.phys.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * SpinnerEntity (Aérouage)
 *
 * Entité véhicule client-authoritative (comme Boat / Horse) pour un déplacement parfaitement
 * fluide (zéro à-coup), une conservation complète de l'inertie du joueur au lancement et une
 * réactivité immédiate sur ZQSD, rails vanilla et crémaillères murales.
 */
class SpinnerEntity(
    entityType: EntityType<out PathfinderMob>,
    level: Level
) : PathfinderMob(entityType, level), GeoEntity {

    private val geoCache: AnimatableInstanceCache = GeckoLibUtil.createInstanceCache(this)

    // État physique piloté par le client local (isLocalInstanceAuthoritative)
    private var clientInitialized: Boolean = false
    private var wallRailPos: BlockPos = BlockPos.ZERO
    private var wallTravelSign: Int = 1 // +1 = facing.counterClockWise (droite), -1 = facing.clockWise (gauche)
    private var wallProgress: Double = 0.5
    private var lastDetachedWallFacing: Direction? = null

    private var floorRailPos: BlockPos = BlockPos.ZERO
    private var floorTravelDir: Vec3 = Vec3(0.0, 0.0, 1.0)

    // Énergie de rotation au sol (1.0 -> 0.0, décroît lentement sur glace/neige/sable)
    private var groundSpinEnergy: Double = 1.0

    // Timers & cooldowns
    private var boostCooldown: Int = 0
    private var reattachCooldown: Int = 0
    private var lowSpeedTicks: Int = 0
    private var syncTicker: Int = 0
    private var dismountRequested: Boolean = false

    // État serveur uniquement
    private var emptyRiderTicks: Int = 0
    private var prevServerPos: Vec3 = Vec3.ZERO
    private val mobHitCooldowns: MutableMap<Int, Int> = mutableMapOf()

    companion object {
        const val MODE_GROUND: Int = 0
        const val MODE_FLOOR_RAIL: Int = 1
        const val MODE_WALL_RAIL: Int = 2

        // Vitesse de base volontairement posée pour donner un vrai impact au boost (x2.4)
        const val RAIL_BASE_SPEED: Double = 0.23
        const val RAIL_BOOST_SPEED: Double = 0.56
        const val GROUND_LAUNCH_MIN_SPEED: Double = 0.24
        const val GROUND_BASE_MAX_SPEED: Double = 0.27
        const val GROUND_BOOST_SPEED: Double = 0.52

        const val BOOST_DURATION_TICKS: Int = 24
        const val BOOST_COOLDOWN_TICKS: Int = 30

        const val WALL_SURFACE_OFFSET: Double = 0.42
        const val WALL_CENTER_Y_OFFSET: Double = 0.32

        // Callback client enregistré par SpinnerClientHandler pour envoyer SpinnerActionPayload
        @JvmField
        var CLIENT_SYNC_CALLBACK: ((SpinnerEntity, Boolean) -> Unit)? = null

        // Inertie capturée côté client juste avant startRiding()
        @Volatile
        private var pendingClientLaunchVel: Vec3 = Vec3.ZERO
        @Volatile
        private var pendingClientLaunchYaw: Float = 0.0f
        @Volatile
        private var hasPendingClientLaunch: Boolean = false

        fun captureClientLaunchInertia(vel: Vec3, yaw: Float) {
            pendingClientLaunchVel = vel
            pendingClientLaunchYaw = yaw
            hasPendingClientLaunch = true
        }

        val MODE: EntityDataAccessor<Int> =
            SynchedEntityData.defineId(SpinnerEntity::class.java, EntityDataSerializers.INT)

        val WALL_FACING: EntityDataAccessor<Int> =
            SynchedEntityData.defineId(SpinnerEntity::class.java, EntityDataSerializers.INT)

        val SPIN_SPEED: EntityDataAccessor<Float> =
            SynchedEntityData.defineId(SpinnerEntity::class.java, EntityDataSerializers.FLOAT)

        val BOOST_TICKS: EntityDataAccessor<Int> =
            SynchedEntityData.defineId(SpinnerEntity::class.java, EntityDataSerializers.INT)

        val RAIL_PITCH: EntityDataAccessor<Float> =
            SynchedEntityData.defineId(SpinnerEntity::class.java, EntityDataSerializers.FLOAT)

        fun createAttributes(): AttributeSupplier.Builder {
            return createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.STEP_HEIGHT, 0.65)
        }
    }

    init {
        this.isNoAi = true
        this.isSilent = true
        this.isInvulnerable = true
    }

    override fun defineSynchedData(builder: SynchedEntityData.Builder) {
        super.defineSynchedData(builder)
        builder.define(MODE, MODE_GROUND)
        builder.define(WALL_FACING, Direction.SOUTH.get3DDataValue())
        builder.define(SPIN_SPEED, 1.0f)
        builder.define(BOOST_TICKS, 0)
        builder.define(RAIL_PITCH, 0.0f)
    }

    override fun registerGoals() {
        // Véhicule piloté : aucune IA mob
    }

    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar) {
        // Rotation gérée procéduralement dans SpinnerEntityRenderer
    }

    override fun getAnimatableInstanceCache(): AnimatableInstanceCache = geoCache

    var rideMode: Int
        get() = entityData.get(MODE)
        set(value) = entityData.set(MODE, value)

    var wallFacing: Direction
        get() = Direction.from3DDataValue(entityData.get(WALL_FACING)).let {
            if (it.axis.isHorizontal) it else Direction.SOUTH
        }
        set(value) = entityData.set(WALL_FACING, value.get3DDataValue())

    var spinSpeed: Float
        get() = entityData.get(SPIN_SPEED)
        set(value) = entityData.set(SPIN_SPEED, value)

    var boostTicks: Int
        get() = entityData.get(BOOST_TICKS)
        set(value) = entityData.set(BOOST_TICKS, value)

    var railPitch: Float
        get() = entityData.get(RAIL_PITCH)
        set(value) = entityData.set(RAIL_PITCH, value)

    override fun getControllingPassenger(): LivingEntity? = firstPassenger as? LivingEntity

    override fun showVehicleHealth(): Boolean = false

    override fun getMovementEmission(): MovementEmission = MovementEmission.NONE

    override fun travel(travelVector: Vec3) {
        // Désactive entièrement la physique LivingEntity par défaut pour éviter tout conflit avec notre physique custom
    }

    override fun getPassengerRidingPosition(entity: Entity): Vec3 {
        val baseY = when (rideMode) {
            MODE_WALL_RAIL -> y + 0.14
            else -> y + 0.26
        }
        if (rideMode == MODE_WALL_RAIL) {
            val f = wallFacing
            return Vec3(x + f.stepX * 0.10, baseY, z + f.stepZ * 0.10)
        }
        return Vec3(x, baseY, z)
    }

    override fun isPushable(): Boolean = false

    override fun canBeCollidedWith(entity: Entity?): Boolean = false

    override fun causeFallDamage(fallDistance: Double, damageMultiplier: Float, damageSource: DamageSource): Boolean {
        return false
    }

    override fun hurtServer(level: ServerLevel, damageSource: DamageSource, amount: Float): Boolean {
        return false
    }

    /**
     * Applique l'état reçu du client pilote côté serveur (pour synchro multijoueur, combat et démontage).
     */
    fun applyClientSync(
        mode: Int,
        facingId: Int,
        speed: Float,
        boost: Int,
        pitch: Float,
        dismount: Boolean
    ) {
        if (level().isClientSide) return
        rideMode = mode.coerceIn(MODE_GROUND, MODE_WALL_RAIL)
        wallFacing = Direction.from3DDataValue(facingId)
        spinSpeed = speed.coerceIn(0.0f, 3.0f)
        boostTicks = boost.coerceIn(0, BOOST_DURATION_TICKS)
        railPitch = pitch.coerceIn(-60.0f, 60.0f)
        this.isNoGravity = (rideMode != MODE_GROUND)

        if (dismount) {
            controllingPassenger?.stopRiding()
            discard()
        }
    }

    /**
     * Déclenché directement sur le client pilote à l'appui sur Espace (0 ms de latence).
     */
    fun triggerJump() {
        val rider = controllingPassenger ?: return
        when (rideMode) {
            MODE_WALL_RAIL -> {
                val facing = wallFacing
                val tangentDir = if (wallTravelSign > 0) facing.counterClockWise else facing.clockWise
                val forwardSpeed = currentRailSpeed() * 0.85
                val kickAwaySpeed = 0.50
                val upSpeed = 0.44

                this.deltaMovement = Vec3(
                    facing.stepX * kickAwaySpeed + tangentDir.stepX * forwardSpeed,
                    upSpeed,
                    facing.stepZ * kickAwaySpeed + tangentDir.stepZ * forwardSpeed
                )
                lastDetachedWallFacing = facing
                rideMode = MODE_GROUND
                railPitch = 0.0f
                reattachCooldown = 5
                lowSpeedTicks = 0
                groundSpinEnergy = maxOf(groundSpinEnergy, 0.85)
                this.isNoGravity = false
                spawnClientBurst(ParticleTypes.CLOUD, 6)
                sendClientSync(false)
            }

            MODE_FLOOR_RAIL -> {
                rideMode = MODE_GROUND
                railPitch = 0.0f
                reattachCooldown = 6
                lowSpeedTicks = 0
                groundSpinEnergy = maxOf(groundSpinEnergy, 0.85)
                val cur = deltaMovement
                this.deltaMovement = Vec3(cur.x * 1.05, 0.42, cur.z * 1.05)
                this.isNoGravity = false
                sendClientSync(false)
            }

            MODE_GROUND -> {
                if (onGround() || isOnPowderSnow()) {
                    val look = Vec3.directionFromRotation(0.0f, rider.yRot).normalize()
                    this.deltaMovement = Vec3(
                        deltaMovement.x + look.x * 0.08,
                        0.42,
                        deltaMovement.z + look.z * 0.08
                    )
                    sendClientSync(false)
                }
            }
        }
    }

    /**
     * Déclenché directement sur le client pilote (Clic droit ou gauche).
     */
    fun triggerBoost() {
        if (boostCooldown > 0) return
        val rider = controllingPassenger ?: return

        boostTicks = BOOST_DURATION_TICKS
        boostCooldown = BOOST_COOLDOWN_TICKS
        lowSpeedTicks = 0
        groundSpinEnergy = 1.0
        spinSpeed = 2.0f

        if (rideMode == MODE_GROUND) {
            val look = Vec3.directionFromRotation(0.0f, rider.yRot).normalize()
            this.deltaMovement = Vec3(
                look.x * GROUND_BOOST_SPEED,
                maxOf(deltaMovement.y, 0.04),
                look.z * GROUND_BOOST_SPEED
            )
        }

        spawnClientBurst(ParticleTypes.ELECTRIC_SPARK, 8)
        sendClientSync(false)
    }

    private fun currentRailSpeed(): Double {
        if (boostTicks <= 0) return RAIL_BASE_SPEED
        // Décélération douce sur les 8 derniers ticks du boost pour zéro à-coup
        val factor = (boostTicks.toDouble() / 8.0).coerceIn(0.0, 1.0)
        return RAIL_BASE_SPEED + (RAIL_BOOST_SPEED - RAIL_BASE_SPEED) * factor
    }

    private fun sendClientSync(dismount: Boolean) {
        if (level().isClientSide) {
            CLIENT_SYNC_CALLBACK?.invoke(this, dismount)
        }
    }

    override fun tick() {
        super.tick()

        if (level().isClientSide) {
            val rider = controllingPassenger
            if (isLocalInstanceAuthoritative && rider != null) {
                tickLocalControlled(rider)
            } else {
                spawnClientAmbientParticles()
            }
            return
        }

        // --- Côté SERVEUR : jamais en conflit avec la position du client pilote ---
        val rider = controllingPassenger
        if (rider == null) {
            emptyRiderTicks++
            if (emptyRiderTicks > 3) {
                discard()
            }
            return
        }
        emptyRiderTicks = 0
        rider.resetFallDistance()

        if (mobHitCooldowns.isNotEmpty()) {
            val iter = mobHitCooldowns.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.value <= 1) iter.remove() else entry.setValue(entry.value - 1)
            }
        }

        val serverSpeed = if (prevServerPos != Vec3.ZERO) position().distanceTo(prevServerPos) else 0.0
        prevServerPos = position()
        handleMobCollisions(rider, serverSpeed)
    }

    // =========================================================================
    // SIMULATION FLUIDE CÔTÉ CLIENT PILOTE (0 LATENCE, INTERPOLATION PARFAITE)
    // =========================================================================

    private fun tickLocalControlled(rider: LivingEntity) {
        // Initialisation au premier tick : conserve 100% de l'inertie du joueur !
        if (!clientInitialized) {
            clientInitialized = true
            initializeClientLaunchVelocity(rider)
        }

        if (dismountRequested) return

        rider.resetFallDistance()

        if (boostTicks > 0) boostTicks--
        if (boostCooldown > 0) boostCooldown--
        if (reattachCooldown > 0) reattachCooldown--

        val prevMode = rideMode
        when (rideMode) {
            MODE_WALL_RAIL -> tickWallRail()
            MODE_FLOOR_RAIL -> tickFloorRail()
            else -> tickGround(rider)
        }

        spawnClientAmbientParticles()

        syncTicker++
        if (prevMode != rideMode || syncTicker >= 2) {
            syncTicker = 0
            sendClientSync(false)
        }
    }

    private fun initializeClientLaunchVelocity(rider: LivingEntity) {
        val launchYaw = if (hasPendingClientLaunch) pendingClientLaunchYaw else rider.yRot
        val look = Vec3.directionFromRotation(0.0f, launchYaw).normalize()

        if (hasPendingClientLaunch) {
            val pv = pendingClientLaunchVel
            hasPendingClientLaunch = false
            val horizSpeed = sqrt(pv.x * pv.x + pv.z * pv.z)

            if (horizSpeed >= 0.04) {
                // Conserve 100% de l'inertie du joueur (sprint, saut, glace...) + légère impulsion de lancement
                val boostX = (pv.x / horizSpeed) * 0.10
                val boostZ = (pv.z / horizSpeed) * 0.10
                val vx = pv.x + boostX
                val vz = pv.z + boostZ
                val vy = if (pv.y > 0.02) pv.y else 0.02
                this.deltaMovement = Vec3(vx, vy, vz)
            } else {
                // À l'arrêt : lance quand même une belle glisse fluide vers l'avant
                this.deltaMovement = Vec3(
                    look.x * GROUND_LAUNCH_MIN_SPEED,
                    if (pv.y > 0.02) pv.y else 0.02,
                    look.z * GROUND_LAUNCH_MIN_SPEED
                )
            }
        } else {
            this.deltaMovement = Vec3(look.x * GROUND_LAUNCH_MIN_SPEED, 0.02, look.z * GROUND_LAUNCH_MIN_SPEED)
        }

        this.groundSpinEnergy = 1.0
        this.spinSpeed = 1.0f
        this.yRot = launchYaw
        this.yBodyRot = launchYaw
        this.yRotO = launchYaw
        this.yBodyRotO = launchYaw
    }

    // =========================================================================
    // MODE 0 : SOL / AIR / GLACE / NEIGE POUDREUSE
    // =========================================================================

    private fun tickGround(rider: LivingEntity) {
        this.isNoGravity = false
        this.railPitch = 0.0f

        var vx = deltaMovement.x
        var vy = deltaMovement.y
        var vz = deltaMovement.z

        val belowState = level().getBlockState(BlockPos.containing(x, y - 0.12, z))
        val isSlippery = isSlipperySurface(belowState)
        val onPowder = isOnPowderSnow()

        // Décroissance douce de l'énergie au sol (4x plus lente sur glace/neige/sable)
        if (boostTicks > 0) {
            groundSpinEnergy = 1.0
        } else if (onGround() || onPowder) {
            val decay = if (isSlippery || onPowder) 0.0025 else 0.011
            groundSpinEnergy = (groundSpinEnergy - decay).coerceAtLeast(0.0)
        }

        // Direction ZQSD réelle du joueur local (fluide et réactive)
        val forwardInput = rider.zza.toDouble()
        val strafeInput = rider.xxa.toDouble()
        val hasInput = abs(forwardInput) > 0.01 || abs(strafeInput) > 0.01

        if (hasInput && (groundSpinEnergy > 0.08 || boostTicks > 0)) {
            val yawRad = Math.toRadians(rider.yRot.toDouble())
            val forwardX = -sin(yawRad)
            val forwardZ = cos(yawRad)
            val rightX = -cos(yawRad)
            val rightZ = -sin(yawRad)

            val wishX = forwardX * forwardInput + rightX * strafeInput
            val wishZ = forwardZ * forwardInput + rightZ * strafeInput
            val wishLen = sqrt(wishX * wishX + wishZ * wishZ)
            if (wishLen > 0.001) {
                val accel = if (onGround() || onPowder) 0.042 else 0.024
                vx += (wishX / wishLen) * accel
                vz += (wishZ / wishLen) * accel
            }
        }

        // Flotte sur la neige poudreuse sans s'enfoncer
        if (onPowder) {
            vy = maxOf(vy, 0.02)
            setOnGround(true)
        } else {
            vy -= 0.062
        }

        // Friction douce : conserve bien l'inertie et glisse longtemps sur la glace
        val friction = when {
            boostTicks > 0 -> 0.992
            !onGround() -> 0.990
            isSlippery -> 0.993
            groundSpinEnergy > 0.1 -> 0.972
            else -> 0.90
        }
        vx *= friction
        vz *= friction

        // Plafond souple : ne coupe JAMAIS brusquement une inertie supérieure héritée du joueur
        val targetCap = when {
            boostTicks > 0 -> GROUND_BOOST_SPEED
            isSlippery -> GROUND_BASE_MAX_SPEED * 1.25
            else -> GROUND_BASE_MAX_SPEED * (0.35 + 0.65 * groundSpinEnergy)
        }
        val newHoriz = sqrt(vx * vx + vz * vz)
        if (newHoriz > targetCap && hasInput && boostTicks <= 0) {
            // Décélération douce vers targetCap au lieu d'un clamp brutal
            val blended = Mth.lerp(0.08, newHoriz, targetCap)
            val scale = blended / newHoriz
            vx *= scale
            vz *= scale
        }

        this.deltaMovement = Vec3(vx, vy, vz)
        this.move(MoverType.SELF, this.deltaMovement)

        val actualHoriz = sqrt(deltaMovement.x * deltaMovement.x + deltaMovement.z * deltaMovement.z)
        this.spinSpeed = ((actualHoriz / GROUND_BASE_MAX_SPEED).toFloat() * 0.95f).coerceIn(0.15f, 2.1f)

        if (actualHoriz > 0.02) {
            val targetYaw = Math.toDegrees(atan2(-deltaMovement.x, deltaMovement.z)).toFloat()
            this.yRot = Mth.rotLerp(0.30f, this.yRot, targetYaw)
            this.yBodyRot = this.yRot
        }

        // Accrochage automatique sur rail mural ou rail vanilla
        if (trySnapToNearbyRail()) {
            return
        }

        // Arrêt progressif fidèle à Zelda TP quand l'Aérouage a perdu son élan au sol
        if (onGround() && actualHoriz < 0.035 && groundSpinEnergy <= 0.05 && boostTicks <= 0) {
            lowSpeedTicks++
            if (lowSpeedTicks >= 10) {
                dismountRequested = true
                sendClientSync(true)
            }
        } else {
            lowSpeedTicks = 0
        }
    }

    private fun isSlipperySurface(state: BlockState): Boolean {
        return state.`is`(BlockTags.ICE) ||
            state.`is`(BlockTags.SNOW) ||
            state.`is`(BlockTags.SAND) ||
            state.block == Blocks.POWDER_SNOW ||
            state.block.friction > 0.75f
    }

    private fun isOnPowderSnow(): Boolean {
        val feetPos = BlockPos.containing(x, y, z)
        val belowPos = BlockPos.containing(x, y - 0.12, z)
        return level().getBlockState(feetPos).block == Blocks.POWDER_SNOW ||
            level().getBlockState(belowPos).block == Blocks.POWDER_SNOW
    }

    // =========================================================================
    // DÉTECTION & ACCROCHAGE AUTOMATIQUE SUR RAILS
    // =========================================================================

    private fun trySnapToNearbyRail(): Boolean {
        val center = BlockPos.containing(x, y + 0.35, z)

        // 1. Crémaillères murales proches
        for (dy in 0..1) {
            for (dx in -1..1) {
                for (dz in -1..1) {
                    val checkPos = center.offset(dx, dy, dz)
                    val state = level().getBlockState(checkPos)
                    if (state.block is WallRailBlock) {
                        val facing = state.getValue(WallRailBlock.FACING)
                        if (reattachCooldown > 0 && facing == lastDetachedWallFacing) continue

                        val tInit = projectProgressOnWallRail(checkPos, facing, position())
                        val railWorldPos = computeWallRailWorldPos(checkPos, state, tInit)
                        if (position().distanceToSqr(railWorldPos) <= 1.25 * 1.25) {
                            attachToWallRail(checkPos, state, tInit)
                            return true
                        }
                    }
                }
            }
        }

        // 2. Rails vanilla au sol
        if (reattachCooldown <= 0) {
            val feetPos = BlockPos.containing(x, y + 0.1, z)
            for (checkPos in listOf(feetPos, feetPos.below())) {
                val state = level().getBlockState(checkPos)
                if (state.block is BaseRailBlock) {
                    attachToFloorRail(checkPos, state)
                    return true
                }
            }
        }

        return false
    }

    private fun projectProgressOnWallRail(pos: BlockPos, facing: Direction, worldPos: Vec3): Double {
        val rightDir = facing.counterClockWise
        val localX = worldPos.x - (pos.x + 0.5)
        val localZ = worldPos.z - (pos.z + 0.5)
        val proj = localX * rightDir.stepX + localZ * rightDir.stepZ
        return (proj + 0.5).coerceIn(0.05, 0.95)
    }

    private fun attachToWallRail(pos: BlockPos, state: BlockState, initialT: Double) {
        val facing = state.getValue(WallRailBlock.FACING)
        val rightDir = facing.counterClockWise
        val vel = deltaMovement

        val dotRight = vel.x * rightDir.stepX + vel.z * rightDir.stepZ
        wallTravelSign = if (abs(dotRight) > 0.02) {
            if (dotRight >= 0.0) 1 else -1
        } else {
            val rider = controllingPassenger
            val look = if (rider != null) Vec3.directionFromRotation(0.0f, rider.yRot) else Vec3(rightDir.stepX.toDouble(), 0.0, rightDir.stepZ.toDouble())
            if (look.x * rightDir.stepX + look.z * rightDir.stepZ >= 0.0) 1 else -1
        }

        wallRailPos = pos
        wallFacing = facing
        wallProgress = initialT
        rideMode = MODE_WALL_RAIL
        lastDetachedWallFacing = null
        groundSpinEnergy = 1.0
        this.isNoGravity = true
        this.lowSpeedTicks = 0
        this.spinSpeed = 1.15f

        val snapPos = computeWallRailWorldPos(pos, state, wallProgress)
        setPos(snapPos.x, snapPos.y, snapPos.z)
        spawnClientBurst(ParticleTypes.ELECTRIC_SPARK, 6)
        sendClientSync(false)
    }

    private fun attachToFloorRail(pos: BlockPos, state: BlockState) {
        floorRailPos = pos
        rideMode = MODE_FLOOR_RAIL
        groundSpinEnergy = 1.0
        this.isNoGravity = true
        this.lowSpeedTicks = 0
        this.spinSpeed = 1.1f

        val vel = deltaMovement
        val horiz = Vec3(vel.x, 0.0, vel.z)
        floorTravelDir = if (horiz.lengthSqr() > 0.001) {
            horiz.normalize()
        } else {
            val rider = controllingPassenger
            if (rider != null) Vec3.directionFromRotation(0.0f, rider.yRot).normalize() else Vec3(0.0, 0.0, 1.0)
        }

        spawnClientBurst(ParticleTypes.CRIT, 5)
        sendClientSync(false)
    }

    // =========================================================================
    // MODE 2 : CRÉMAILLÈRE MURALE — CONTINU, SANS À-COUP, PENTES & COINS
    // =========================================================================

    private fun tickWallRail() {
        val state = level().getBlockState(wallRailPos)
        if (state.block !is WallRailBlock) {
            detachFromWallRailWithMomentum()
            return
        }

        val facing = state.getValue(WallRailBlock.FACING)
        val shape = state.getValue(WallRailBlock.SHAPE)
        wallFacing = facing

        val speed = currentRailSpeed()
        this.spinSpeed = if (boostTicks > 0) 2.0f else 1.1f

        this.railPitch = when (shape) {
            WallRailShape.ASCENDING_LEFT -> if (wallTravelSign < 0) -45.0f else 45.0f
            WallRailShape.ASCENDING_RIGHT -> if (wallTravelSign > 0) -45.0f else 45.0f
            else -> 0.0f
        }

        val step = if (shape.isAscending) speed * 0.7071 else speed
        wallProgress += step * wallTravelSign

        if (wallProgress > 1.0 || wallProgress < 0.0) {
            val overflow = if (wallProgress > 1.0) wallProgress - 1.0 else -wallProgress
            val movingRight = wallProgress > 1.0
            if (!advanceToNextWallRail(state, movingRight, overflow)) {
                detachFromWallRailWithMomentum()
                return
            }
        }

        val currentState = level().getBlockState(wallRailPos)
        if (currentState.block !is WallRailBlock) {
            detachFromWallRailWithMomentum()
            return
        }

        val targetPos = computeWallRailWorldPos(wallRailPos, currentState, wallProgress.coerceIn(0.0, 1.0))
        val prevPos = position()
        val delta = targetPos.subtract(prevPos)
        this.deltaMovement = delta
        setPos(targetPos.x, targetPos.y, targetPos.z)

        if (delta.horizontalDistanceSqr() > 0.0001) {
            val targetYaw = Math.toDegrees(atan2(-delta.x, delta.z)).toFloat()
            this.yRot = Mth.rotLerp(0.35f, this.yRot, targetYaw)
            this.yBodyRot = this.yRot
        }
    }

    private fun advanceToNextWallRail(currentState: BlockState, movingRight: Boolean, overflow: Double): Boolean {
        val facing = currentState.getValue(WallRailBlock.FACING)
        val shape = currentState.getValue(WallRailBlock.SHAPE)
        val travelDir = if (movingRight) facing.counterClockWise else facing.clockWise

        // 1. Sortie de virage intérieur (INNER_LEFT / INNER_RIGHT)
        if (shape == WallRailShape.INNER_LEFT && !movingRight) {
            val nextPos = wallRailPos.relative(facing)
            val nextState = level().getBlockState(nextPos)
            if (nextState.block is WallRailBlock && nextState.getValue(WallRailBlock.FACING) == facing.counterClockWise) {
                wallRailPos = nextPos
                wallFacing = facing.counterClockWise
                wallTravelSign = -1
                wallProgress = (1.0 - overflow).coerceIn(0.0, 1.0)
                return true
            }
        }
        if (shape == WallRailShape.INNER_RIGHT && movingRight) {
            val nextPos = wallRailPos.relative(facing)
            val nextState = level().getBlockState(nextPos)
            if (nextState.block is WallRailBlock && nextState.getValue(WallRailBlock.FACING) == facing.clockWise) {
                wallRailPos = nextPos
                wallFacing = facing.clockWise
                wallTravelSign = 1
                wallProgress = overflow.coerceIn(0.0, 1.0)
                return true
            }
        }

        // 2. Même mur : montée (+1), même niveau (0), ou descente (-1)
        val dyOrder = when {
            shape == WallRailShape.ASCENDING_RIGHT && movingRight -> listOf(1, 0, -1)
            shape == WallRailShape.ASCENDING_LEFT && !movingRight -> listOf(1, 0, -1)
            shape == WallRailShape.ASCENDING_RIGHT && !movingRight -> listOf(-1, 0, 1)
            shape == WallRailShape.ASCENDING_LEFT && movingRight -> listOf(-1, 0, 1)
            else -> listOf(0, 1, -1)
        }

        for (dy in dyOrder) {
            val candidatePos = wallRailPos.relative(travelDir).offset(0, dy, 0)
            val candidateState = level().getBlockState(candidatePos)
            if (candidateState.block is WallRailBlock) {
                val candFacing = candidateState.getValue(WallRailBlock.FACING)
                val candShape = candidateState.getValue(WallRailBlock.SHAPE)
                if (candFacing == facing) {
                    wallRailPos = candidatePos
                    wallProgress = (if (movingRight) overflow else 1.0 - overflow).coerceIn(0.0, 1.0)
                    return true
                }
                // Entrée dans un virage intérieur depuis le mur perpendiculaire
                if (candShape == WallRailShape.INNER_LEFT && candFacing == travelDir.opposite && movingRight) {
                    wallRailPos = candidatePos
                    wallFacing = candFacing
                    wallTravelSign = 1
                    wallProgress = overflow.coerceIn(0.0, 1.0)
                    return true
                }
                if (candShape == WallRailShape.INNER_RIGHT && candFacing == travelDir.opposite && !movingRight) {
                    wallRailPos = candidatePos
                    wallFacing = candFacing
                    wallTravelSign = -1
                    wallProgress = (1.0 - overflow).coerceIn(0.0, 1.0)
                    return true
                }
            }
        }

        // 3. Virage extérieur autour d'un pilier (face adjacente du même bloc support)
        val supportPos = wallRailPos.relative(facing.opposite)
        for (dy in dyOrder) {
            val wrapPos = supportPos.relative(travelDir).offset(0, dy, 0)
            val wrapState = level().getBlockState(wrapPos)
            if (wrapState.block is WallRailBlock && wrapState.getValue(WallRailBlock.FACING) == travelDir) {
                wallRailPos = wrapPos
                wallFacing = travelDir
                wallProgress = (if (movingRight) overflow else 1.0 - overflow).coerceIn(0.0, 1.0)
                return true
            }
        }

        return false
    }

    /**
     * Calcule la position 3D continue et sans discontinuité sur un WallRailBlock :
     * - Horizontal : y = pos.y + WALL_CENTER_Y_OFFSET
     * - Pentes 45° : raccord exact à t=0 (pos.y + offset) et t=1 (pos.y + 1 + offset)
     * - Virages intérieurs : courbe de Bézier quadratique exacte entre les deux bords
     */
    private fun computeWallRailWorldPos(pos: BlockPos, state: BlockState, t: Double): Vec3 {
        val facing = state.getValue(WallRailBlock.FACING)
        val shape = state.getValue(WallRailBlock.SHAPE)
        val leftDir = facing.clockWise
        val rightDir = facing.counterClockWise

        val off = WALL_SURFACE_OFFSET
        val worldY = when (shape) {
            WallRailShape.ASCENDING_RIGHT -> pos.y + WALL_CENTER_Y_OFFSET + t
            WallRailShape.ASCENDING_LEFT -> pos.y + WALL_CENTER_Y_OFFSET + (1.0 - t)
            else -> pos.y + WALL_CENTER_Y_OFFSET
        }

        // Courbe de Bézier quadratique exacte dans les virages intérieurs (raccord au millimètre aux 2 murs)
        if (shape == WallRailShape.INNER_LEFT) {
            // t=0 : entrée depuis pos.relative(facing) (mur de gauche) ; t=1 : sortie vers pos.relative(rightDir)
            val p0 = Vec3(
                pos.x + 0.5 + leftDir.stepX * (0.5 - off) + facing.stepX * 0.5,
                worldY,
                pos.z + 0.5 + leftDir.stepZ * (0.5 - off) + facing.stepZ * 0.5
            )
            val p1 = Vec3(
                pos.x + 0.5 + leftDir.stepX * (0.5 - off) - facing.stepX * (0.5 - off),
                worldY,
                pos.z + 0.5 + leftDir.stepZ * (0.5 - off) - facing.stepZ * (0.5 - off)
            )
            val p2 = Vec3(
                pos.x + 0.5 + rightDir.stepX * 0.5 - facing.stepX * (0.5 - off),
                worldY,
                pos.z + 0.5 + rightDir.stepZ * 0.5 - facing.stepZ * (0.5 - off)
            )
            return quadBezier(p0, p1, p2, t)
        }

        if (shape == WallRailShape.INNER_RIGHT) {
            // t=0 : entrée depuis pos.relative(leftDir) ; t=1 : sortie vers pos.relative(facing) (mur de droite)
            val p0 = Vec3(
                pos.x + 0.5 + leftDir.stepX * 0.5 - facing.stepX * (0.5 - off),
                worldY,
                pos.z + 0.5 + leftDir.stepZ * 0.5 - facing.stepZ * (0.5 - off)
            )
            val p1 = Vec3(
                pos.x + 0.5 + rightDir.stepX * (0.5 - off) - facing.stepX * (0.5 - off),
                worldY,
                pos.z + 0.5 + rightDir.stepZ * (0.5 - off) - facing.stepZ * (0.5 - off)
            )
            val p2 = Vec3(
                pos.x + 0.5 + rightDir.stepX * (0.5 - off) + facing.stepX * 0.5,
                worldY,
                pos.z + 0.5 + rightDir.stepZ * (0.5 - off) + facing.stepZ * 0.5
            )
            return quadBezier(p0, p1, p2, t)
        }

        val wallDist = 0.5 - off
        val baseX = pos.x + 0.5 - facing.stepX * wallDist
        val baseZ = pos.z + 0.5 - facing.stepZ * wallDist
        val lateral = t - 0.5

        return Vec3(
            baseX + rightDir.stepX * lateral,
            worldY,
            baseZ + rightDir.stepZ * lateral
        )
    }

    private fun quadBezier(p0: Vec3, p1: Vec3, p2: Vec3, t: Double): Vec3 {
        val u = 1.0 - t
        return Vec3(
            u * u * p0.x + 2.0 * u * t * p1.x + t * t * p2.x,
            p0.y,
            u * u * p0.z + 2.0 * u * t * p1.z + t * t * p2.z
        )
    }

    private fun detachFromWallRailWithMomentum() {
        val facing = wallFacing
        val tangentDir = if (wallTravelSign > 0) facing.counterClockWise else facing.clockWise
        val speed = currentRailSpeed()

        val upBoost = if (railPitch < -10.0f) 0.30 else 0.10
        this.deltaMovement = Vec3(
            tangentDir.stepX * speed + facing.stepX * 0.08,
            upBoost,
            tangentDir.stepZ * speed + facing.stepZ * 0.08
        )
        rideMode = MODE_GROUND
        railPitch = 0.0f
        lastDetachedWallFacing = facing
        reattachCooldown = 5
        groundSpinEnergy = 0.9
        this.isNoGravity = false
    }

    // =========================================================================
    // MODE 1 : RAIL VANILLA AU SOL — CENTRÉ ET FLUIDE
    // =========================================================================

    private fun tickFloorRail() {
        val state = level().getBlockState(floorRailPos)
        if (state.block !is BaseRailBlock) {
            rideMode = MODE_GROUND
            railPitch = 0.0f
            this.isNoGravity = false
            return
        }

        val railBlock = state.block as BaseRailBlock
        val shape: RailShape = state.getValue(railBlock.shapeProperty)
        val (exitA, exitB) = getRailExits(shape)

        val dirA = Vec3(exitA.x.toDouble(), exitA.y.toDouble(), exitA.z.toDouble()).normalize()
        val dirB = Vec3(exitB.x.toDouble(), exitB.y.toDouble(), exitB.z.toDouble()).normalize()
        val chosen = if (floorTravelDir.dot(dirA) >= floorTravelDir.dot(dirB)) dirA else dirB
        floorTravelDir = Vec3(chosen.x, 0.0, chosen.z).let { if (it.lengthSqr() > 0.001) it.normalize() else floorTravelDir }

        val speed = currentRailSpeed()
        this.spinSpeed = if (boostTicks > 0) 2.0f else 1.1f

        var nextX = x + chosen.x * speed
        var nextZ = z + chosen.z * speed

        // Recentra doucement sur l'axe du rail pour zéro dérive
        when (shape) {
            RailShape.NORTH_SOUTH, RailShape.ASCENDING_NORTH, RailShape.ASCENDING_SOUTH -> {
                nextX = Mth.lerp(0.45, nextX, floorRailPos.x + 0.5)
            }
            RailShape.EAST_WEST, RailShape.ASCENDING_EAST, RailShape.ASCENDING_WEST -> {
                nextZ = Mth.lerp(0.45, nextZ, floorRailPos.z + 0.5)
            }
            else -> {
                // Virages 90° : suit la diagonale entre les 2 sorties
                val midX = floorRailPos.x + 0.5 + (exitA.x + exitB.x) * 0.25
                val midZ = floorRailPos.z + 0.5 + (exitA.z + exitB.z) * 0.25
                nextX = Mth.lerp(0.18, nextX, midX)
                nextZ = Mth.lerp(0.18, nextZ, midZ)
            }
        }

        val nextY = computeFloorRailHeight(floorRailPos, shape, nextX, nextZ)

        this.railPitch = when {
            chosen.y > 0.2 -> -45.0f
            chosen.y < -0.2 -> 45.0f
            else -> 0.0f
        }

        val targetPos = Vec3(nextX, nextY, nextZ)
        val delta = targetPos.subtract(position())
        this.deltaMovement = delta
        setPos(targetPos.x, targetPos.y, targetPos.z)

        if (delta.horizontalDistanceSqr() > 0.0001) {
            val targetYaw = Math.toDegrees(atan2(-delta.x, delta.z)).toFloat()
            this.yRot = Mth.rotLerp(0.35f, this.yRot, targetYaw)
            this.yBodyRot = this.yRot
        }

        val newBlockPos = BlockPos.containing(nextX, nextY + 0.1, nextZ)
        if (newBlockPos != floorRailPos) {
            val candidates = listOf(newBlockPos, newBlockPos.above(), newBlockPos.below())
            val found = candidates.firstOrNull { level().getBlockState(it).block is BaseRailBlock }
            if (found != null) {
                floorRailPos = found
            } else {
                rideMode = MODE_GROUND
                railPitch = 0.0f
                this.isNoGravity = false
                this.deltaMovement = Vec3(chosen.x * speed, maxOf(chosen.y * speed, 0.05), chosen.z * speed)
                groundSpinEnergy = 0.9
                reattachCooldown = 4
            }
        }
    }

    private fun computeFloorRailHeight(pos: BlockPos, shape: RailShape, worldX: Double, worldZ: Double): Double {
        val localX = (worldX - pos.x).coerceIn(0.0, 1.0)
        val localZ = (worldZ - pos.z).coerceIn(0.0, 1.0)
        return when (shape) {
            RailShape.ASCENDING_EAST -> pos.y + 0.1 + localX
            RailShape.ASCENDING_WEST -> pos.y + 0.1 + (1.0 - localX)
            RailShape.ASCENDING_SOUTH -> pos.y + 0.1 + localZ
            RailShape.ASCENDING_NORTH -> pos.y + 0.1 + (1.0 - localZ)
            else -> pos.y + 0.1
        }
    }

    private fun getRailExits(shape: RailShape): Pair<BlockPos, BlockPos> {
        return when (shape) {
            RailShape.NORTH_SOUTH -> BlockPos(0, 0, -1) to BlockPos(0, 0, 1)
            RailShape.EAST_WEST -> BlockPos(-1, 0, 0) to BlockPos(1, 0, 0)
            RailShape.ASCENDING_EAST -> BlockPos(-1, 0, 0) to BlockPos(1, 1, 0)
            RailShape.ASCENDING_WEST -> BlockPos(-1, 1, 0) to BlockPos(1, 0, 0)
            RailShape.ASCENDING_NORTH -> BlockPos(0, 1, -1) to BlockPos(0, 0, 1)
            RailShape.ASCENDING_SOUTH -> BlockPos(0, 0, -1) to BlockPos(0, 1, 1)
            RailShape.SOUTH_EAST -> BlockPos(0, 0, 1) to BlockPos(1, 0, 0)
            RailShape.SOUTH_WEST -> BlockPos(0, 0, 1) to BlockPos(-1, 0, 0)
            RailShape.NORTH_WEST -> BlockPos(0, 0, -1) to BlockPos(-1, 0, 0)
            RailShape.NORTH_EAST -> BlockPos(0, 0, -1) to BlockPos(1, 0, 0)
        }
    }

    // =========================================================================
    // COMBAT (SERVEUR) & PARTICULES (CLIENT) — ZÉRO BRUITS VANILLA
    // =========================================================================

    private fun handleMobCollisions(rider: LivingEntity, serverMoveSpeed: Double) {
        val serverLevel = level() as? ServerLevel ?: return
        if (serverMoveSpeed < 0.12 && rideMode == MODE_GROUND && boostTicks <= 0) return

        val hitBox = boundingBox.inflate(0.55, 0.35, 0.55)
        val targets = serverLevel.getEntitiesOfClass(LivingEntity::class.java, hitBox) { target ->
            target != this && target != rider && target.isAlive && !target.isAlliedTo(rider)
        }

        val damage = if (boostTicks > 0) 7.0f else 4.0f
        val knockback = if (boostTicks > 0) 1.35 else 0.85

        for (target in targets) {
            if (mobHitCooldowns.containsKey(target.id)) continue
            mobHitCooldowns[target.id] = 10

            val source = if (rider is Player) {
                damageSources().playerAttack(rider)
            } else {
                damageSources().mobAttack(rider)
            }
            target.hurtServer(serverLevel, source, damage)

            val push = target.position().subtract(position())
            val horizLen = sqrt(push.x * push.x + push.z * push.z).coerceAtLeast(0.01)
            target.push((push.x / horizLen) * knockback, 0.35, (push.z / horizLen) * knockback)
            serverLevel.sendParticles(ParticleTypes.CRIT, target.x, target.y + 0.5, target.z, 6, 0.25, 0.2, 0.25, 0.08)
        }
    }

    private fun spawnClientBurst(particle: net.minecraft.core.particles.ParticleOptions, count: Int) {
        val level = level()
        for (i in 0 until count) {
            level.addParticle(
                particle,
                x + (random.nextDouble() - 0.5) * 0.6,
                y + 0.2 + random.nextDouble() * 0.2,
                z + (random.nextDouble() - 0.5) * 0.6,
                (random.nextDouble() - 0.5) * 0.12,
                0.04 + random.nextDouble() * 0.06,
                (random.nextDouble() - 0.5) * 0.12
            )
        }
    }

    private fun spawnClientAmbientParticles() {
        val level = level()
        if (rideMode == MODE_WALL_RAIL || rideMode == MODE_FLOOR_RAIL) {
            val interval = if (boostTicks > 0) 1 else 3
            if (tickCount % interval == 0) {
                level.addParticle(
                    ParticleTypes.ELECTRIC_SPARK,
                    x + (random.nextDouble() - 0.5) * 0.45,
                    y + 0.2,
                    z + (random.nextDouble() - 0.5) * 0.45,
                    0.0, 0.03, 0.0
                )
            }
        } else if (onGround() && spinSpeed > 0.25f && tickCount % 3 == 0) {
            val below = level.getBlockState(BlockPos.containing(x, y - 0.15, z))
            if (isSlipperySurface(below)) {
                level.addParticle(
                    ParticleTypes.SNOWFLAKE,
                    x + (random.nextDouble() - 0.5) * 0.55,
                    y + 0.1,
                    z + (random.nextDouble() - 0.5) * 0.55,
                    0.0, 0.04, 0.0
                )
            }
        }
    }
}
