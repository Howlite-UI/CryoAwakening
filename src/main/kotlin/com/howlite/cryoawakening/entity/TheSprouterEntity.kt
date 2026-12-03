package com.howlite.cryoawakening.entity

import com.geckolib.animatable.GeoEntity
import com.geckolib.animatable.instance.AnimatableInstanceCache
import com.geckolib.animatable.manager.AnimatableManager
import com.geckolib.util.GeckoLibUtil
import com.howlite.cryoawakening.ModBlocks
import com.howlite.cryoawakening.item.ModItems
import net.minecraft.core.BlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.syncher.EntityDataAccessor
import net.minecraft.network.syncher.EntityDataSerializers
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.attributes.AttributeSupplier
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.goal.FloatGoal
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal
import net.minecraft.world.entity.ai.goal.PanicGoal
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal
import net.minecraft.world.entity.ai.goal.TemptGoal
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import java.util.EnumSet
import kotlin.math.cos
import kotlin.math.sin

/**
 * TheSprouterEntity (The Sprouter — Le Semeur / Germeur)
 *
 * Créature préhistorique végétale à 6 pattes dans l'esprit du Sniffer, dotée d'un dos plat
 * recouvert d'un jardin de mousse, fougères et fleurs bioluminescentes pastel (cyan, or, lilas, menthe).
 *
 * Synergie écologique autonome avec The Thawer :
 * - Parcourt la caverne à la recherche des sols `Rimecrust` / `Rimecrust Lichen` dégelés par The Thawer.
 * - Baisse son long museau doux pour semer des spores lumineuses :
 *   - Enrichit `Rimecrust` -> `Rimecrust Lichen` / `Rimebloom Grass`
 *   - Fait pousser `Small Lichen Bush`, occasionnellement des pousses de `Lumesh` et de `Lilas Ancien`.
 * - Attiré et nourri par la poudre d'os, les graines de Lumesh et les pousses de Lilas Ancien.
 */
