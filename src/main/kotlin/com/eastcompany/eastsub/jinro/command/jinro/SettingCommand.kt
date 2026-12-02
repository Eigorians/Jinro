package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration

class SettingCommand : SubCommand {
    override val name: String = "setting"

    // 実行ロジックを切り出し
    fun execute(sender: org.bukkit.command.CommandSender): Int {
        repeat(11) { sender.sendMessage(Component.text("")) }

        val titleText = Component.text("\uF002\n")
        sender.sendMessage("\n")

        val mapBtn = createClickableMenu("\uF020", "/jinro map", net.kyori.adventure.text.format.TextColor.color(0x8FE3FF))
        val jobBtn = createClickableMenu("\uF004", "/jinroclick job", net.kyori.adventure.text.format.TextColor.color(0x9DF29D))
        val shopBtn = createClickableMenu("\uF005", "/jinroclick shop", net.kyori.adventure.text.format.TextColor.color(0xFFE680))
        val otherBtn = createClickableMenu("\uF006", "/jinroclick other", net.kyori.adventure.text.format.TextColor.color(0xDDDDDD))

        // ボタンの画像（リソースパックの default フォント。font/ui/*.png）
        val questBtn = createClickableMenu("", "/jinroclick quest", net.kyori.adventure.text.format.TextColor.color(0xFFC266), "今のマップで起こすクエストを選びます")
        val packBtn = createClickableMenu("", "/jinro resourcepack", net.kyori.adventure.text.format.TextColor.color(0xE0A8FF), "自分にリソースパックを適用します")
        val space = Component.text(" ")
        val controlRow = Component.text()
            .append(createClickableMenu("", "/jinro recruit", net.kyori.adventure.text.format.TextColor.color(0x7FD8FF), "参加者の募集を始めます"))
            .append(space)
            .append(createClickableMenu("", "/jinro start", net.kyori.adventure.text.format.TextColor.color(0x7CEB7C), "募集中のゲームを開始します"))
            .append(space)
            .append(createClickableMenu("", "/jinro forcestart", net.kyori.adventure.text.format.TextColor.color(0xC9A0FF), "同じワールドのスペクテーター以外の全員を参加させて、すぐ開始します（デバッグ用）"))
            .append(space)
            .append(createClickableMenu("", "/jinro stop", net.kyori.adventure.text.format.TextColor.color(0xFF8A8A), "募集・試合を止めます"))
            .append(space)
            .append(createClickableMenu("", "/jinro book", net.kyori.adventure.text.format.TextColor.color(0xFFE066), "募集・開始・停止などを操作できるGMブックを受け取ります"))
            .build()

        // ボタンは同じ幅なので、横に並べて行を節約する（設定 3つ×2行、操作 4つ×1行）
        fun row(vararg buttons: Component) = Component.join(net.kyori.adventure.text.JoinConfiguration.separator(space), buttons.toList())

        sender.sendMessage(titleText)
        sender.sendMessage(row(mapBtn, jobBtn, shopBtn))
        sender.sendMessage(row(otherBtn, questBtn, packBtn))
        sender.sendMessage(Component.text(""))
        sender.sendMessage(controlRow)
        sender.sendMessage("")
        return 1
    }

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .executes { execute(it.source.sender) } // ここでも呼び出し
    }

    /**
     * ボタン画像（フォントの画像）に色を付けると、白い地の部分がその色になる（黒い文字はそのまま）。
     * 文字が読めるよう、明るめの色にしている。
     */
    private fun createClickableMenu(text: String, command: String, textColor: net.kyori.adventure.text.format.TextColor?, hover: String? = null): Component {
        val c = Component.text(text, textColor).clickEvent(ClickEvent.runCommand(command))
        return if (hover != null) c.hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Component.text(hover))) else c
    }
}