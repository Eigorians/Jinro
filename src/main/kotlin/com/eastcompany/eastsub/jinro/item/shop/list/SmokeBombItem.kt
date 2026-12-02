package com.eastcompany.eastsub.jinro.item.shop.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import kotlin.random.Random

/**
 * 煙玉。右クリックで投げると、少しして煙が噴き出す（スニークしながら投げると起爆が遅くなる）。
 *
 * 煙の中にいる人は
 *  ・目が見えにくくなる（盲目）
 *  ・頭上のネームタグが隠れる（NameTagManager が isInSmoke を見て隠す）
 */
object SmokeBombItem : CustomItem() {
    override val id = "smoke_bomb" // 💡 JSONのタグ指定 "smoke_bomb" と一致させています
    override val material = Material.SNOWBALL
    override val displayName = "煙玉(右クリックで使用)"

    override val description = listOf(
        "[アイテム説明]",
        "投げるとすぐに煙が噴き出す",
        "スニークしながら投擲で起爆までの時間が延びる"
    )

    override val itemModel = "smoke_bomb"
    override val hasRightClickEffect = true // 独自に投げる（雪玉としては投げない）
    override val amount = 1

    // ─── 煙の設定 ───
    private const val FUSE_TICKS = 15L          // 投げてから煙が出るまで（0.75秒）
    private const val FUSE_TICKS_SNEAK = 45L    // スニーク時（2.25秒）
    private const val SMOKE_SECONDS = 10        // 煙が残る時間
    private const val SMOKE_RADIUS = 4.0        // 煙の半径（ブロック）
    private const val SMOKE_HEIGHT = 3.0        // 煙の高さ（ブロック）

    /** いま出ている煙（中心と、消える時刻） */
    private data class SmokeZone(val center: Location, val endTick: Long)
    private val zones = mutableListOf<SmokeZone>()

    /** その場所が煙の中か（ネームタグを隠す判定などに使う） */
    fun isInSmoke(loc: Location): Boolean {
        val now = Jinro.instance.server.currentTick.toLong()
        zones.removeIf { it.endTick <= now }
        return zones.any { inZone(it.center, loc) }
    }

    private fun inZone(center: Location, loc: Location): Boolean {
        if (center.world != loc.world) return false
        val dy = loc.y - center.y
        if (dy < -1.0 || dy > SMOKE_HEIGHT) return false
        val dx = loc.x - center.x
        val dz = loc.z - center.z
        return dx * dx + dz * dz <= SMOKE_RADIUS * SMOKE_RADIUS
    }

    override fun create(amount: Int): ItemStack {
        val item = super.create(amount) // 親クラスの基本生成（不壊・PDC登録）
        val meta = item.itemMeta ?: return item

        meta.displayName(Component.text(displayName, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
        meta.lore(description.map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })
        meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_UNBREAKABLE)

        item.itemMeta = meta
        return item
    }

    override fun onRightClick(player: Player, itemStack: ItemStack): Boolean {
        val world = player.world
        val spawnLoc = player.eyeLocation.add(player.location.direction.multiply(0.5))

        // 投げる（手投げ爆弾と同じく、拾えないアイテムとして飛ばす）
        val thrown = world.dropItem(spawnLoc, create(1))
        thrown.pickupDelay = Int.MAX_VALUE
        thrown.isPersistent = false
        thrown.velocity = player.location.direction.multiply(0.8)

        world.playSound(player.location, Sound.ENTITY_SNOWBALL_THROW, 1.0f, 0.8f)

        val fuse = if (player.isSneaking) FUSE_TICKS_SNEAK else FUSE_TICKS
        object : BukkitRunnable() {
            override fun run() {
                if (thrown.isValid) burst(thrown)
            }
        }.runTaskLater(Jinro.instance, fuse)

        return true
    }

    /** 煙を噴き出す */
    private fun burst(thrown: Item) {
        val center = thrown.location.clone()
        thrown.remove()
        val world = center.world ?: return
        val plugin = Jinro.instance

        world.playSound(center, Sound.BLOCK_FIRE_EXTINGUISH, 1.2f, 0.6f)
        world.playSound(center, Sound.ENTITY_GENERIC_EXTINGUISH_FIRE, 1.0f, 0.5f)

        val endTick = plugin.server.currentTick.toLong() + SMOKE_SECONDS * 20
        val zone = SmokeZone(center, endTick)
        zones += zone

        val smokeDust = Particle.DustOptions(Color.fromRGB(210, 210, 210), 4.0f)
        val darkDust = Particle.DustOptions(Color.fromRGB(150, 150, 150), 3.0f)

        object : BukkitRunnable() {
            var tick = 0L
            override fun run() {
                if (plugin.server.currentTick >= endTick || !JinroGameManager.isGameRunning) {
                    zones.remove(zone)
                    cancel()
                    return
                }

                // 2tickごとに、煙の範囲いっぱいに濃い煙の粒を出す
                if (tick % 2 == 0L) {
                    repeat(45) {
                        val angle = Random.nextDouble(0.0, Math.PI * 2)
                        val r = SMOKE_RADIUS * Math.sqrt(Random.nextDouble())
                        val p = center.clone().add(Math.cos(angle) * r, Random.nextDouble(0.0, SMOKE_HEIGHT), Math.sin(angle) * r)
                        world.spawnParticle(Particle.DUST, p, 1, 0.0, 0.0, 0.0, 0.0, if (it % 3 == 0) darkDust else smokeDust)
                    }
                    world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, center, 3, 1.0, 0.3, 1.0, 0.01)
                }

                // 10tickごとに、煙の中の人を見えにくくする
                if (tick % 10 == 0L) {
                    for (gp in JinroGameManager.gamePlayers.values) {
                        val p = gp.player ?: continue
                        if (!gp.isAlive || !inZone(center, p.location)) continue
                        p.addPotionEffect(PotionEffect(PotionEffectType.BLINDNESS, 30, 0, true, false, false))
                    }
                }
                tick++
            }
        }.runTaskTimer(plugin, 0L, 1L)
    }
}
