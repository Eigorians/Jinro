package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor

object JinroClickCommand {

    // 新しく作った3つの役職関連コマンドをリストに追加
    private val subCommands = listOf<SubCommand>(
        OtherSettingCommand(),
        ChangeSettingCommand(),
        JobSettingCommand(),   // 追加
        JobSelectCommand(),    // 追加
        JobChangeCommand(),    // 追加
        JobPresetCommand(),    // /jinroclick jobpreset <人数>
        ShopSettingCommand(), // ⚠️追加: /jinroclick shop
        ShopChangeCommand(),
        MapCycleCommand(),
        MapChangeClickCommand(), // ⚠️ 追加：/jinroclick mapchange
        MapToolClickCommand(),
        SelectClickCommand(),  // /jinroclick select [status]
        LaunchClickCommand(),
        QuestSettingCommand()   // /jinroclick quest
    )

    fun create(): LiteralArgumentBuilder<CommandSourceStack> {
        val mainCommand = Commands.literal("jinroclick")
            .executes { context ->
                context.source.sender.sendMessage(
                    Component.text("内部エラー: 有効な項目が選択されていません。", NamedTextColor.RED)
                )
                1
            }

        // 参加者が押すボタン（参加・観戦の選択、主催者の開始）以外は管理者だけ。
        // 設定の変更やマップツールを誰でも使えないようにする
        val forEveryone = setOf("select", "launch")
        for (sub in subCommands) {
            val node = sub.register()
            if (sub.name !in forEveryone) node.requires { it.sender.hasPermission("jinro.admin") }
            mainCommand.then(node)
        }

        return mainCommand
    }
}