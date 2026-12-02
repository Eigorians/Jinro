package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.eastcompany.eastsub.jinro.config.*
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration

class JobSelectCommand : SubCommand {
    override val name: String = "jobselect"
    private val plugin: Jinro get() = Jinro.instance
    private val sidebarFont = Key.key("minecraft:role_sidebar")

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .then(Commands.argument("roleEnum", StringArgumentType.word())
                .executes { context ->
                    val sender = context.source.sender
                    val roleEnumStr = StringArgumentType.getString(context, "roleEnum")

                    val role = runCatching { Role.valueOf(roleEnumStr) }.getOrNull()
                    if (role == null) {
                        sender.sendMessage(Component.text("不正な役職名です。", NamedTextColor.RED))
                        return@executes 1
                    }

                    val gameConfig = plugin.configManager.gameConfig
                    val currentCount = gameConfig.registeredRoles[role] ?: 0

                    repeat(15) { sender.sendMessage(Component.text("")) }

                    sender.sendMessage(Component.text("\uF004", NamedTextColor.GRAY))
                    sender.sendMessage(Component.text(role.role_sidebar, NamedTextColor.WHITE).font(sidebarFont))

                    sender.sendMessage(Component.text("\uF010", NamedTextColor.WHITE))

                    val countCanDown = currentCount > 0
                    var countDownBtn = Component.text("<", if (countCanDown) NamedTextColor.GREEN else NamedTextColor.GRAY)
                        .decoration(TextDecoration.BOLD, true)

                    if (countCanDown) {
                        countDownBtn = countDownBtn.clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} count down"))
                    }

                    val changeLine = Component.text("  最大人数 ")
                        .append(countDownBtn)
                        .append(Component.text(" ${currentCount}人 ", NamedTextColor.WHITE))
                        .append(Component.text(">", NamedTextColor.GREEN).decoration(TextDecoration.BOLD, true)
                            .clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} count up")))
                    sender.sendMessage(changeLine)

                    sender.sendMessage(Component.text("\uF011", NamedTextColor.WHITE))

                    // 2. 各役職ごとの詳細なConfig内容をUIに動的追加（RoleConfigManagerのロードパスと完全一致化）
                    when (val roleConfig = role.config) {
                        is JinroConfig -> {
                            sendIntConfigLine(sender, role, "切り裂き回復日数", "werewolf.slash.cooldown_days", roleConfig.slashDays, "日")
                            sendIntConfigLine(sender, role, "切り裂き回数", "werewolf.slash.max_uses", roleConfig.slashMax, "回")
                            sendIntConfigLine(sender, role, "咆哮回復時間", "werewolf.roar.cooldown_seconds", roleConfig.roarSeconds, "秒")
                            sendIntConfigLine(sender, role, "咆哮最大回数", "werewolf.roar.max_uses", roleConfig.roarMax, "回")
                        }
                        is AssassinConfig -> {
                            sendIntConfigLine(sender, role, "切り裂き回復日数", "assassin.slash.cooldown_days", roleConfig.slashDays, "日")
                            sendIntConfigLine(sender, role, "切り裂き回数", "assassin.slash.max_uses", roleConfig.slashMax, "回")
                        }
                        is ShufflerConfig -> {
                            // 💡 ConfigManager側が "shuffler.slash.cooldown_days" なのでUI側も半角スペースを抜いた "日" に合わせる
                            sendIntConfigLine(sender, role, "切り裂き回復日数", "shuffler.slash.cooldown_days", roleConfig.slashDays, "日")
                            sendIntConfigLine(sender, role, "切り裂き回数", "shuffler.slash.max_uses", roleConfig.slashMax, "回")
                            sendIntConfigLine(sender, role, "シャッフル時間", "shuffler.shuffle.cooldown_seconds", roleConfig.shuffleSeconds, "秒")
                            sendIntConfigLine(sender, role, "シャッフル回数", "shuffler.shuffle.max_uses", roleConfig.shuffleMax, "回")
                        }
                        is TrapperConfig -> {
                            sendIntConfigLine(sender, role, "落とし穴秒数", "trapper.pitfall.cooldown_seconds", roleConfig.pitfallSeconds, "秒")
                            sendIntConfigLine(sender, role, "落とし穴回数", "trapper.pitfall.max_uses", roleConfig.pitfallMax, "回")
                            sendIntConfigLine(sender, role, "同時設置数", "trapper.pitfall.max_simultaneous", roleConfig.maxSimultaneous, "個")
                        }
                        is UranaiConfig -> {
                            sendIntConfigLine(sender, role, "復旧日数", "seer.divination.cooldown_days", roleConfig.cooldownDays, "日")
                            sendIntConfigLine(sender, role, "最大回数", "seer.divination.max_uses", roleConfig.maxUses, "回")
                        }
                        is ReinouConfig -> {
                            sendIntConfigLine(sender, role, "回復日数", "medium.necromancy.cooldown_days", roleConfig.cooldownDays, "日")
                            sendIntConfigLine(sender, role, "最大回数", "medium.necromancy.max_uses", roleConfig.maxUses, "回")
                        }
                        is ShamanConfig -> {
                            sendIntConfigLine(sender, role, "回復日数", "shaman.necromancy.cooldown_days", roleConfig.cooldownDays, "日")
                            sendIntConfigLine(sender, role, "最大回数", "shaman.necromancy.max_uses", roleConfig.maxUses, "回")
                        }
                        is KishiConfig -> {
                            // 💡 単位表記は「秒」に合わせつつ、ConfigManagerのロード定義通り "knight.protection.cooldown_seconds" に完全統合
                            sendIntConfigLine(sender, role, "回復日数", "knight.protection.cooldown_days", roleConfig.cooldownDays, "日")
                            sendIntConfigLine(sender, role, "最大回数", "knight.protection.max_uses", roleConfig.maxUses, "回")
                        }
                        is MerosConfig -> {
                            sendIntConfigLine(sender, role, "停止許容時間", "meros.run.stop_seconds", roleConfig.stopSeconds, "秒")
                            sendIntConfigLine(sender, role, "報酬までの時間", "meros.run.reward_minutes", roleConfig.rewardMinutes, "分")
                        }
                        is com.eastcompany.eastsub.jinro.config.OjousamaConfig -> {
                            sendIntConfigLine(sender, role, "回復日数", "ojousama.order.cooldown_days", roleConfig.cooldownDays, "日")
                            sendIntConfigLine(sender, role, "最大回数", "ojousama.order.max_uses", roleConfig.maxUses, "回")
                        }
                        is SoujiyaConfig -> {
                            sendIntConfigLine(sender, role, "回復日数", "cleaner.cleanup.cooldown_days", roleConfig.cooldownDays, "日")
                            sendIntConfigLine(sender, role, "最大回数", "cleaner.cleanup.max_uses", roleConfig.maxUses, "回")
                        }
                        is PonkotsuConfig -> {
                            sendBoolConfigLine(sender, role, "人狼役職抜き", "ponkotsu.is_werewolf_role", roleConfig.isWerewolfRole)

                            sender.sendMessage(Component.text("\n  [選択可能な役職一覧]", NamedTextColor.YELLOW))

                            val allSelectable = Role.entries.filter { it != Role.MURABITO && it != Role.PONKOTSU && it != Role.MAGICAL_GIRL }
                            var rowComponent = Component.text("  ")
                            var countInRow = 0

                            allSelectable.forEach { targetRole ->
                                val isSelected = roleConfig.selectableRoles.contains(targetRole)
                                val effectColor = if (isSelected) null else NamedTextColor.GRAY

                                val item = Component.text()
                                    .append(Component.text(targetRole.character).font(sidebarFont).color(effectColor))
                                    .clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} ponkotsu_toggle ${targetRole.name}"))
                                    .build()

                                rowComponent = rowComponent.append(item)
                                countInRow++

                                if (countInRow == 5) {
                                    sender.sendMessage(rowComponent)
                                    rowComponent = Component.text("  ")
                                    countInRow = 0
                                }
                            }
                            if (countInRow > 0) {
                                sender.sendMessage(rowComponent)
                            }
                        }
                        is SaibanConfig -> {
                            sendIntConfigLine(sender, role, "裁判時間", "judge.trial.duration_seconds", roleConfig.durationSeconds, "秒")
                            sendBoolConfigLine(sender, role, "吊りスキップ", "judge.trial.skip_hanging", roleConfig.skipHanging)
                            sendBoolConfigLine(sender, role, "裁判後墓消滅", "judge.trial.vanish_grave_after_trial", roleConfig.vanishGraveAfterTrial)
                        }
                        is MagicalGirlConfig -> {
                            sendBoolConfigLine(sender, role, "ダミー役職", "magical_girl.is_dummy_role", roleConfig.isDummyRole)

                            sender.sendMessage(Component.text("\n  [対象の村人陣営役職一覧]", NamedTextColor.YELLOW))

                            val villagerSelectable = Role.entries.filter {
                                it.camp == Camp.VILLAGER && it != Role.MURABITO && it != Role.MAGICAL_GIRL && it != Role.PONKOTSU
                            }
                            var rowComponent = Component.text("  ")
                            var countInRow = 0

                            villagerSelectable.forEach { targetRole ->
                                val isSelected = roleConfig.selectableRoles.contains(targetRole)
                                val effectColor = if (isSelected) null else NamedTextColor.GRAY

                                val item = Component.text()
                                    .append(Component.text(targetRole.character).font(sidebarFont).color(effectColor))
                                    .clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} magical_toggle ${targetRole.name}"))
                                    .build()

                                rowComponent = rowComponent.append(item)
                                countInRow++

                                if (countInRow == 5) {
                                    sender.sendMessage(rowComponent)
                                    rowComponent = Component.text("  ")
                                    countInRow = 0
                                }
                            }
                            if (countInRow > 0) {
                                sender.sendMessage(rowComponent)
                            }
                        }
                        else -> {}
                    }

                    if (JinroGameManager.isGameRunning) {
                        JinroScoreboardManager.displayRecruitBoard()
                    }

                    val backButton = Component.text().append(Component.text("\n\uF003")).clickEvent(ClickEvent.runCommand("/jinroclick job"))
                    sender.sendMessage(backButton)
                    1
                }
            )
    }

    private fun sendIntConfigLine(sender: org.bukkit.command.CommandSender, role: Role, label: String, configPath: String, currentValue: Int, unit: String) {
        val isSecond = (unit == "秒")
        val isDays = (unit == "日" || configPath.contains("days"))

        val upAction = if (isSecond) "config_int_up_10" else "config_int_up"
        val downAction = if (isSecond) "config_int_down_10" else "config_int_down"

        // 日数項目なら 1 未満にさせない、それ以外（秒、回数など）は 0 未満にさせない判定
        val canDown = if (isDays) currentValue > 1 else currentValue > 0
        val downColor = if (canDown) NamedTextColor.AQUA else NamedTextColor.GRAY

        var downBtn = Component.text("<", downColor).decoration(TextDecoration.BOLD, true)
        if (canDown) {
            downBtn = downBtn.clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} $downAction ${configPath}_${currentValue}"))
        }

        val valueString = if (label.contains("回数") && currentValue == 0) {
            "無限"
        } else {
            "${currentValue}$unit"
        }

        val line = Component.text("  $label ")
            .append(downBtn)
            .append(Component.text(" $valueString ", NamedTextColor.WHITE))
            .append(Component.text(">", NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true)
                .clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} $upAction ${configPath}_${currentValue}")))
        sender.sendMessage(line)
    }

    private fun sendBoolConfigLine(sender: org.bukkit.command.CommandSender, role: Role, label: String, configPath: String, currentValue: Boolean) {
        val statusText = if (currentValue) Component.text(" [有効] ", NamedTextColor.GREEN) else Component.text(" [無効] ", NamedTextColor.RED)
        val line = Component.text("  $label ")
            .append(statusText.decoration(TextDecoration.UNDERLINED, true)
                .clickEvent(ClickEvent.runCommand("/jinroclick jobchange ${role.name} config_bool ${configPath}_${currentValue}")))
        sender.sendMessage(line)
    }
}