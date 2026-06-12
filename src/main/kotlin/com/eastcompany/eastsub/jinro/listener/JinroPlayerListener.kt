package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GameEndChecker
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.JinroInventory
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroTeamManager
import com.eastcompany.eastsub.jinro.manager.JinroTimeManager
import org.bukkit.*
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.*

class JinroPlayerListener : Listener {

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        JinroTimeManager.getBossBar()?.addPlayer(player)
    }

    // 💡 追加: 試合中に特定の役職アイテムを捨てるのをキャンセルする
    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        if (!JinroGameManager.isGameRunning) return

        val itemStack = event.itemDrop.itemStack
        val meta = itemStack.itemMeta ?: return

        // 💡 1行でスッキリ判定できるようになります！
        if (meta.persistentDataContainer.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING)) {
            event.isCancelled = true
        }
    }
    @EventHandler
    fun onPlayerClickInventory(event: InventoryClickEvent) {
        if (!JinroGameManager.isGameRunning) return

        val itemStack = event.currentItem ?: return
        val meta = itemStack.itemMeta ?: return

        // 💡 1行でスッキリ判定できるようになります！
        if (meta.persistentDataContainer.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onPlayerDeath(event: PlayerDeathEvent) {
        if (!JinroGameManager.isGameRunning) return

        val player = event.entity
        val uuid = player.uniqueId
        val gamePlayer = JinroGameManager.gamePlayers[uuid] ?: return

        // --- 魔法少女の蘇生ルート ---
        if (gamePlayer.role == Role.MAGICAL_GIRL && gamePlayer.camp != Camp.KYOJIN &&
            JinroGameManager.currentPhase != JinroPhase.COURT && JinroGameManager.currentPhase != JinroPhase.EXECUTION) {

            gamePlayer.camp = Camp.KYOJIN
            event.isCancelled = true // 蘇生のためここだけキャンセル

            player.inventory.clear()
            player.health = 20.0
            JinroInventory().setRoleItems(gamePlayer, player, Role.MAGICAL_GIRL)

            player.sendMessage("あなたは死亡し魔法少女になった！\n『陣営』人狼に変更")
            val loc = player.location
            loc.world.playSound(loc, Sound.ITEM_TRIDENT_THUNDER, 1.5f, 0.8f)
            loc.world.playSound(loc, Sound.PARTICLE_SOUL_ESCAPE, 1.5f, 1.0f)
            spawnRebornParticles(player)
            return
        }

        // --- 通常の死亡（スペクテーター化）ルート ---
        if (!gamePlayer.isAlive) return
        gamePlayer.isAlive = false
        JinroGameManager.activeSpectators.add(uuid)

        // ❌ event.isCancelled = true を削除！
        // 代わりにインベントリのドロップを防ぐ設定にする
        event.keepInventory = true
        event.drops.clear()
        event.deathMessage(null)

        // お墓の生成
        spawnGraveVisual(player)

        // 💡 解決の鍵: 死亡処理が完了した「次のTick」で安全にスペクテーターにする
        val plugin = Jinro.instance // ※あなたのプラグインのメインクラスのインスタンスを指定してください
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (player.isOnline) {
                player.spigot().respawn()
                player.gameMode = GameMode.SPECTATOR
                JinroTeamManager.joinSpectatorTeam(player)
            }
        }, 1L)

        GameEndChecker(JinroGameManager)
    }

    private fun spawnGraveVisual(player: Player) {
        val loc = getGroundLocation(player.location).apply { pitch = 0f }
        val defaultRotation = Quaternionf(0f, 0f, 0f, 1f)

        val graveKey = NamespacedKey.fromString("werewolf:grave") ?: return
        val ownerKey = NamespacedKey.fromString("werewolf:owner") ?: return
        val graveId = UUID.randomUUID().toString()
        val ownerId = player.uniqueId.toString()

        loc.world.spawn(loc, Interaction::class.java) { ent ->
            ent.interactionWidth = 0.6f
            ent.interactionHeight = 0.6f
            ent.persistentDataContainer.set(graveKey, PersistentDataType.STRING, graveId)
            ent.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerId)
        }

        val stoneLoc = loc.clone().add(0.0, 0.329, 0.0)
        loc.world.spawn(stoneLoc, ItemDisplay::class.java) { ent ->
            ent.setItemStack(ItemStack(Material.DIRT).apply {
                val modelKey = NamespacedKey.fromString("minecraft:other/grave")
                itemMeta = itemMeta.apply { setItemModel(modelKey) }
            })
            ent.transformation = Transformation(
                Vector3f(0f, 0f, 0f),
                defaultRotation,
                Vector3f(0.67f, 0.67f, 0.67f),
                defaultRotation
            )
            ent.persistentDataContainer.set(graveKey, PersistentDataType.STRING, graveId)
            ent.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerId)
        }

        val headLoc = loc.clone().apply {
            y += 0.245
            yaw += -180f
        }
        loc.world.spawn(headLoc, ItemDisplay::class.java) { ent ->
            ent.setItemStack(ItemStack(Material.PLAYER_HEAD).apply {
                itemMeta = (itemMeta as? SkullMeta)?.apply { owningPlayer = player }
            })
            ent.transformation = Transformation(
                Vector3f(0f, 0f, 0f),
                defaultRotation,
                Vector3f(0.33f, 0.33f, 0.33f),
                defaultRotation
            )
            ent.persistentDataContainer.set(graveKey, PersistentDataType.STRING, graveId)
            ent.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerId)
        }
    }

    private fun getGroundLocation(startLoc: Location): Location {
        val world = startLoc.world
        val cloneLoc = startLoc.clone()

        while (cloneLoc.blockY >= world.minHeight) {
            val block = cloneLoc.block
            if (!block.type.isAir && block.type.isSolid) {
                return cloneLoc.add(0.0, 1.0, 0.0)
            }
            cloneLoc.add(0.0, -1.0, 0.0)
        }
        return startLoc
    }

    private fun spawnRebornParticles(player: Player) {
        val world = player.world
        // データパックに記述されていた Cloud Wolf's Grapher の全相対座標（紫の魔女粒子: witch）
        // パーティクルコマンド: particle witch ^X ^Y ^Z 0 0 0 0 1 force @a
        val localCoordinates = listOf(
            Vector(0.000, 0.000, 0.700), Vector(0.286, 0.042, 0.638), Vector(0.521, 0.084, 0.464),
            Vector(0.662, 0.126, 0.209), Vector(0.685, 0.168, -0.080), Vector(0.588, 0.209, -0.351),
            Vector(0.389, 0.250, -0.555), Vector(0.126, 0.291, -0.658), Vector(-0.152, 0.331, -0.643),
            Vector(-0.395, 0.370, -0.516), Vector(-0.562, 0.409, -0.301), Vector(-0.627, 0.447, -0.041),
            Vector(-0.584, 0.485, 0.218), Vector(-0.441, 0.522, 0.439), Vector(-0.219, 0.559, 0.580),
            Vector(0.044, 0.596, 0.619), Vector(0.302, 0.632, 0.553), Vector(0.509, 0.667, 0.392),
            Vector(0.628, 0.702, 0.162), Vector(0.641, 0.737, -0.096), Vector(0.551, 0.771, -0.336),
            Vector(0.373, 0.805, -0.517), Vector(0.133, 0.838, -0.605), Vector(-0.124, 0.871, -0.592),
            Vector(-0.353, 0.903, -0.482), Vector(-0.508, 0.935, -0.293), Vector(-0.573, 0.967, -0.063),
            Vector(-0.543, 0.998, 0.174), Vector(-0.422, 1.029, 0.375), Vector(-0.222, 1.059, 0.508),
            Vector(0.017, 1.089, 0.553), Vector(0.254, 1.119, 0.505), Vector(0.449, 1.148, 0.373),
            Vector(0.567, 1.176, 0.177), Vector(0.593, 1.205, -0.049), Vector(0.526, 1.233, -0.269),
            Vector(0.377, 1.261, -0.441), Vector(0.165, 1.288, -0.534), Vector(-0.071, 1.315, -0.535),
            Vector(-0.287, 1.341, -0.449), Vector(-0.444, 1.368, -0.294), Vector(-0.518, 1.393, -0.098),
            Vector(-0.504, 1.419, 0.111), Vector(-0.404, 1.444, 1.444), Vector(-0.231, 1.469, 0.427),
            Vector(-0.015, 1.493, 0.473), Vector(0.198, 1.517, 0.445), Vector(0.380, 1.541, 0.338),
            Vector(0.499, 1.564, 0.173), Vector(0.537, 1.587, -0.019), Vector(0.492, 1.610, -0.207),
            Vector(0.371, 1.632, -0.359), Vector(0.191, 1.654, -0.450), Vector(-0.014, 1.676, -0.468),
            // snippetのBack部分から追加抽出したらせん後半データ
            Vector(0.320, -0.890, -0.010), Vector(0.311, -0.870, -0.151), Vector(0.238, -0.848, -0.285),
            Vector(1.107, -0.825, -0.381), Vector(-0.062, -0.800, -0.415), Vector(-0.239, -0.774, -0.373),
            Vector(-0.389, -0.747, -0.255), Vector(-0.481, -0.718, -0.077), Vector(-0.490, -0.688, 0.132),
            Vector(-0.409, -0.657, 0.334)
        )
    }

    @EventHandler
    fun onEntityDamage(event: org.bukkit.event.entity.EntityDamageEvent) {
        if (event.entity !is Player) return
        if (JinroGameManager.isGameRunning && (JinroGameManager.currentPhase == JinroPhase.COURT || JinroGameManager.currentPhase == JinroPhase.EXECUTION)) {
            if (event.cause == org.bukkit.event.entity.EntityDamageEvent.DamageCause.CUSTOM) return
            event.damage = 0.0
        }
    }
    @EventHandler
    fun onPlayerSwapHandItems(event: PlayerSwapHandItemsEvent) {
        if (!JinroGameManager.isGameRunning) return
        event.isCancelled = true
    }
}