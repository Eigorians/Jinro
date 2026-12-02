package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.GameMode

class StopCommand : SubCommand {
    override val name = "stop"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .executes { context ->
                val source = context.source

                // 💡 募集中（カウントダウン含む）か、本番ゲーム中であれば検知
                if (JinroMatchManager.isRecruiting || JinroGameManager.isGameRunning) {


                    // 頭に乗せたネームタグを先に外す（乗せたままだと別ワールドのロビーへテレポートできない）
                    com.eastcompany.eastsub.jinro.manager.utils.NameTagManager.stop()

                    val config = Jinro.instance.configManager.gameConfig
                    val mapData = config.mapData[config.selectedMap]
                    val lobbyLocation = mapData?.lobby
                    gamePlayers.values.forEach { gPlayer ->
                        val player = gPlayer.player ?: return@forEach
                        lobbyLocation?.let { player.teleport(it) }
                        player.gameMode = GameMode.SURVIVAL
                        player.health = 20.0
                        player.foodLevel = 20
                        player.activePotionEffects.forEach { effect -> player.removePotionEffect(effect.type) }
                        player.inventory.clear()
                    }
                    // インベントリを空にした後で、GM にブックを配り直す
                    com.eastcompany.eastsub.jinro.item.other.GmBook.giveToGm(JinroMatchManager.hostUniqueId)

                    // 両方のマネージャーを安全に停止・リセット
                    JinroMatchManager.reset() // 15秒カウントダウンタスクやボスバーもここで自動消滅
                    JinroGameManager.reset()  // 稼働中の本番プレイヤーデータ等を初期化

                    // 全員に強制終了をアナウンス
                    Bukkit.broadcast(
                        Component.text("人狼ゲーム（または参加募集）が管理者によって強制終了されました。", NamedTextColor.RED)
                    )
                } else {
                    // 何も動いていない時
                    source.sender.sendMessage(
                        Component.text("現在、開始されているゲームや募集はありません。", NamedTextColor.GRAY)
                    )
                }

                // スコアボードのクリア
                JinroScoreboardManager.clearBoard()
                1
            }
    }
}