package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit

class ChangeSettingCommand : SubCommand {
    override val name: String = "change"

    private val plugin: Jinro get() = Jinro.instance

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        // メインのリテラル "change"
        val changeBase = Commands.literal(name)

        // 1. 既存の数値増減用ツリー: /jinroclick change [key] [action]
        val valueChangeTree = Commands.argument("key", StringArgumentType.word())
            .then(Commands.argument("action", StringArgumentType.word())
                .executes { context ->
                    val key = StringArgumentType.getString(context, "key")
                    val action = StringArgumentType.getString(context, "action")
                    val manager = plugin.configManager
                    val config = manager.gameConfig

                    when (key) {
                        "firstdaytime" -> {
                            if (action == "up") config.firstDayTime += 10
                            if (action == "down" && config.firstDayTime > 10) config.firstDayTime -= 10
                        }
                        "daytime" -> {
                            if (action == "up") config.dayTime += 10
                            if (action == "down" && config.dayTime > 10) config.dayTime -= 10
                        }
                        "nighttime" -> {
                            if (action == "up") config.nightTime += 10
                            if (action == "down" && config.nightTime > 10) config.nightTime -= 10
                        }
                        "werewolf" -> {
                            // 「なし（0）」と「1/3（-1）」の2択を切り替える
                            config.fixedWerewolfCount = if (config.fixedWerewolfCount == -1) 0 else -1
                        }
                        // ✨ 追加: 一人当たりのエメラルド個数の増減処理
                        "emerald" -> {
                            if (action == "up") config.emeraldCount += 1
                            if (action == "down" && config.emeraldCount > 0) config.emeraldCount -= 1
                        }
                    }

                    manager.save()
                    val label = when (key) {
                        "firstdaytime" -> "初日の昼時間"
                        "daytime" -> "昼時間"
                        "nighttime" -> "夜時間"
                        "werewolf" -> "人狼の人数固定"
                        "emerald" -> "エメラルドの個数"
                        else -> "設定"
                    }
                    com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(context.source.sender, label)
                    refreshUI(context.source)
                    1
                }
            )

        // 2. マップ切り替え(ローテーション): /jinroclick change mapcycle
        val mapCycleTree = Commands.literal("mapcycle")
            .executes { context ->
                val manager = plugin.configManager
                val config = manager.gameConfig
                val maps = config.mapList

                if (maps.isNotEmpty()) {
                    val currentIndex = maps.indexOf(config.selectedMap)
                    val nextIndex = (currentIndex + 1) % maps.size
                    config.selectedMap = maps[nextIndex]

                    manager.save()
                    com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(context.source.sender, "マップ")
                }
                refreshUI(context.source)
                1
            }

        // 3. マップ新規作成: /jinroclick change mapcreate [マップ名]
        val mapCreateTree = Commands.literal("mapcreate")
            .then(Commands.argument("mapName", StringArgumentType.word())
                .executes { context ->
                    val mapName = StringArgumentType.getString(context, "mapName")
                    val manager = plugin.configManager
                    val config = manager.gameConfig
                    val currentList = config.mapList.toMutableList()

                    if (currentList.contains(mapName)) {
                        context.source.sender.sendMessage(Component.text("そのマップ名は既に存在します。", NamedTextColor.RED))
                        return@executes 1
                    }

                    currentList.add(mapName)
                    config.mapList = currentList
                    config.selectedMap = mapName

                    manager.save()
                    com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(context.source.sender, "マップ一覧")
                    refreshUI(context.source)
                    context.source.sender.sendMessage(Component.text("マップ「${mapName}」を作成しました。", NamedTextColor.GREEN))
                    1
                }
            )

        // 4. マップ削除: /jinroclick change mapdelete [マップ名]
        val mapDeleteTree = Commands.literal("mapdelete")
            .then(Commands.argument("mapName", StringArgumentType.word())
                .executes { context ->
                    val mapName = StringArgumentType.getString(context, "mapName")
                    val manager = plugin.configManager
                    val config = manager.gameConfig
                    val currentList = config.mapList.toMutableList()

                    if (!currentList.contains(mapName)) {
                        context.source.sender.sendMessage(Component.text("指定されたマップが存在しません。", NamedTextColor.RED))
                        return@executes 1
                    }

                    if (currentList.size <= 1) {
                        context.source.sender.sendMessage(Component.text("これ以上マップを削除できません（最低1つのマップが必要です）。", NamedTextColor.RED))
                        return@executes 1
                    }

                    currentList.remove(mapName)
                    config.mapList = currentList

                    if (config.selectedMap == mapName) {
                        config.selectedMap = currentList.first()
                    }

                    manager.save()
                    com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(context.source.sender, "マップ一覧")
                    refreshUI(context.source)
                    context.source.sender.sendMessage(Component.text("マップ「${mapName}」を削除しました。", NamedTextColor.YELLOW))
                    1
                }
            )

        return changeBase
            .then(valueChangeTree)
            .then(mapCycleTree)
            .then(mapCreateTree)
            .then(mapDeleteTree)
    }

    private fun refreshUI(source: CommandSourceStack) {
        val server = Bukkit.getServer()
        server.dispatchCommand(source.sender, "jinroclick other")
    }
}