class TheSprouterEntity(
    entityType: EntityType<out PathfinderMob>,
    level: Level
) : PathfinderMob(entityType, level), GeoEntity {

    private val geoCache: AnimatableInstanceCache = GeckoLibUtil.createInstanceCache(this)

    var sproutAnimTicks: Int
        get() = entityData.get(SPROUT_ANIM_TICKS)
        set(value) = entityData.set(SPROUT_ANIM_TICKS, value.coerceAtLeast(0))

    var sproutCooldown: Int = 60

    override fun defineSynchedData(builder: SynchedEntityData.Builder) {
        super.defineSynchedData(builder)
        builder.define(SPROUT_ANIM_TICKS, 0)
    }

    override fun registerGoals() {
        goalSelector.addGoal(0, FloatGoal(this))
        goalSelector.addGoal(1, PanicGoal(this, 1.35))
        goalSelector.addGoal(2, TemptGoal(this, 1.1, { isTemptingItem(it) }, false))
        goalSelector.addGoal(3, SeedFertileGroundGoal(this))
        goalSelector.addGoal(4, WaterAvoidingRandomStrollGoal(this, 0.85))
        goalSelector.addGoal(5, LookAtPlayerGoal(this, Player::class.java, 10.0f))
        goalSelector.addGoal(6, RandomLookAroundGoal(this))
    }

    private fun isTemptingItem(stack: ItemStack): Boolean {
        return stack.`is`(Items.BONE_MEAL) ||
            stack.`is`(ModItems.LUMESH_SEED) ||
            stack.`is`(ModBlocks.ANCIENT_LILAC_SAPLING_ITEM) ||
            stack.`is`(ModBlocks.SMALL_LICHEN_BUSH_ITEM)
    }

    override fun mobInteract(player: Player, hand: InteractionHand): InteractionResult {
        val held = player.getItemInHand(hand)
        if (isTemptingItem(held)) {
            if (!level().isClientSide) {
                if (!player.abilities.instabuild) {
                    held.shrink(1)
                }
                heal(6.0f)
                sproutCooldown = 0
                sproutAnimTicks = SPROUT_DURATION_TICKS
                performLocalBloomBurst(blockPosition(), radius = 2)

                val sl = level() as ServerLevel
                sl.playSound(null, blockPosition(), SoundEvents.SNIFFER_HAPPY, SoundSource.NEUTRAL, 1.0f, 1.15f)
                sl.sendParticles(ParticleTypes.HEART, x, y + 1.6, z, 6, 0.6, 0.4, 0.6, 0.02)
            }
            return InteractionResult.SUCCESS
        }
        return super.mobInteract(player, hand)
    }

    override fun tick() {
        super.tick()

        if (!level().isClientSide) {
            if (sproutCooldown > 0) sproutCooldown--
            if (sproutAnimTicks > 0) {
                sproutAnimTicks--
            }
        } else {
            spawnAmbientSporeParticles()
        }
    }

    /**
     * Particules atmosphériques fidèles au concept :
     * - Spores bioluminescentes et lucioles pastel qui flottent doucement au-dessus du jardin dorsal.
     * - Nuage de pollen vert-doré sous le museau lors du semis.
     */
    private fun spawnAmbientSporeParticles() {
        val lvl = level()

        // 1. Spores flottantes au-dessus du dos fleuri
        if (tickCount % 4 == 0) {
            val yawRad = Math.toRadians(yBodyRot.toDouble())
            val backOff = (random.nextDouble() - 0.5) * 1.4
            val sideOff = (random.nextDouble() - 0.5) * 1.0
            val px = x - sin(yawRad) * backOff + cos(yawRad) * sideOff
            val pz = z + cos(yawRad) * backOff + sin(yawRad) * sideOff
            val py = y + 1.65 + random.nextDouble() * 0.45

            val particle = if (random.nextInt(3) == 0) ParticleTypes.HAPPY_VILLAGER else ParticleTypes.GLOW
            lvl.addParticle(
                particle,
                px, py, pz,
                (random.nextDouble() - 0.5) * 0.015,
                0.02 + random.nextDouble() * 0.02,
                (random.nextDouble() - 0.5) * 0.015
            )
        }

        // 2. Pollen scintillant qui s'échappe du museau en train de semer
        if (sproutAnimTicks > 0 && tickCount % 2 == 0) {
            val headYawRad = Math.toRadians(yHeadRot.toDouble())
            val fwdX = -sin(headYawRad)
            val fwdZ = cos(headYawRad)
            val nx = x + fwdX * 1.6
            val nz = z + fwdZ * 1.6
            lvl.addParticle(
                ParticleTypes.HAPPY_VILLAGER,
                nx + (random.nextDouble() - 0.5) * 0.45,
                y + 0.25 + random.nextDouble() * 0.25,
                nz + (random.nextDouble() - 0.5) * 0.45,
                0.0, 0.04, 0.0
            )
            lvl.addParticle(
                ParticleTypes.SPORE_BLOSSOM_AIR,
                nx + (random.nextDouble() - 0.5) * 0.6,
                y + 0.5,
                nz + (random.nextDouble() - 0.5) * 0.6,
                0.0, 0.01, 0.0
            )
        }
    }

    /**
     * Fait éclore et verdir une petite zone organique sur le sol fertile autour du museau.
     */
    fun performLocalBloomBurst(center: BlockPos, radius: Int): Int {
        val sl = level() as? ServerLevel ?: return 0
        var bloomed = 0

        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                if (dx * dx + dz * dz > radius * radius + 1) continue
                for (dy in -1..1) {
                    val p = center.offset(dx, dy, dz)
                    if (tryBloomSinglePos(sl, p)) {
                        bloomed++
                        if (bloomed >= 4) break
                    }
                }
                if (bloomed >= 4) break
            }
            if (bloomed >= 4) break
        }

        if (bloomed > 0) {
            sl.playSound(null, center, SoundEvents.BONE_MEAL_USE, SoundSource.NEUTRAL, 0.75f, 1.15f)
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.x + 0.5, center.y + 0.5, center.z + 0.5, 14, 0.7, 0.25, 0.7, 0.04)
            sl.sendParticles(ParticleTypes.GLOW, center.x + 0.5, center.y + 0.6, center.z + 0.5, 10, 0.6, 0.3, 0.6, 0.02)
        }
        return bloomed
    }

    private fun tryBloomSinglePos(sl: ServerLevel, pos: BlockPos): Boolean {
        val state = sl.getBlockState(pos)
        val above = pos.above()
        val aboveState = sl.getBlockState(above)

        if (!aboveState.isAir) return false

        // 1. Rimecrust nu -> Rimecrust Lichen ou Rimebloom Grass vivant !
        if (state.`is`(ModBlocks.RIMECRUST)) {
            val nextFloor = if (random.nextFloat() < 0.38f) {
                ModBlocks.RIMEBLOOM_GRASS.defaultBlockState()
            } else {
                ModBlocks.RIMECRUST_LICHEN.defaultBlockState()
            }
            sl.setBlockAndUpdate(pos, nextFloor)
            if (random.nextFloat() < 0.45f) {
                sl.setBlockAndUpdate(above, ModBlocks.SMALL_LICHEN_BUSH.defaultBlockState())
            }
            return true
        }

        // 2. Sol déjà recouvert de Lichen / Rimebloom / Mousse -> plante flore vivante par-dessus !
        if (state.`is`(ModBlocks.RIMECRUST_LICHEN) ||
            state.`is`(ModBlocks.RIMEBLOOM) ||
            state.`is`(ModBlocks.RIMEBLOOM_GRASS) ||
            state.`is`(Blocks.MOSS_BLOCK)
        ) {
            val roll = random.nextFloat()
            when {
                roll < 0.07f && !hasTreeOrSaplingNearby(sl, above, 5) -> {
                    sl.setBlockAndUpdate(above, ModBlocks.ANCIENT_LILAC_SAPLING.defaultBlockState())
                    return true
                }
                roll < 0.18f && !hasLumeshNearby(sl, above, 4) -> {
                    sl.setBlockAndUpdate(above, ModBlocks.LUMESH_STEM.defaultBlockState())
                    return true
                }
                roll < 0.75f -> {
                    sl.setBlockAndUpdate(above, ModBlocks.SMALL_LICHEN_BUSH.defaultBlockState())
                    return true
                }
            }
        }

        return false
    }

    private fun hasTreeOrSaplingNearby(sl: ServerLevel, center: BlockPos, radius: Int): Boolean {
        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                for (dy in -1..3) {
                    val st = sl.getBlockState(center.offset(dx, dy, dz))
                    if (st.`is`(ModBlocks.ANCIENT_LILAC_SAPLING) || st.`is`(ModBlocks.ANCIENT_LILAC_LOG)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun hasLumeshNearby(sl: ServerLevel, center: BlockPos, radius: Int): Boolean {
        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                for (dy in -1..2) {
                    val st = sl.getBlockState(center.offset(dx, dy, dz))
                    if (st.`is`(ModBlocks.LUMESH_STEM) || st.`is`(ModBlocks.ORANGE_LUMESH) || st.`is`(ModBlocks.YELLOW_LUMESH)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    override fun addAdditionalSaveData(output: ValueOutput) {
        super.addAdditionalSaveData(output)
        output.putInt("SproutCooldown", sproutCooldown)
    }

    override fun readAdditionalSaveData(input: ValueInput) {
        super.readAdditionalSaveData(input)
        sproutCooldown = input.getIntOr("SproutCooldown", 60)
    }

    override fun getAmbientSound(): SoundEvent = SoundEvents.SNIFFER_IDLE
    override fun getHurtSound(damageSource: DamageSource): SoundEvent = SoundEvents.SNIFFER_HURT
    override fun getDeathSound(): SoundEvent = SoundEvents.SNIFFER_DEATH

    override fun getVoicePitch(): Float = 1.08f + (random.nextFloat() - 0.5f) * 0.14f

    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar) {
        // Animations 6-pattes, oreilles souples, fougères et semis gérées dans TheSprouterModel
    }

    override fun getAnimatableInstanceCache(): AnimatableInstanceCache = geoCache

    /**
     * IA autonome : cherche du sol fertile dégelé (`Rimecrust`, `Rimecrust Lichen`, `Rimebloom`),
     * s'en approche, baisse son museau et fait éclore la flore !
     */
    private class SeedFertileGroundGoal(private val sprouter: TheSprouterEntity) : Goal() {
        private var targetPos: BlockPos? = null
        private var workTicks: Int = 0

        init {
            flags = EnumSet.of(Flag.MOVE, Flag.LOOK)
        }

        override fun canUse(): Boolean {
            if (sprouter.sproutCooldown > 0 || sprouter.sproutAnimTicks > 0) return false
            if (sprouter.random.nextInt(15) != 0) return false
            val found = findNearbyFertileFloor() ?: return false
            targetPos = found
            return true
        }

        override fun canContinueToUse(): Boolean {
            val target = targetPos ?: return false
            if (workTicks > 0) return workTicks <= SPROUT_DURATION_TICKS
            return !sprouter.navigation.isDone && sprouter.distanceToSqr(target.x + 0.5, target.y.toDouble(), target.z + 0.5) < 130.0
        }

        override fun start() {
            workTicks = 0
            val target = targetPos ?: return
            sprouter.navigation.moveTo(target.x + 0.5, target.y + 1.0, target.z + 0.5, 0.95)
        }

        override fun stop() {
            targetPos = null
            workTicks = 0
            sprouter.sproutCooldown = 95 + sprouter.random.nextInt(75)
        }

        override fun tick() {
            val target = targetPos ?: return
            val distSqr = sprouter.distanceToSqr(target.x + 0.5, target.y + 0.5, target.z + 0.5)

            sprouter.lookControl.setLookAt(target.x + 0.5, target.y + 0.25, target.z + 0.5, 22.0f, 35.0f)

            if (workTicks == 0) {
                if (distSqr <= 5.5) {
                    sprouter.navigation.stop()
                    workTicks = 1
                    sprouter.sproutAnimTicks = SPROUT_DURATION_TICKS
                    sprouter.level().playSound(
                        null,
                        sprouter.blockPosition(),
                        SoundEvents.SNIFFER_SNIFFING,
                        SoundSource.NEUTRAL,
                        0.8f,
                        1.15f
                    )
                }
            } else {
                workTicks++
                if (workTicks == 24) {
                    sprouter.performLocalBloomBurst(target, radius = 1)
                }
            }
        }

        private fun findNearbyFertileFloor(): BlockPos? {
            val level = sprouter.level()
            val origin = sprouter.blockPosition()
            var bareRimecrust: BlockPos? = null
            var richFloor: BlockPos? = null

            for (attempt in 0 until 26) {
                val dx = Mth.nextInt(sprouter.random, -9, 9)
                val dy = Mth.nextInt(sprouter.random, -2, 2)
                val dz = Mth.nextInt(sprouter.random, -9, 9)
                val p = origin.offset(dx, dy, dz)
                if (!level.getBlockState(p.above()).isAir) continue
                val st = level.getBlockState(p)

                if (st.`is`(ModBlocks.RIMECRUST)) {
                    bareRimecrust = p
                    break
                }
                if (richFloor == null && (
                        st.`is`(ModBlocks.RIMECRUST_LICHEN) ||
                            st.`is`(ModBlocks.RIMEBLOOM) ||
                            st.`is`(ModBlocks.RIMEBLOOM_GRASS) ||
                            st.`is`(Blocks.MOSS_BLOCK)
                        )
                ) {
                    richFloor = p
                }
            }
            return bareRimecrust ?: richFloor
        }
    }

    companion object {
        const val SPROUT_DURATION_TICKS: Int = 38

        val SPROUT_ANIM_TICKS: EntityDataAccessor<Int> =
            SynchedEntityData.defineId(TheSprouterEntity::class.java, EntityDataSerializers.INT)

        fun createAttributes(): AttributeSupplier.Builder {
            return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 36.0)
                .add(Attributes.ARMOR, 2.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.55)
                .add(Attributes.MOVEMENT_SPEED, 0.15)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.TEMPT_RANGE, 12.0)
        }
    }
}
