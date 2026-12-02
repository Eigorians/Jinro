package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration

/**
 * /jinro start : 募集中のゲームを開始する（カウントダウン後に開始）
 * 募集は /jinro recruit で行う。
 */
class StartCommand : SubCommand {
    override val name: String = "start"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .executes { context ->
                val sender = context.source.sender

                if (JinroGameManager.isGameRunning) {
                    sender.sendMessage(Component.text("既にゲームは進行中です。", NamedTextColor.RED))
                    return@executes 1
                }

                if (!JinroMatchManager.isRecruiting) {
                    sender.sendMessage(
                        Component.text("募集が始まっていません。先に募集してください。 ", NamedTextColor.RED)
                            .append(Component.text("[ 募集する ]", NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true)
                                .clickEvent(ClickEvent.runCommand("/jinro recruit")))
                    )
                    return@executes 1
                }

                if (JinroMatchManager.participants.isEmpty()) {
                    sender.sendMessage(Component.text("参加者が0人のため、開始できません。", NamedTextColor.RED))
                    return@executes 1
                }

                // カウントダウン開始（0秒になると自動で JinroGameManager.startGame へ）
                JinroMatchManager.startCountdown()
                1
            }
    }
}
