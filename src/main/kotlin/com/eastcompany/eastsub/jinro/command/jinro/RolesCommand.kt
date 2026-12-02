package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration

/**
 * /jinro roles : 試合中の全員の「今の」役職・陣営・生死を一覧表示する（管理者用）
 * 役職を奪われた・陣営が変わった・死亡したなど、試合中の変化も反映される。
 */
class RolesCommand : SubCommand {
    override val name = "roles"

    private val sidebarFont = Key.key("minecraft:role_sidebar")

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context ->
                val sender = context.source.sender

                if (!JinroGameManager.isGameRunning || JinroGameManager.gamePlayers.isEmpty()) {
                    sender.sendMessage(Component.text("試合中ではありません。", NamedTextColor.RED))
                    return@executes 1
                }

                val players = JinroGameManager.gamePlayers.values
                    // 生存者を先に、役職の定義順に並べる
                    .sortedWith(compareBy<GamePlayer>({ !it.isAlive }, { it.role.ordinal }, { it.name.lowercase() }))

                val alive = players.count { it.isAlive }
                sender.sendMessage(
                    Component.text("=== 役職一覧 ", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true)
                        .append(Component.text("生存 $alive / ${players.size}人", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                        .append(Component.text(" ===", NamedTextColor.GOLD))
                )
                players.forEach { sender.sendMessage(line(it)) }
                1
            }
    }

    private fun line(gp: GamePlayer): Component {
        val nameColor = if (gp.isAlive) NamedTextColor.WHITE else NamedTextColor.DARK_GRAY
        val line = Component.text()
            .append(Component.text(if (gp.isAlive) "● " else "✕ ", if (gp.isAlive) NamedTextColor.GREEN else NamedTextColor.RED))
            .append(Component.text(gp.role.character).font(sidebarFont))
            .append(Component.text(" ${gp.name}", nameColor))
            .append(Component.text("  ${gp.role.roleName}", NamedTextColor.YELLOW))

        // 本人に見えている役職が違う場合（ポンコツ・魔法少女など）
        if (gp.jinin != gp.role) {
            line.append(Component.text(" (本人には${gp.jinin.roleName})", NamedTextColor.GRAY))
        }

        // 陣営が役職の本来の陣営と違う場合は強調する
        val campColor = if (gp.camp != gp.role.camp) NamedTextColor.LIGHT_PURPLE else NamedTextColor.AQUA
        line.append(Component.text("  [${gp.camp.campName}]", campColor))

        val tags = buildList {
            if (gp.isLovers) add("恋人")
            if (gp.isHaitoku) add("背徳者")
            if (gp.player == null) add("オフライン")
        }
        if (tags.isNotEmpty()) {
            line.append(Component.text("  " + tags.joinToString(" ") { "<$it>" }, NamedTextColor.RED))
        }
        return line.build()
    }
}
