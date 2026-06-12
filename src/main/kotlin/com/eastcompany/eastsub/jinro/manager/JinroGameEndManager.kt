package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitRunnable
import java.time.Duration

object JinroGameEndManager {

    private val role_view = Key.key("minecraft:role_view")
    private val resultview = Key.key("minecraft:result")

    /**
     * ゲームを正式に終了処理する
     * @param winnerCamp 勝利した陣営。引き分けの場合は null
     */
    fun endGame(winnerCamp: Camp?) {
        val resultChar = winnerCamp?.result ?: "Z"

        val blackScreenTitle = Title.title(Component.text("\uE000").font(role_view), Component.empty())

        // ─── 🎬 演出2: 勝敗結果（リザルトリソース）タイトルの構築 ───
        val resultTimes = Title.Times.times(
            Duration.ofMillis(0),  // 暗転から浮かび上がらせる
            Duration.ofMillis(5000), // 勝利画面をしっかり5秒間見せる
            Duration.ofMillis(1000)  // ゆっくり消えてロビーの景色に戻す
        )

        // 💡 変更点: resultChar（陣営画像）を「メインタイトル」に設定
        val victoryTitle = Title.title(
            Component.text(resultChar).font(resultview),
            Component.empty(),
            resultTimes
        )

        // ─── 🌍 ロビー位置の取得と安全策 ───
        val plugin = Jinro.instance
        val config = plugin.configManager.gameConfig
        val mapData = config.mapData[config.selectedMap]
        val lobbyLocation = mapData?.lobby

        if (lobbyLocation == null) {
            plugin.logger.warning("選択されたマップ [${config.selectedMap}] のロビー座標が設定されていません。")
        }

        // ─── 👥 全プレイヤーへの初期処理（暗転とテレポート） ───
        gamePlayers.values.forEach { gPlayer ->
            val player = gPlayer.player ?: return@forEach
                player.showTitle(blackScreenTitle)

                plugin.server.scheduler.runTaskLater(plugin, Runnable {
                    if (!player.isOnline) return@Runnable
                    if (lobbyLocation != null) {
                        player.teleport(lobbyLocation)
                    } else {
                        player.teleport(player.world.spawnLocation)
                    }
                    player.gameMode = GameMode.SURVIVAL
                    player.health = 20.0
                    player.foodLevel = 20
                    player.activePotionEffects.forEach { effect -> player.removePotionEffect(effect.type) }
                    player.inventory.clear()
                    if (gPlayer.camp == winnerCamp) { // Kotlinでは.equals()より == の方が推奨されます
                        val item = ItemStack(Material.STICK).apply {
                            itemMeta = itemMeta?.apply {
                                val fullModelString = "minecraft:hat/${winnerCamp.hat}"
                                NamespacedKey.fromString(fullModelString)?.let { modelKey ->
                                    this.itemModel = modelKey
                                }
                            }
                        }

                        gPlayer.player?.inventory?.setHelmet(item)
                    }
                }, 20L)
        }

        // ─── ⏱️ 遅延タスク: 暗転が完了したタイミングでリザルト文字を表示 ───
        // 10 ticks = 0.5秒後。暗転文字がしっかり表示されたタイミングで上書きします
        object : BukkitRunnable() {
            override fun run() {
                Bukkit.getOnlinePlayers().forEach { player ->
                    player.showTitle(victoryTitle)
                }
            }
        }.runTaskLater(plugin, 120L)

        // ─── ⚙️ システム側のデータを一括リセット ───
        JinroMatchManager.reset()
        JinroGameManager.reset()

        // プレビューエンティティの全消去
        plugin.toolParticleTask.cancel()
        plugin.toolParticleTask.clearAll()

        // スコアボードの完全クリア
        JinroScoreboardManager.clearBoard()
    }
}