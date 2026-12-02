package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.item.other.GmBook
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

/**
 * /jinro book            : 自分に GM ブックを渡す
 * /jinro book <player>   : 指定したプレイヤーに GM ブックを渡す（管理者用）
 */
class BookCommand : SubCommand {
    override val name: String = "book"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context ->
                val sender = context.source.sender
                if (sender !is Player) {
                    sender.sendMessage(Component.text("コンソールからは /jinro book <player> を使ってください。", NamedTextColor.RED))
                    return@executes 1
                }
                GmBook.give(sender)
                sender.sendMessage(Component.text("GMブックを受け取りました。", NamedTextColor.GREEN))
                1
            }
            .then(
                Commands.argument("player", ArgumentTypes.players())
                    .executes { context ->
                        val sender = context.source.sender
                        val targets = context.getArgument("player", PlayerSelectorArgumentResolver::class.java)
                            .resolve(context.source)
                        if (targets.isEmpty()) {
                            sender.sendMessage(Component.text("プレイヤーが見つかりません。", NamedTextColor.RED))
                            return@executes 1
                        }
                        targets.forEach {
                            GmBook.give(it)
                            it.sendMessage(Component.text("GMブックを受け取りました。", NamedTextColor.GREEN))
                        }
                        sender.sendMessage(Component.text("${targets.size}人にGMブックを渡しました。", NamedTextColor.GREEN))
                        1
                    }
            )
    }
}
