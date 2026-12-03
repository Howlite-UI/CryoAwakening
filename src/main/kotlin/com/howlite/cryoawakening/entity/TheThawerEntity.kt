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
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.storage.ValueInput
import net.minecraft.world.level.storage.ValueOutput
import java.util.EnumSet
import kotlin.math.cos
import kotlin.math.sin

/**
 * TheThawerEntity (The Thawer — Le Dégeleur)
 *
 * Créature préhistorique massive à 6 pattes inspirée du Sniffer, dotée d'une toison
 * mousse-olive et rouille, d'épines cristallines thermiques incandescentes et de défenses chauffantes.
 *
 * Rôle écologique autonome :
 * - Parcourt la caverne, repère les nappes de glace (`Ice Sheet`, neige, glace) et le schiste/flysch gelé.
 * - Baisse la tête et racle le sol de ses défenses chauffantes dans un nuage de vapeur et de braises,
 *   transformant automatiquement la glace et le sol gelé en `Rimecrust` fertile (puis `Rimecrust Lichen`).
 * - Attiré et nourri par les tranches/graines de Lumesh (ce qui déclenche un dégel immédiat).
 */
class TheThawerEntity(
    entityType: EntityType<out PathfinderMob>,
    level: Level
) : PathfinderMob(entityType, level), GeoEntity {

    private val geoCache: AnimatableInstanceCache = GeckoLibUtil.createInstanceCache(this)

    var thawAnimTicks: Int
        get() = entityData.get(THAW_ANIM_TICKS)
        set(value) = entityData.set(THAW_ANIM_TICKS, value.coerceAtLeast(0))

    var thawCooldown: Int = 60

    override fun defineSynchedData(builder: SynchedEntityData.Builder) {
        super.defineSynchedData(builder)
        builder.define(THAW_ANIM_TICKS, 0)
    }

    override fun registerGoals() {
        goalSelector.addGoal(0, FloatGoal(this))
        goalSelector.addGoal(1, PanicGoal(this, 1.35))
        goalSelector.addGoal(2, TemptGoal(this, 1.1, { isTemptingItem(it) }, false))
        goalSelector.addGoal(3, ThawFrozenGroundGoal(this))
        goalSelector.addGoal(4, WaterAvoidingRandomStrollGoal(this, 0.85))
        goalSelector.addGoal(5, LookAtPlayerGoal(this, Player::class.java, 10.0f))
        goalSelector.addGoal(6, RandomLookAroundGoal(this))
    }

    private fun isTemptingItem(stack: ItemStack): Boolean {
        return stack.`is`(ModItems.ORANGE_LUMESH_SLICE) ||
            stack.`is`(ModItems.YELLOW_LUMESH_SLICE) ||
            stack.`is`(ModItems.LUMESH_SEED)
    }

    override fun mobInteract(player: Player, hand: InteractionHand): InteractionResult {
        val held = player.getItemInHand(hand)
        if (isTemptingItem(held)) {
            if (!level().isClientSide) {
                if (!player.abilities.instabuild) {
                    held.shrink(1)
                }
                heal(6.0f)
                thawCooldown = 0
                thawAnimTicks = THAW_DURATION_TICKS
                performLocalThawBurst(blockPosition(), radius = 2)

                val sl = level() as ServerLevel
                sl.playSound(null, blockPosition(), SoundEvents.SNIFFER_HAPPY, SoundSource.NEUTRAL, 1.0f, 0.9f)
                sl.sendParticles(ParticleTypes.HEART, x, y + 1.6, z, 6, 0.6, 0.4, 0.6, 0.02)
            }
            return InteractionResult.SUCCESS
        }
        return super.mobInteract(player, hand)
    }

    override fun tick() {
        super.tick()

        if (!level().isClientSide) {
            if (thawCooldown > 0) thawCooldown--
            if (thawAnimTicks > 0) {
                thawAnimTicks--
            }
        } else {
            spawnAmbientThermalParticles()
        }
    }

    /**
     * Particules atmosphériques fidèles au concept :
     * - Fines braises dorées qui montent des cristaux dorsaux thermiques.
     * - Douces bouffées de vapeur chaude qui sortent des narines du museau.
     * - Nuage de vapeur et d'éclaboussures sous les défenses lors du dégel.
     */
    private fun spawnAmbientThermalParticles() {
        val lvl = level()

        // 1. Braises montant lentement de la crête dorsale incandescente
        if (tickCount % 5 == 0) {
            val yawRad = Math.toRadians(yBodyRot.toDouble())
            val backOff = (random.nextDouble() - 0.5) * 1.4
            val sideOff = (random.nextDouble() - 0.5) * 0.9
            val px = x - sin(yawRad) * backOff + cos(yawRad) * sideOff
            val pz = z + cos(yawRad) * backOff + sin(yawRad) * sideOff
            val py = y + 1.65 + random.nextDouble() * 0.3
            lvl.addParticle(
                ParticleTypes.SMALL_FLAME,
                px, py, pz,
                (random.nextDouble() - 0.5) * 0.015,
                0.025 + random.nextDouble() * 0.02,
                (random.nextDouble() - 0.5) * 0.015
            )
        }

        // 2. Vapeur tiède qui s'échappe du museau (respiration rythmique)
        val breathCycle = tickCount % 44
        if (breathCycle in 0..4 || thawAnimTicks > 0) {
            val headYawRad = Math.toRadians(yHeadRot.toDouble())
            val fwdX = -sin(headYawRad)
            val fwdZ = cos(headYawRad)
            val rightX = cos(headYawRad)
            val rightZ = sin(headYawRad)
            val sideSign = if (tickCount % 2 == 0) 0.22 else -0.22
            val snoutY = if (thawAnimTicks > 0) y + 0.45 else y + 0.88
            val nx = x + fwdX * 1.55 + rightX * sideSign
            val nz = z + fwdZ * 1.55 + rightZ * sideSign

            if (thawAnimTicks > 0) {
                if (tickCount % 2 == 0) {
                    lvl.addParticle(
                        ParticleTypes.CLOUD,
                        nx, snoutY, nz,
                        fwdX * 0.03 + (random.nextDouble() - 0.5) * 0.04,
                        0.035,
                        fwdZ * 0.03 + (random.nextDouble() - 0.5) * 0.04
                    )
                    lvl.addParticle(
                        ParticleTypes.SPLASH,
                        nx, y + 0.15, nz,
                        (random.nextDouble() - 0.5) * 0.08,
                        0.08,
                        (random.nextDouble() - 0.5) * 0.08
                    )
                }
            } else if (breathCycle % 2 == 0) {
                lvl.addParticle(
                    ParticleTypes.POOF,
                    nx, snoutY, nz,
                    fwdX * 0.035,
                    0.012,
                    fwdZ * 0.035
                )
            }
        }
    }

    /**
     * Dégèle et laboure une petite zone organique au sol (nappes de glace -> air, glace/schiste/flysch -> Rimecrust).
     */
    fun performLocalThawBurst(center: BlockPos, radius: Int): Int {
        val sl = level() as? ServerLevel ?: return 0
        var converted = 0

        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                if (dx * dx + dz * dz > radius * radius + 1) continue
                for (dy in -1..1) {
                    val p = center.offset(dx, dy, dz)
                    if (tryThawSinglePos(sl, p)) {
                        converted++
                        if (converted >= 5) break
                    }
                }
                if (converted >= 5) break
            }
            if (converted >= 5) break
        }

        if (converted > 0) {
            sl.playSound(null, center, SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.4f, 1.35f)
            sl.sendParticles(ParticleTypes.CLOUD, center.x + 0.5, center.y + 0.35, center.z + 0.5, 10, 0.7, 0.15, 0.7, 0.02)
            sl.sendParticles(ParticleTypes.SPLASH, center.x + 0.5, center.y + 0.2, center.z + 0.5, 12, 0.6, 0.1, 0.6, 0.05)
        }
        return converted
    }

    private fun tryThawSinglePos(sl: ServerLevel, pos: BlockPos): Boolean {
        val state = sl.getBlockState(pos)

        // 1. Faire fondre les nappes de glace / neige en surface
        if (state.`is`(ModBlocks.ICE_SHEET) || state.`is`(ModBlocks.BLUE_ICE_SHEET) || state.`is`(Blocks.SNOW)) {
            sl.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
            // Et transformer directement le bloc dessous en Rimecrust s'il est éligible
            val below = pos.below()
            if (isTillableFrozenFloor(sl.getBlockState(below))) {
                sl.setBlockAndUpdate(below, ModBlocks.RIMECRUST.defaultBlockState())
            }
            return true
        }

        // 2. Transformer un sol gelé exposé à l'air libre en Rimecrust fertile
        if (isTillableFrozenFloor(state) && sl.getBlockState(pos.above()).isAir) {
            sl.setBlockAndUpdate(pos, ModBlocks.RIMECRUST.defaultBlockState())
            return true
        }

        // 3. Parfois enrichir le Rimecrust déjà dégelé en Rimecrust Lichen vivant
        if (state.`is`(ModBlocks.RIMECRUST) && sl.getBlockState(pos.above()).isAir && random.nextFloat() < 0.25f) {
            sl.setBlockAndUpdate(pos, ModBlocks.RIMECRUST_LICHEN.defaultBlockState())
            return true
        }

        return false
    }

    override fun addAdditionalSaveData(output: ValueOutput) {
        super.addAdditionalSaveData(output)
        output.putInt("ThawCooldown", thawCooldown)
    }

    override fun readAdditionalSaveData(input: ValueInput) {
        super.readAdditionalSaveData(input)
        thawCooldown = input.getIntOr("ThawCooldown", 60)
    }

    override fun getAmbientSound(): SoundEvent = SoundEvents.SNIFFER_IDLE
    override fun getHurtSound(damageSource: DamageSource): SoundEvent = SoundEvents.SNIFFER_HURT
    override fun getDeathSound(): SoundEvent = SoundEvents.SNIFFER_DEATH

    override fun getVoicePitch(): Float = 0.78f + (random.nextFloat() - 0.5f) * 0.12f

    override fun registerControllers(controllers: AnimatableManager.ControllerRegistrar) {
        // Animations 6-pattes, souffle, balancement & raclage de défenses gérées de manière procédurale dans TheThawerModel
    }

    override fun getAnimatableInstanceCache(): AnimatableInstanceCache = geoCache

    /**
     * IA autonome : cherche du givre / sol gelé proche, s'en approche, baisse ses défenses chauffantes
     * et transforme la zone en Rimecrust fertile !
     */
    private class ThawFrozenGroundGoal(private val thawer: TheThawerEntity) : Goal() {
        private var targetPos: BlockPos? = null
        private var workTicks: Int = 0

        init {
            flags = EnumSet.of(Flag.MOVE, Flag.LOOK)
        }

        override fun canUse(): Boolean {
            if (thawer.thawCooldown > 0 || thawer.thawAnimTicks > 0) return false
            if (thawer.random.nextInt(15) != 0) return false
            val found = findNearbyFrozenBlock() ?: return false
            targetPos = found
            return true
        }

        override fun canContinueToUse(): Boolean {
            val target = targetPos ?: return false
            if (workTicks > 0) return workTicks <= THAW_DURATION_TICKS
            return !thawer.navigation.isDone && thawer.distanceToSqr(target.x + 0.5, target.y.toDouble(), target.z + 0.5) < 120.0
        }

        override fun start() {
            workTicks = 0
            val target = targetPos ?: return
            thawer.navigation.moveTo(target.x + 0.5, target.y + 1.0, target.z + 0.5, 0.95)
        }

        override fun stop() {
            targetPos = null
            workTicks = 0
            thawer.thawCooldown = 90 + thawer.random.nextInt(70)
        }

        override fun tick() {
            val target = targetPos ?: return
            val distSqr = thawer.distanceToSqr(target.x + 0.5, target.y + 0.5, target.z + 0.5)

            thawer.lookControl.setLookAt(target.x + 0.5, target.y + 0.2, target.z + 0.5, 20.0f, 35.0f)

            if (workTicks == 0) {
                if (distSqr <= 5.5) {
                    thawer.navigation.stop()
                    workTicks = 1
                    thawer.thawAnimTicks = THAW_DURATION_TICKS
                    thawer.level().playSound(
                        null,
                        thawer.blockPosition(),
                        SoundEvents.SNIFFER_SNIFFING,
                        SoundSource.NEUTRAL,
                        0.85f,
                        0.82f
                    )
                }
            } else {
                workTicks++
                if (workTicks == 24) {
                    thawer.performLocalThawBurst(target, radius = 1)
                }
            }
        }

        private fun findNearbyFrozenBlock(): BlockPos? {
            val level = thawer.level()
            val origin = thawer.blockPosition()
            var bestIceSheet: BlockPos? = null
            var bestFloor: BlockPos? = null

            for (attempt in 0 until 24) {
                val dx = Mth.nextInt(thawer.random, -8, 8)
                val dy = Mth.nextInt(thawer.random, -2, 2)
                val dz = Mth.nextInt(thawer.random, -8, 8)
                val p = origin.offset(dx, dy, dz)
                val st = level.getBlockState(p)

                if (st.`is`(ModBlocks.ICE_SHEET) || st.`is`(ModBlocks.BLUE_ICE_SHEET) || st.`is`(Blocks.SNOW)) {
                    bestIceSheet = p
                    break
                }
                if (bestFloor == null && isTillableFrozenFloor(st) && level.getBlockState(p.above()).isAir) {
                    bestFloor = p
                }
            }
            return bestIceSheet ?: bestFloor
        }
    }

    companion object {
        const val THAW_DURATION_TICKS: Int = 40

        val THAW_ANIM_TICKS: EntityDataAccessor<Int> =
            SynchedEntityData.defineId(TheThawerEntity::class.java, EntityDataSerializers.INT)

        fun isTillableFrozenFloor(state: BlockState): Boolean {
            return state.`is`(ModBlocks.ICE_SHEET_SHIVERING_SHALE_STONE) ||
                state.`is`(ModBlocks.BLUE_ICE_SHEET_SHIVERING_SHALE_STONE) ||
                state.`is`(ModBlocks.ICE_SHEET_GABBRO_STONE) ||
                state.`is`(ModBlocks.BLUE_ICE_SHEET_GABBRO_STONE) ||
                state.`is`(ModBlocks.SHIVERING_SHALE_STONE) ||
                state.`is`(ModBlocks.FROZEN_FLYSCH) ||
                state.`is`(ModBlocks.BLUE_FROZEN_FLYSCH) ||
                state.`is`(Blocks.ICE) ||
                state.`is`(Blocks.PACKED_ICE)
        }

        fun createAttributes(): AttributeSupplier.Builder {
            return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.ARMOR, 4.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.MOVEMENT_SPEED, 0.14)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.TEMPT_RANGE, 12.0)
        }
    }
}
