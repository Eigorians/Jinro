package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.eastcompany.eastsub.jinro.config.MagicalGirlConfig
import com.eastcompany.eastsub.jinro.config.PonkotsuConfig
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.DisplayManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.Bukkit

class JobChangeCommand : SubCommand {
    override val name: String = "jobchange"
    private val plugin: Jinro get() = Jinro.instance

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .then(Commands.argument("roleEnum", StringArgumentType.word())
                .then(Commands.argument("action", StringArgumentType.word())
                    .then(Commands.argument("valueData", StringArgumentType.word())
                        .executes { context ->
                            val roleEnumStr = StringArgumentType.getString(context, "roleEnum")
                            val action = StringArgumentType.getString(context, "action")
                            val valueData = StringArgumentType.getString(context, "valueData")

                            val role = runCatching { Role.valueOf(roleEnumStr) }.getOrNull() ?: return@executes 1
                            val roleConfigManager = plugin.roleConfigManager

                            when (action) {
                                "count" -> {
                                    val manager = plugin.configManager
                                    val config = manager.gameConfig
                                    val currentMap = config.registeredRoles.toMutableMap()
                                    val currentCount = currentMap[role] ?: 0

                                    if (valueData == "up") {
                                        currentMap[role] = currentCount + 1
                                    } else if (valueData == "down") {
                                        val nextCount = currentCount - 1
                                        if (nextCount > 0) currentMap[role] = nextCount else currentMap.remove(role)
                                    }
                                    config.registeredRoles = currentMap
                                    manager.save()

                                    if (JinroGameManager.isGameRunning || JinroMatchManager.isRecruiting) {
                                        JinroScoreboardManager.displayRecruitBoard()
                                    }
                                }

                                // 1. 通常の数値（1ずつアップ）
                                "config_int_up" -> {
                                    val lastUnderScore = valueData.lastIndexOf('_')
                                    val path = valueData.substring(0, lastUnderScore)
                                    val currentVal = valueData.substring(lastUnderScore + 1).toIntOrNull() ?: 0
                                    roleConfigManager.updateAndSave(path, currentVal + 1)
                                }

                                // 2. 通常の数値（1ずつダウン）
                                "config_int_down" -> {
                                    val lastUnderScore = valueData.lastIndexOf('_')
                                    val path = valueData.substring(0, lastUnderScore)
                                    val currentVal = valueData.substring(lastUnderScore + 1).toIntOrNull() ?: 0

                                    // 💡 「日数」という文字列がパスに含まれている場合は、1未満（0日）にさせないストッパー
                                    if (path.contains("days")) {
                                        if (currentVal > 1) {
                                            roleConfigManager.updateAndSave(path, currentVal - 1)
                                        }
                                    } else {
                                        // 回数などは0まで下げられる（0で無限になる）
                                        if (currentVal > 0) {
                                            roleConfigManager.updateAndSave(path, currentVal - 1)
                                        }
                                    }
                                }

                                // 💡 3. 秒用の数値（10ずつアップ）
                                "config_int_up_10" -> {
                                    val lastUnderScore = valueData.lastIndexOf('_')
                                    val path = valueData.substring(0, lastUnderScore)
                                    val currentVal = valueData.substring(lastUnderScore + 1).toIntOrNull() ?: 0
                                    roleConfigManager.updateAndSave(path, currentVal + 10)
                                }

                                // 💡 4. 秒用の数値（10ずつダウン）
                                "config_int_down_10" -> {
                                    val lastUnderScore = valueData.lastIndexOf('_')
                                    val path = valueData.substring(0, lastUnderScore)
                                    val currentVal = valueData.substring(lastUnderScore + 1).toIntOrNull() ?: 0
                                    if (currentVal >= 10) { // マイナスにならないようにストッパー
                                        roleConfigManager.updateAndSave(path, currentVal - 10)
                                    }
                                }

                                "config_bool" -> {
                                    val lastUnderScore = valueData.lastIndexOf('_')
                                    val path = valueData.substring(0, lastUnderScore)
                                    val currentVal = valueData.substring(lastUnderScore + 1).toBoolean()
                                    roleConfigManager.updateAndSave(path, !currentVal)
                                }

                                "ponkotsu_toggle" -> {
                                    val targetRole = runCatching { Role.valueOf(valueData) }.getOrNull()
                                    val ponkotsuConfig = Role.PONKOTSU.config as? PonkotsuConfig

                                    if (targetRole != null && ponkotsuConfig != null) {
                                        val currentList = ponkotsuConfig.selectableRoles.toMutableList()

                                        if (currentList.contains(targetRole)) {
                                            currentList.remove(targetRole) // 既に含まれていれば除外
                                        } else {
                                            currentList.add(targetRole)    // 含まれていなければ追加
                                        }

                                        // Enumのリストを文字列のリストに変換してYAMLへ保存
                                        val stringList = currentList.map { it.name }
                                        roleConfigManager.updateAndSaveList("ponkotsu.selectable_roles", stringList)
                                    }
                                }
                                // JobChangeCommand の when (action) 内に追記

                                "magical_toggle" -> {
                                    val targetRole = runCatching { Role.valueOf(valueData) }.getOrNull()
                                    val magicalConfig = Role.MAGICAL_GIRL.config as? MagicalGirlConfig

                                    if (targetRole != null && magicalConfig != null) {
                                        val currentList = magicalConfig.selectableRoles.toMutableList()

                                        if (currentList.contains(targetRole)) {
                                            currentList.remove(targetRole)
                                        } else {
                                            currentList.add(targetRole)
                                        }

                                        // 文字列リストに変換してYAMLへ上書き保存
                                        val stringList = currentList.map { it.name }
                                        roleConfigManager.updateAndSaveList("magical_girl.selectable_roles", stringList)
                                    }
                                }
                            }
                            DisplayManager.refreshSettingsDisplay()
                            // 役職の人数の変更は知らせない（サイドバーで見えるため）
                            if (action != "count") {
                                com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(context.source.sender, "${role.roleName}の設定")
                            }

                            val server = Bukkit.getServer()
                            server.dispatchCommand(context.source.sender, "jinroclick jobselect ${role.name}")
                            1
                        }
                    )
                )
            )
    }
}