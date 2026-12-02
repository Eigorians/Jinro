package com.eastcompany.eastsub.jinro.item.shop.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.SoundCategory
import org.bukkit.World
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.Vector

/**
 * datapack の杖（functions/item/wand）の移植。
 * ・右クリックで、目の前から魔法弾をまっすぐ撃つ（重力なし・最大 50tick 飛ぶ）
 * ・1発撃つと 2 秒（40tick）撃てない（datapack の「耐久値が回復するまで」）
 * ・名前に残り回数が出る（例：炎の杖[20]）。0 になったら壊れる
 * ・撃った本人には当たらない（雷の杖は、壁で跳ね返ったあとは本人にも当たる）
 */
abstract class WandItem : CustomItem() {
    /** 杖の名前（「炎の杖」など。名前の後ろに [残り回数] が付く） */
    abstract val baseName: String
    abstract val maxUses: Int
    /** 弾の速さ（1tick に進むマス数） */
    abstract val speed: Double
    abstract val color: Color
    abstract val shootSound: String
    abstract val shootVolume: Float
    abstract val shootPitch: Float
    /** lore の最後の行（「‣ Attack: 」＋ハート） */
    abstract val statLabel: String
    abstract val statHearts: String

    override val material = Material.CARROT_ON_A_STICK
    override val displayName get() = baseName
    override val itemModel get() = id
    override val hasRightClickEffect = true
    override val amount = 1

    /** 壁や床に当たったら跳ね返るか（雷の杖） */
    open val bounces: Boolean = false

    /** 相手に直撃したとき */
    abstract fun onHit(shooter: Player, target: LivingEntity, at: Location)

    /** 壁や床に当たって消えるとき（直撃したときは呼ばれない） */
    open fun onWall(shooter: Player, at: Location) {
        blackPuff(at)
    }

    companion object {
        val USES_KEY = NamespacedKey(Jinro.instance, "wand_uses")
        private const val RECHARGE_TICKS = 40
        private const val LIFE_TICKS = 50
        private const val HIT_RADIUS = 0.3

        fun blackPuff(at: Location) {
            at.world.spawnParticle(Particle.DUST, at, 5, 0.3, 0.3, 0.3, 0.0, Particle.DustOptions(Color.BLACK, 1.8f), true)
        }
    }

    override fun create(amount: Int): ItemStack = withUses(super.create(amount), maxUses)

