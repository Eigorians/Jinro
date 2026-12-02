package com.eastcompany.eastsub.jinro.command

import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.game.RoleGuide
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

/**
 * /jinroguide <役職>       : 役職の「職業の仕様の詳細」をチャットに表示する（説明の「▶ 職業の仕様の詳細」のクリック）
 * /jinroguide <役職> full  : 役職の説明をすべて表示する（試合開始時の「▶ クリックで説明を見る」のクリック）
 */
object RoleGuideCommand {
    fun create(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal("jinroguide")
            .then(
                Commands.argument("role", StringArgumentType.word())
                    .suggests { _, builder ->
                        Role.entries.map { it.name }
                            .filter { it.startsWith(builder.remainingLowerCase.uppercase()) }
                            .forEach { builder.suggest(it) }
                        builder.buildFuture()
                    }
                    .executes { context ->
                        val player = context.source.sender as? Player ?: return@executes 0
                        val role = findRole(player, StringArgumentType.getString(context, "role")) ?: return@executes 0
                        RoleGuide.sendCautions(player, role)
                        1
                    }
                    .then(Commands.literal("full").executes { context ->
                        val player = context.source.sender as? Player ?: return@executes 0
                        val role = findRole(player, StringArgumentType.getString(context, "role")) ?: return@executes 0
                        RoleGuide.send(player, role)
                        1
                    })
            )
    }

    private fun findRole(player: Player, name: String): Role? {
        val role = Role.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (role == null) player.sendMessage(Component.text("「$name」という役職はありません。", NamedTextColor.RED))
        return role
    }
}
