package com.eastcompany.eastsub.jinro.game.gimmick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroTimeManager
import net.kyori.adventure.text.Component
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
 * マップギミック「緊急裁判の呼び鈴」（datapack の skill/saibankan/trial_button と同じ）。
 * ・登録した場所に鈴のモデルとクリック範囲を出す
 * ・裁判官の後任だけが、裁判官が死んでいるときに 1 度だけ鳴らして緊急裁判を招集できる
 * ・クエスト中は招集できない
 * ・3 マス以内で見ると、後任にはアクションバーで状態を出す
 */
object TrialButton : Listener {
    private val plugin: Jinro get() = Jinro.instance
    private val BUTTON_KEY by lazy { NamespacedKey(plugin, "trial_button") }
    private const val LOOK_DISTANCE = 3

    /** 試合中にもう鳴らした後任 */
    private val used = HashSet<UUID>()
    private val spawned = LinkedHashMap<String, List<Entity>>()

    init {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            sync()
            if (!JinroGameManager.isGameRunning) { used.clear(); return@Runnable }
            for (gp in JinroGameManager.gamePlayers.values) {
                if (!gp.isSaiban || !gp.isAlive) continue
                val player = gp.player ?: continue
                val target = player.getTargetEntity(LOOK_DISTANCE) ?: continue
                if (!isButton(target)) continue
                player.sendActionBar(Component.text(blockReason(gp.uuid) ?: "緊急裁判を招集する (右クリック)"))
            }
        }, 20L, 10L)
    }

    fun isButton(e: Entity) = e.persistentDataContainer.has(BUTTON_KEY, PersistentDataType.BYTE)

    /** 鳴らせない理由（鳴らせるなら null） */
    private fun blockReason(uuid: UUID): String? = when {
        uuid in used -> "あなたは既に緊急裁判を招集している"
        JinroGameManager.gamePlayers.values.any { it.isAlive && it.role == Role.SAIBAN } -> "今は緊急裁判を招集できない"
        com.eastcompany.eastsub.jinro.game.quest.QuestManager.current != null -> "今は緊急裁判を招集できない"
        else -> null
    }

    @EventHandler
    fun onClick(event: PlayerInteractEntityEvent) {
        if (!isButton(event.rightClicked)) return
        event.isCancelled = true
        if (event.hand != EquipmentSlot.HAND || !JinroGameManager.isGameRunning) return
        val gp = JinroGameManager.gamePlayers[event.player.uniqueId] ?: return
        if (!gp.isSaiban || !gp.isAlive) return
        if (blockReason(gp.uuid) != null) return
        if (!JinroTimeManager.startEmergencyCourt("裁判官(後任)")) return
        used += gp.uuid
        plugin.logManager.addSkillUsage(gp.name, "緊急裁判", Role.SAIBAN, "緊急裁判")
    }

    // ─── モデルを出す（石版と同じ仕組み） ───

    private fun key(l: Location) = "${l.world?.name}:${l.blockX}:${l.blockY}:${l.blockZ}"

    private fun current(): List<Location> {
        val config = plugin.configManager.gameConfig
        return config.mapData[config.selectedMap]?.trialButtons.orEmpty()
    }

    private fun sync() {
        val want = current().associateBy { key(it) }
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
        val display = world.spawn(Location(world, loc.blockX + 0.5, loc.blockY + 0.5, loc.blockZ + 0.5, loc.yaw, 0f), ItemDisplay::class.java) { d ->
            d.isPersistent = false
            d.setItemStack(ItemStack(Material.DIRT).apply {
                editMeta { it.itemModel = NamespacedKey.fromString("minecraft:other/trial_button") }
            })
            d.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.NONE
            d.viewRange = 1.5f
            d.persistentDataContainer.set(BUTTON_KEY, PersistentDataType.BYTE, 1)
        }
        val hitbox = world.spawn(Location(world, loc.blockX + 0.5, loc.blockY + 0.25, loc.blockZ + 0.5), Interaction::class.java) { i ->
            i.isPersistent = false
            i.interactionWidth = 0.6f
            i.interactionHeight = 0.6f
            i.isResponsive = true
            i.persistentDataContainer.set(BUTTON_KEY, PersistentDataType.BYTE, 1)
        }
        return listOf(display, hitbox)
    }

    fun removeAll() {
        spawned.values.flatten().forEach { it.remove() }
        spawned.clear()
    }
}