    /** 残り回数を書き込み、名前を「炎の杖[N]」にする */
    private fun withUses(item: ItemStack, uses: Int): ItemStack {
        val meta = item.itemMeta ?: return item
        meta.persistentDataContainer.set(USES_KEY, PersistentDataType.INTEGER, uses)
        meta.displayName(Component.text("$baseName[$uses]", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
        meta.lore(description.dropLast(1).map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) } +
            Component.text(statLabel, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                .append(Component.text(statHearts, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)))
        if (!meta.hasEnchant(Enchantment.VANISHING_CURSE)) meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true)
        meta.setEnchantmentGlintOverride(false)
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE)
        // 杖ごとに別のクールダウン（炎の杖を撃っても氷の杖は撃てる）
        meta.setUseCooldown(meta.useCooldown.apply {
            cooldownSeconds = RECHARGE_TICKS / 20f
            cooldownGroup = NamespacedKey(Jinro.instance, id)
        })
        item.itemMeta = meta
        return item
    }

    // 撃っても個数は減らさない（残り回数で管理する）ので、親の「1個減らす」処理は使わない
    override fun handleRightClick(player: Player, itemStack: ItemStack): Boolean {
        // メインハンドに杖があるときのオフハンドの杖は CustomItemListener 側で止める（datapack と同じ）
        if (player.hasCooldown(itemStack)) return true

        shoot(player)
        player.setCooldown(itemStack, RECHARGE_TICKS)

        // 残り回数を減らす。0 になったら壊れる
        val left = (itemStack.itemMeta?.persistentDataContainer?.get(USES_KEY, PersistentDataType.INTEGER) ?: maxUses) - 1
        if (left <= 0) {
            itemStack.amount = 0
            val eye = player.eyeLocation
            eye.world.spawnParticle(Particle.ITEM, eye.add(eye.direction.multiply(0.5)).add(0.0, -0.25, 0.0), 4, 0.15, 0.15, 0.15, 0.0, create(1), true)
            player.world.playSound(player.location, Sound.ENTITY_ITEM_BREAK, 1f, 1f)
        } else {
            val updated = withUses(itemStack.clone(), left)
            itemStack.itemMeta = updated.itemMeta
        }
        return true
    }

    private fun shoot(player: Player) {
        val world = player.world
        world.playSound(player.location, shootSound, SoundCategory.MASTER, shootVolume, shootPitch)

        val eye = player.eyeLocation
        val dir = eye.direction.normalize()
        val start = eye.clone().add(dir.clone().multiply(0.5)).add(0.0, -0.1, 0.0)

        // 撃った場所が壁の中なら、その場で当たった扱い
        if (!start.block.isPassable) {
            onWall(player, start)
            return
        }
        Bullet(player, start, dir.multiply(speed)).runTaskTimer(Jinro.instance, 1L, 1L)
    }

    /** 当たる相手か（撃った本人・死んだ人・観戦者・ショップ・防具立ては当たらない） */
    private fun canHit(entity: LivingEntity, shooter: Player, shooterHittable: Boolean): Boolean {
        if (entity.isDead) return false
        if (entity == shooter && !shooterHittable) return false
        if (entity is ArmorStand) return false
        if (com.eastcompany.eastsub.jinro.manager.utils.ShopManager.isShop(entity)) return false
        if (entity is Player) {
            if (entity.gameMode == GameMode.SPECTATOR) return false
            if (JinroGameManager.isGameRunning && JinroGameManager.gamePlayers[entity.uniqueId]?.isAlive == false) return false
        }
        return true
    }

    private inner class Bullet(val shooter: Player, var pos: Location, var vel: Vector) : BukkitRunnable() {
        var age = 0
        var shooterHittable = false
        val world: World = pos.world
        val dust = Particle.DustOptions(color, 1.8f)

        override fun run() {
            if (++age > LIFE_TICKS || !shooter.isOnline) { cancel(); return }
            // 1tick の移動を細かく分けて、壁と相手を調べる
            val steps = kotlin.math.ceil(vel.length() / 0.25).toInt().coerceAtLeast(1)
            val step = vel.clone().multiply(1.0 / steps)
            repeat(steps) {
                val next = pos.clone().add(step)
                if (!next.block.isPassable) {
                    if (bounces) {
                        bounce(step)
                        return@repeat
                    }
                    onWall(shooter, pos)
                    cancel(); return
                }
                pos = next
                val target = world.getNearbyLivingEntities(pos, 2.0)
                    .firstOrNull { canHit(it, shooter, shooterHittable) && it.boundingBox.clone().expand(HIT_RADIUS).contains(pos.toVector()) }
                if (target != null) {
                    onHit(shooter, target, pos.clone())
                    cancel(); return
                }
            }
            world.spawnParticle(Particle.DUST, pos, 2, 0.0, 0.0, 0.0, 0.0, dust, true)
        }

        /** 雷の杖：ぶつかった向きだけ速度を反転する */
        private fun bounce(step: Vector) {
            fun blocked(dx: Double, dy: Double, dz: Double) = !pos.clone().add(dx, dy, dz).block.isPassable
            var flipped = false
            if (step.x != 0.0 && blocked(step.x, 0.0, 0.0)) { vel.x = -vel.x; step.x = -step.x; flipped = true }
            if (step.y != 0.0 && blocked(0.0, step.y, 0.0)) { vel.y = -vel.y; step.y = -step.y; flipped = true }
            if (step.z != 0.0 && blocked(0.0, 0.0, step.z)) { vel.z = -vel.z; step.z = -step.z; flipped = true }
            if (!flipped) { vel.multiply(-1); step.multiply(-1) }
            world.playSound(pos, Sound.ITEM_TRIDENT_RETURN, SoundCategory.MASTER, 0.3f, 2f)
            // 跳ね返ったあとは撃った本人にも当たる（datapack と同じ）
            shooterHittable = true
        }
    }
}

