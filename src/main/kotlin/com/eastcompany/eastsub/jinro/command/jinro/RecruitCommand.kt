package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.DisplayManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/**
 * /jinro recruit : 参加者の募集を始める（開始は /jinro start）
 */
class RecruitCommand : SubCommand {
    override val name: String = "recruit"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .executes { context ->
                val sender = context.source.sender
                if (sender !is Player) {
                    sender.sendMessage(Component.text("このコマンドはプレイヤーのみ実行できます。", NamedTextColor.RED))
                    return@executes 1
                }
                if (JinroGameManager.isGameRunning) {
                    sender.sendMessage(Component.text("既にゲームは進行中です。", NamedTextColor.RED))
                    return@executes 1
                }
                if (JinroMatchManager.isRecruiting) {
                    sender.sendMessage(
                        Component.text("既に募集中です。 ", NamedTextColor.RED)
                            .append(Component.text("[ ▶ 開始 ]", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                                .clickEvent(ClickEvent.runCommand("/jinro start")))
                    )
                    return@executes 1
                }

                // 募集フェーズの初期化
                JinroMatchManager.reset()
                JinroMatchManager.isRecruiting = true
                JinroMatchManager.hostUniqueId = sender.uniqueId

                // サイドバーに設定されている役職と人数を一括表示
                JinroScoreboardManager.displayRecruitBoard()

                DisplayManager.refreshStatusDisplay()
                DisplayManager.refreshSettingsDisplay()

                if (Jinro.instance.debug) {
                    for (onlinePlayer in Bukkit.getOnlinePlayers()) {
                        onlinePlayer.performCommand("jinroclick select participant")
                    }
                }

                // 全員へ送る募集チャットUI
                val announcements = Component.text("  ゲームの準備をして参加してください:\n\n    ")
                    .append(Component.text("\n\n    あなたの状態を選択してください:\n\n    "))
                    .append(Component.text("[ 🟢 参加 ]", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                        .clickEvent(ClickEvent.runCommand("/jinroclick select participant")))
                    .append(Component.text("    "))
                    .append(Component.text("[ 🟡 観戦 ]", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true)
                        .clickEvent(ClickEvent.runCommand("/jinroclick select spectator")))
                    .append(Component.text("    "))
                    .append(Component.text("[ ❌ 不参加 ]", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, true)
                        .clickEvent(ClickEvent.runCommand("/jinroclick select none")))

                for (onlinePlayer in Bukkit.getOnlinePlayers()) {
                    onlinePlayer.sendMessage(announcements)
                }

                // 主催者には開始ボタンも出す
                sender.sendMessage(
                    Component.text("募集を開始しました。準備ができたら ", NamedTextColor.GRAY)
                        .append(Component.text("[ ▶ 開始 ]", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                            .clickEvent(ClickEvent.runCommand("/jinro start")))
                )
                1
            }
    }
}
