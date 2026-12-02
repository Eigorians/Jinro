package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.eastcompany.eastsub.jinro.game.RolePresets
import com.eastcompany.eastsub.jinro.manager.DisplayManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.SettingNotifier
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * /jinroclick jobpreset <人数>
 * 役職の人数を、その人数向けのおすすめ構成に置き換える（村人は自動で埋まるので登録しない）。
 */
class JobPresetCommand : SubCommand {
    override val name: String = "jobpreset"
    private val plugin: Jinro get() = Jinro.instance

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .then(Commands.argument("players", IntegerArgumentType.integer(1, 100))
                .executes { context ->
                    val sender = context.source.sender
                    if (JinroGameManager.isGameRunning) {
                        sender.sendMessage(Component.text("❌ 試合中は役職を変更できません。", NamedTextColor.RED))
                        return@executes 1
                    }
                    val players = IntegerArgumentType.getInteger(context, "players")

                    val manager = plugin.configManager
                    manager.gameConfig.registeredRoles = RolePresets.of(players)
                    manager.save()

                    if (JinroMatchManager.isRecruiting) JinroScoreboardManager.displayRecruitBoard()
                    DisplayManager.refreshSettingsDisplay()
                    SettingNotifier.notify(sender, "役職構成（${players}人のおすすめ）")

                    sender.sendMessage(
                        Component.text("✔ ${players}人のおすすめ構成にしました：", NamedTextColor.GREEN)
                            .append(Component.text(RolePresets.describe(players), NamedTextColor.WHITE))
                    )
                    Bukkit.dispatchCommand(sender, "jinroclick job")
                    1
                }
            )
    }

    companion object {
        /** 今の人数の目安：募集中なら参加者数、そうでなければ同じワールドのスペクテーター以外の人数 */
        fun currentPlayerCount(sender: CommandSender): Int {
            if (JinroMatchManager.isRecruiting && JinroMatchManager.participants.isNotEmpty()) {
                return JinroMatchManager.participants.size
            }
            val world = (sender as? Player)?.world ?: return 0
            return world.players.count { it.gameMode != GameMode.SPECTATOR }
        }
    }
}
