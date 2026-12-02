package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

/**
 * /jinro forcestart : デバッグ用。オンラインの全員を強制参加させ、カウントダウンなしで即座に開始する（管理者用）
 */
class ForceStartCommand : SubCommand {
    override val name: String = "forcestart"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context ->
                val sender = context.source.sender
                if (JinroGameManager.isGameRunning) {
                    sender.sendMessage(Component.text("既にゲームは進行中です。/jinro stop で止めてから実行してください。", NamedTextColor.RED))
                    return@executes 1
                }
                JinroMatchManager.forceStart((sender as? Player)?.uniqueId, sender)
                1
            }
    }
}
