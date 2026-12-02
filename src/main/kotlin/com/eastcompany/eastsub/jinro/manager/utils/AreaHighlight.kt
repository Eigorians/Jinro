package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.persistence.PersistentDataType

/**
 * 基準点ツール（磁石石）を持っている間、マップ範囲の中にいれば、
 * 周りの「歩ける場所（到達可能マップ）」の地面を緑の粒でハイライトする（本人にだけ見える）。
 */
object AreaHighlight {
    private val plugin: Jinro get() = Jinro.instance
    private val toolMapKey by lazy { NamespacedKey(plugin, "tool_map_name") }

    private const val RADIUS = 16
    private const val DY = 8
    private val dust = Particle.DustOptions(Color.LIME, 1.0f)

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 20L, 10L)
    }

    private fun tick() {
        for (player in Bukkit.getOnlinePlayers()) {
            val item = player.inventory.itemInMainHand
            if (item.type != Material.LODESTONE) continue
            val mapName = item.itemMeta?.persistentDataContainer?.get(toolMapKey, PersistentDataType.STRING) ?: continue
            val data = plugin.configManager.gameConfig.mapData[mapName] ?: continue
            val c1 = data.areaCorner1 ?: continue
            val c2 = data.areaCorner2 ?: continue
            val loc = player.location
            if (c1.world != loc.world) continue
            val inside = loc.blockX in minOf(c1.blockX, c2.blockX)..maxOf(c1.blockX, c2.blockX) &&
                loc.blockZ in minOf(c1.blockZ, c2.blockZ)..maxOf(c1.blockZ, c2.blockZ)
            if (!inside) {
                player.sendActionBar(Component.text("マップ範囲の外です", NamedTextColor.GRAY))
                continue
            }
            val area = WalkableArea.get(mapName)
            if (area == null) {
                player.sendActionBar(Component.text("到達可能マップがまだありません（/jinro area build で作る）", NamedTextColor.YELLOW))
                continue
            }
            WalkableArea.cellsNear(area, loc.blockX, loc.blockY, loc.blockZ, RADIUS, DY).forEach {
                player.spawnParticle(Particle.DUST, it.add(0.0, 0.1, 0.0), 1, 0.0, 0.0, 0.0, 0.0, dust)
            }
        }
    }
}
