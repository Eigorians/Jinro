package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SettingCommand
import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.eastcompany.eastsub.jinro.config.MapData
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.dialog.Dialog
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

/**
 * クエスト設定ウィンドウ（今選んでいるマップごと）。
 * クエストごとのチェックで、このマップで起こすかを決める。
 * 地点が登録されていないクエストは、チェックしていても起きない（灰色で理由を出す）。
 */
object QuestSettingDialog {

    private val plugin: Jinro get() = Jinro.instance

    private fun key(id: String) = "quest_$id"

    fun open(player: Player, enabledOverride: Set<String>? = null) {
        player.showDialog(create(enabledOverride))
    }

    private fun create(enabledOverride: Set<String>?): Dialog {
        val config = plugin.configManager.gameConfig
        val mapName = config.selectedMap
        val data = config.mapData[mapName] ?: MapData()
        val enabled = enabledOverride ?: QuestManager.ALL.map { it.id }.filter { it !in data.disabledQuests }.toSet()

        val inputs = QuestManager.ALL.map { quest ->
            val missing = QuestManager.missingPoints(quest, data)
            val label = Component.text()
                .append(Component.text("【${quest.type.label}】", if (missing.isEmpty()) quest.type.color else NamedTextColor.DARK_GRAY))
                // 名前の色：初期値（オン）のままなら水色、オフにしていたら黄色（ほかの設定ウィンドウと同じ）
                .append(Component.text(quest.title, when {
                    missing.isNotEmpty() -> NamedTextColor.GRAY
                    quest.id in enabled -> NamedTextColor.AQUA
                    else -> NamedTextColor.YELLOW
                }))
            if (missing.isNotEmpty()) {
                label.append(Component.text("  ※地点が未設定: " + missing.joinToString("・"), NamedTextColor.RED))
            }
            SettingDialogs.checkbox(key(quest.id), label.build(), quest.id in enabled)
        }

        val message = Component.text()
            .append(Component.text("マップ「$mapName」で起こすクエストを選んでください。", NamedTextColor.WHITE))
            .append(Component.newline())
            .append(Component.text(
                "起きやすさ: ${config.questFrequency.label}（その他の設定で変更）",
                if (config.questFrequency.enabled) NamedTextColor.GREEN else NamedTextColor.YELLOW))
            .append(Component.newline())
            .append(Component.text("地点が未設定のクエストは、オンにしていても起きません（マップツール「クエスト設定」で登録）。", NamedTextColor.GRAY))
            .build()

        val base = SettingDialogs.base("クエスト設定（$mapName）", message, inputs)

        val save = SettingDialogs.button(SettingDialogs.SAVE_LABEL, "選んだ内容をこのマップに保存します") { response, player ->
            val manager = plugin.configManager
            val current = manager.gameConfig.mapData[mapName] ?: MapData()
            current.disabledQuests = QuestManager.ALL.filter { response.getBoolean(key(it.id)) == false }.map { it.id }.toSet()
            manager.gameConfig.mapData = manager.gameConfig.mapData + (mapName to current)
            manager.save()
            player.sendMessage(Component.text("マップ「$mapName」のクエスト設定を保存しました", NamedTextColor.GREEN))
            com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshSettingsDisplay()
            com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(player, "クエスト設定（$mapName）")
        }

        val allOn = SettingDialogs.button(Component.text("全部オン", NamedTextColor.YELLOW), "すべてにチェックを入れた画面を開きます（保存はまだ）") { _, player ->
            open(player, QuestManager.ALL.map { it.id }.toSet())
        }
        val allOff = SettingDialogs.button(Component.text("全部オフ", NamedTextColor.YELLOW), "すべてのチェックを外した画面を開きます（保存はまだ）") { _, player ->
            open(player, emptySet())
        }

        val back = SettingDialogs.button(SettingDialogs.BACK_LABEL, "保存せずに設定メニューへ戻ります") { _, player ->
            SettingCommand().execute(player)
        }

        return SettingDialogs.multiAction(base, listOf(save, allOn, allOff), back, columns = 3)
    }
}

/** /jinroclick quest : クエスト設定ウィンドウを開く */
class QuestSettingCommand : SubCommand {
    override val name: String = "quest"

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> =
        Commands.literal(name).executes { context ->
            (context.source.sender as? Player)?.let { QuestSettingDialog.open(it) }
            1
        }
}
