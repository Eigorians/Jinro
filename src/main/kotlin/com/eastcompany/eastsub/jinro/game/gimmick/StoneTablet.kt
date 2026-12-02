package com.eastcompany.eastsub.jinro.game.gimmick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import java.util.UUID

/**
 * マップギミック「石版」（datapack の gimmic/surviver_check_stone_slab と同じモデル・同じ動き）。
 * ・登録した場所に石版のモデル（item_display）とクリック範囲（interaction）を出す（いつでも見える）
 * ・3マス以内で見ると、アクションバーに「プレイヤーの状況を確認する (右クリック)」
 * ・試合中に右クリックすると、参加者全員の「生存／死亡」が本人のチャットに出る（死んだ人も使える）
 */
object StoneTablet : Listener {
    private val plugin: Jinro get() = Jinro.instance
    private val TABLET_KEY by lazy { NamespacedKey(plugin, "stone_tablet") }

    /** 連打しても何度も出ないように（ミリ秒） */
    private const val COOLDOWN_MS = 1000L
    private const val LOOK_DISTANCE = 3.0
    private val lastUse = HashMap<UUID, Long>()

    /** 出している石版（登録場所のキー → モデルとクリック範囲） */
    private val spawned = LinkedHashMap<String, List<Entity>>()

    init {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            sync()
            if (!JinroGameManager.isGameRunning || spawned.isEmpty()) return@Runnable
            // 石版を見ている人にアクションバーで案内する
            for (player in Bukkit.getOnlinePlayers()) {
                val target = player.getTargetEntity(LOOK_DISTANCE.toInt()) ?: continue
                if (isTablet(target)) player.sendActionBar(Component.text("プレイヤーの状況を確認する (右クリック)"))
            }
        }, 20L, 10L)
    }

    private fun key(l: Location) = "${l.world?.name}:${l.blockX}:${l.blockY}:${l.blockZ}:${l.yaw}"

    private fun currentTablets(): List<Location> {
        val config = plugin.configManager.gameConfig
        return config.mapData[config.selectedMap]?.tablets.orEmpty()
    }

    fun isTablet(e: Entity) = e.persistentDataContainer.has(TABLET_KEY, PersistentDataType.BYTE)

    /** 登録と出している石版を合わせる（増えた・減った・消えた石版を出し直す） */
    private fun sync() {
        val want = currentTablets().associateBy { key(it) }
        (spawned.keys - want.keys).forEach { k -> spawned.remove(k)?.forEach { it.remove() } }
        for ((k, loc) in want) {
            val parts = spawned[k]
            if (parts != null && parts.all { it.isValid }) continue
            parts?.forEach { it.remove() }
            spawned.remove(k)
            if (loc.world?.isChunkLoaded(loc.blockX shr 4, loc.blockZ shr 4) == true) spawned[k] = spawnAt(loc)
        }
    }

    private fun spawnAt(loc: Location): List<Entity> {
        val world = loc.world!!
        // モデルの 0〜16 がブロックの下端〜上端に来るよう、ブロックの中心に出す
        val center = Location(world, loc.blockX + 0.5, loc.blockY + 0.5, loc.blockZ + 0.5, loc.yaw, 0f)
        val display = world.spawn(center, ItemDisplay::class.java) { d ->
            d.isPersistent = false
            d.setItemStack(ItemStack(Material.DIRT).apply {
                editMeta { it.itemModel = NamespacedKey.fromString("minecraft:other/stone_tablet") }
            })
            d.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE
            d.viewRange = 1.5f
            d.persistentDataContainer.set(TABLET_KEY, PersistentDataType.BYTE, 1)
        }
        val hitbox = world.spawn(Location(world, loc.blockX + 0.5, loc.blockY.toDouble(), loc.blockZ + 0.5), Interaction::class.java) { i ->
            i.isPersistent = false
            i.interactionWidth = 1.0f
            i.interactionHeight = 1.6f
            i.isResponsive = true
            i.persistentDataContainer.set(TABLET_KEY, PersistentDataType.BYTE, 1)
        }
        return listOf(display, hitbox)
    }

    fun removeAll() {
        spawned.values.flatten().forEach { it.remove() }
        spawned.clear()
    }

    @EventHandler
    fun onClick(event: PlayerInteractEntityEvent) {
        if (!isTablet(event.rightClicked)) return
        event.isCancelled = true
        if (event.hand != EquipmentSlot.HAND) return
        if (!JinroGameManager.isGameRunning) return

        val player = event.player
        val now = System.currentTimeMillis()
        if (now - (lastUse[player.uniqueId] ?: 0L) < COOLDOWN_MS) return
        lastUse[player.uniqueId] = now

        // datapack と同じ形：[生存確認] のあとに、参加者ごとに「名前 生存／死亡」
        player.sendMessage(Component.text("[生存確認]"))
        JinroGameManager.gamePlayers.values.forEach { gp ->
            player.sendMessage(
                Component.text(gp.name, NamedTextColor.WHITE)
                    .append(Component.text(" "))
                    .append(if (gp.isAlive) Component.text("生存", NamedTextColor.GREEN) else Component.text("死亡", NamedTextColor.RED))
            )
        }
    }
}
