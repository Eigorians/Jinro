package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.Jinro
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor

class ShowJobCommand : SubCommand {
    override val name = "showjob"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            // 試合中に参加者が全員の役職を見られないよう、管理者だけに限定する
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context ->
                val sender = context.source.sender
                val logManager = Jinro.instance.logManager

                // ログを取得して送信
                val report = logManager.getStatusReport()
                sender.sendMessage(report)

                1 // 成功
            }
    }
}