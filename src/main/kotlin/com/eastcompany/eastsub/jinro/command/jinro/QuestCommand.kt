package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.eastcompany.eastsub.jinro.game.quest.QuestPoint
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.command.CommandSender

/**
 * クエストのテスト用コマンド（管理者用）
 * /jinro quest <ID>    : 試合中にクエストをすぐ起こす
 * /jinro quest list    : クエストの一覧と、今のマップで起こせるか
 * /jinro quest points  : 今のマップに登録されたクエスト地点（クリックでその場所へ移動）
 * /jinro quest stop    : 今のクエストをすぐ終わらせる（時間切れと同じ）
 */
class QuestCommand : SubCommand {
    override val name: String = "quest"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context -> showList(context.source.sender); 1 }
            .then(Commands.literal("list").executes { context -> showList(context.source.sender); 1 })
            .then(Commands.literal("points").executes { context -> showPoints(context.source.sender); 1 })
            .then(Commands.literal("stop").executes { context ->
                val sender = context.source.sender
                val title = QuestManager.current?.title
                if (QuestManager.finishNow()) sender.sendMessage(Component.text("クエスト「$title」を終わらせました。", NamedTextColor.GREEN))
                else sender.sendMessage(Component.text("今起きているクエストはありません。", NamedTextColor.YELLOW))
                1
            })
            .then(Commands.argument("id", StringArgumentType.word())
                .suggests { _, builder ->
                    QuestManager.ALL.forEach { builder.suggest(it.id) }
                    builder.buildFuture()
                }
                .executes { context ->
                    val sender = context.source.sender
                    val id = StringArgumentType.getString(context, "id")
                    val quest = QuestManager.ALL.firstOrNull { it.id == id }
                    val reason = quest?.let { QuestManager.unavailableReason(it) }
                    when {
                        quest == null -> sender.sendMessage(Component.text("そのクエストはありません: $id", NamedTextColor.RED))
                        !JinroGameManager.isGameRunning -> sender.sendMessage(Component.text(
                            "試合中だけ起こせます。1人で試すなら /jinro debug on → /jinro forcestart", NamedTextColor.RED))
                        reason?.startsWith("地点") == true ->
                            sender.sendMessage(Component.text("このマップでは起こせません（$reason）", NamedTextColor.RED))
                        !quest.canStart() ->
                            sender.sendMessage(Component.text("今は起こせません（参加者が足りない・ショップがない・すでに起きた など）", NamedTextColor.RED))
                        else -> {
                            QuestManager.begin(quest)
                            sender.sendMessage(Component.text("クエスト「${quest.title}」を起こしました。", NamedTextColor.GREEN))
                        }
                    }
                    1
                })
    }

    /** クエストの一覧。クリックで起こす */
    private fun showList(sender: CommandSender) {
        val map = Jinro.instance.configManager.gameConfig.selectedMap
        sender.sendMessage(Component.text("─── クエスト一覧（マップ: $map）───", NamedTextColor.GOLD))
        QuestManager.current?.let {
            sender.sendMessage(Component.text("今起きている: ${it.title}  ", NamedTextColor.YELLOW)
                .append(Component.text("[終わらせる]", NamedTextColor.RED).clickEvent(ClickEvent.runCommand("/jinro quest stop"))))
        }
        QuestManager.ALL.forEach { quest ->
            val reason = QuestManager.unavailableReason(quest)
            val ok = reason == null
            sender.sendMessage(Component.text()
                .append(Component.text(if (ok) " ✔ " else " ✘ ", if (ok) NamedTextColor.GREEN else NamedTextColor.RED))
                .append(Component.text("【${quest.type.label}】", quest.type.color))
                .append(Component.text(quest.title, NamedTextColor.WHITE)
                    .hoverEvent(HoverEvent.showText(Component.text("ID: ${quest.id}\n${quest.durationTicks / 20}秒\nクリックで起こす（試合中のみ）")))
                    .clickEvent(ClickEvent.runCommand("/jinro quest ${quest.id}")))
                .append(Component.text(reason?.let { "  $it" } ?: "", NamedTextColor.GRAY))
                .build())
        }
        if (!JinroGameManager.isGameRunning) {
            sender.sendMessage(Component.text("試合中だけ起こせます（1人で試す: /jinro debug on → /jinro forcestart）", NamedTextColor.GRAY))
        }
    }

    /** 今のマップのクエスト地点。クリックでその場所へ移動 */
    private fun showPoints(sender: CommandSender) {
        val config = Jinro.instance.configManager.gameConfig
        val data = config.mapData[config.selectedMap]
        sender.sendMessage(Component.text("─── クエスト地点（マップ: ${config.selectedMap}）───", NamedTextColor.GOLD))
        if (data == null) {
            sender.sendMessage(Component.text("マップのデータがありません。", NamedTextColor.RED))
            return
        }
        QuestPoint.entries.forEach { point ->
            val locations = point.of(data)
            val line = Component.text()
                .append(Component.text("${point.label}: ", NamedTextColor.WHITE))
                .append(Component.text("${locations.size}か所 ", if (locations.isEmpty()) NamedTextColor.RED else NamedTextColor.GREEN))
            locations.forEachIndexed { i, loc ->
                val tp = "/tp @s ${loc.x} ${loc.y} ${loc.z}"
                line.append(Component.text("[${i + 1}]", NamedTextColor.AQUA)
                    .hoverEvent(HoverEvent.showText(Component.text("${loc.world?.name} ${loc.blockX}, ${loc.blockY}, ${loc.blockZ}\nクリックで移動")))
                    .clickEvent(ClickEvent.runCommand(tp)))
                    .append(Component.text(" "))
            }
            sender.sendMessage(line.build())
        }
    }
}