/** 炎の杖：直撃 7、着弾した周り（3×3×3）に 3 の爆発ダメージ。壁や床に当たっても爆発する */
object FireWandItem : WandItem() {
    override val id = "fire_wand"
    override val baseName = "炎の杖"
    override val maxUses = 20
    override val speed = 1.2
    override val color: Color = Color.fromRGB(255, 89, 25)
    override val shootSound = "minecraft:item.firecharge.use"
    override val shootVolume = 0.5f
    override val shootPitch = 1f
    override val statLabel = "‣ Attack: "
    override val statHearts = ""
    override val description = listOf("[アイテム説明]", "魔力が込められた杖", "着弾地点で爆発する魔法弾を放つ", statLabel + statHearts)

    override fun onHit(shooter: Player, target: LivingEntity, at: Location) {
        target.damage(7.0, shooter)
        explode(shooter, at, target)
    }

    override fun onWall(shooter: Player, at: Location) = explode(shooter, at, null)

    private fun explode(shooter: Player, at: Location, direct: LivingEntity?) {
        blackPuff(at)
        at.world.spawnParticle(Particle.EXPLOSION, at, 1, 0.0, 0.0, 0.0, 0.0, null, true)
        at.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.MASTER, 0.2f, 1f)
        at.world.getNearbyLivingEntities(at, 1.5).forEach {
            if (it == direct || it is ArmorStand || com.eastcompany.eastsub.jinro.manager.utils.ShopManager.isShop(it)) return@forEach
            if (it is Player && it.gameMode == GameMode.SPECTATOR) return@forEach
            it.damage(3.0, shooter)
        }
    }
}

/** 氷の杖：直撃 5 と鈍化 II（2 秒） */
object IceWandItem : WandItem() {
    override val id = "ice_wand"
    override val baseName = "氷の杖"
    override val maxUses = 20
    override val speed = 1.4
    override val color: Color = Color.fromRGB(0, 255, 255)
    override val shootSound = "minecraft:item.ominous_bottle.dispose"
    override val shootVolume = 1f
    override val shootPitch = 0.84f
    override val statLabel = "‣ Attack: "
    override val statHearts = ""
    override val description = listOf("[アイテム説明]", "魔力が込められた杖", "直撃すると移動速度が低下する魔法弾を放つ", statLabel + statHearts)

    override fun onHit(shooter: Player, target: LivingEntity, at: Location) {
        blackPuff(at)
        target.damage(5.0, shooter)
        target.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 40, 1))
    }
}

/** 雷の杖：弾が速く、壁や床で跳ね返る。直撃 5 */
object ThunderWandItem : WandItem() {
    override val id = "thunder_wand"
    override val baseName = "雷の杖"
    override val maxUses = 20
    override val speed = 1.6
    override val color: Color = Color.fromRGB(255, 255, 0)
    override val shootSound = "minecraft:item.trident.return"
    override val shootVolume = 1f
    override val shootPitch = 1.3f
    override val statLabel = "‣ Attack: "
    override val statHearts = ""
    override val description = listOf("[アイテム説明]", "魔力が込められた杖", "弾速が速く、壁で反射する魔法弾を放つ", statLabel + statHearts)
    override val bounces = true

    override fun onHit(shooter: Player, target: LivingEntity, at: Location) {
        blackPuff(at)
        target.damage(5.0, shooter)
    }
}

/** 回復の杖：直撃した相手を回復（即時回復 I） */
object HealWandItem : WandItem() {
    override val id = "heal_wand"
    override val baseName = "回復の杖"
    override val maxUses = 10
    override val speed = 1.0
    override val color: Color = Color.fromRGB(255, 102, 255)
    override val shootSound = "minecraft:entity.ender_eye.death"
    override val shootVolume = 1f
    override val shootPitch = 1.9f
    override val statLabel = "‣ Recovery: "
    override val statHearts = ""
    override val description = listOf("[アイテム説明]", "魔力が込められた杖", "直撃すると回復する魔法弾を放つ", statLabel + statHearts)

    override fun onHit(shooter: Player, target: LivingEntity, at: Location) {
        target.world.spawnParticle(Particle.HEART, target.location.add(0.0, 1.0, 0.0), 3, 0.3, 0.3, 0.3, 0.0, null, true)
        target.addPotionEffect(PotionEffect(PotionEffectType.INSTANT_HEALTH, 1, 0, true))
    }
}
