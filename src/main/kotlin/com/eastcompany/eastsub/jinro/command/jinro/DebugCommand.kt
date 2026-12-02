package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroTimeManager
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.command.CommandSender

/**
 * テスト用のコマンド（管理者用）
 * /jinro debug            : 今の状態と使い方を表示
 * /jinro debug on|off     : デバッグモード（勝敗の判定をしない。1人でも試合を続けられる）
 * /jinro debug next       : 次の時間帯へ進める（昼→夜など）
 * /jinro debug time <秒>  : 今の時間帯の残り時間を変える
 */
class DebugCommand : SubCommand {
    override val name: String = "debug"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context -> showHelp(context.source.sender); 1 }
            .then(Commands.literal("on").executes { context -> setMode(context.source.sender, true); 1 })
            .then(Commands.literal("off").executes { context -> setMode(context.source.sender, false); 1 })
            .then(Commands.literal("next").executes { context ->
                val sender = context.source.sender
                if (requireGame(sender)) {
                    JinroTimeManager.setTimeLeft(0)
                    sender.sendMessage(Component.text("次の時間帯へ進めます。", NamedTextColor.GREEN))
                }
                1
            })
            .then(Commands.literal("time").then(Commands.argument("seconds", IntegerArgumentType.integer(0, 3600)).executes { context ->
                val sender = context.source.sender
                if (requireGame(sender)) {
                    val seconds = IntegerArgumentType.getInteger(context, "seconds")
                    JinroTimeManager.setTimeLeft(seconds)
                    sender.sendMessage(Component.text("今の時間帯の残りを${seconds}秒にしました。", NamedTextColor.GREEN))
                }
                1
            }))
    }

    private fun requireGame(sender: CommandSender): Boolean {
        if (JinroGameManager.isGameRunning) return true
        sender.sendMessage(Component.text("試合中だけ使えます。", NamedTextColor.RED))
        return false
    }

    private fun setMode(sender: CommandSender, on: Boolean) {
        JinroGameManager.debugMode = on
        sender.sendMessage(Component.text(
            if (on) "デバッグモード: オン（勝敗の判定をしません。終えるときは /jinro stop）"
            else "デバッグモード: オフ（勝敗の判定をします）",
            if (on) NamedTextColor.YELLOW else NamedTextColor.GREEN))
    }

    private fun showHelp(sender: CommandSender) {
        fun cmd(command: String, text: String) = Component.text("  $command", NamedTextColor.AQUA)
            .clickEvent(ClickEvent.suggestCommand(command))
            .append(Component.text("  $text", NamedTextColor.GRAY))

        val on = JinroGameManager.debugMode
        listOf(
            Component.text("─── デバッグ ───", NamedTextColor.GOLD),
            Component.text("デバッグモード: ", NamedTextColor.WHITE).append(Component.text(if (on) "オン" else "オフ", if (on) NamedTextColor.YELLOW else NamedTextColor.GRAY)),
            cmd("/jinro debug on", "勝敗の判定をしない（1人でも試合を続けられる）"),
            cmd("/jinro debug off", "元に戻す"),
            cmd("/jinro debug next", "次の時間帯へ進める（クエストの夜の罰を試すときなど）"),
            cmd("/jinro debug time ", "今の時間帯の残り秒数を変える"),
            Component.text("1人で試す: /jinro debug on → /jinro forcestart → /jinro quest <ID>", NamedTextColor.YELLOW),
            Component.text("クエスト: ", NamedTextColor.WHITE)
                .append(Component.text("[一覧]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/jinro quest list")))
                .append(Component.text(" "))
                .append(Component.text("[地点]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/jinro quest points")))
                .append(Component.text(" "))
                .append(Component.text("[今のクエストを終える]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/jinro quest stop"))),
        ).forEach { sender.sendMessage(it) }
    }
}
