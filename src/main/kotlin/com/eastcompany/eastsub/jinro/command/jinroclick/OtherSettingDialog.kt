package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SettingCommand
import com.eastcompany.eastsub.jinro.config.JinroGameConfig
import com.eastcompany.eastsub.jinro.manager.DisplayManager
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.dialog.DialogResponseView
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import java.time.Duration

/**
 * 「その他の設定」（時間・ゲームルール・マップ）を Dialog ウィンドウで表示する。
 * スライダーと選択肢で値を選び、「保存」でまとめて反映する。
 */
object OtherSettingDialog {

    private val plugin: Jinro get() = Jinro.instance

    private const val KEY_FIRST_DAY = "first_day_time"
    private const val KEY_DAY = "day_time"
    private const val KEY_NIGHT = "night_time"
    private const val KEY_WEREWOLF = "werewolf"
    private const val KEY_EMERALD = "emerald"
    private const val KEY_MAP = "map"
    private const val KEY_QUEST = "quest"

    // ボタンのコールバックの有効期限（開いたまま放置された場合に備える）
    private val callbackOptions = ClickCallback.Options.builder()
        .uses(1)
        .lifetime(Duration.ofMinutes(30))
        .build()

    fun open(player: Player) {
        player.showDialog(create())
    }

    /**
     * @param config 画面に出す値。省くと今の設定。「初期値に戻す」では初期値を入れた画面を開く（保存はまだ）
     */
    private fun create(config: JinroGameConfig = plugin.configManager.gameConfig): Dialog {
        val defaults = JinroGameConfig() // 初期値

        val inputs = listOf(
            secondsSlider(KEY_FIRST_DAY, label("初日の昼時間", config.firstDayTime, defaults.firstDayTime), config.firstDayTime, 300),
            secondsSlider(KEY_DAY, label("昼時間", config.dayTime, defaults.dayTime), config.dayTime, 600),
            secondsSlider(KEY_NIGHT, label("夜時間", config.nightTime, defaults.nightTime), config.nightTime, 300),
            werewolfOption(config.fixedWerewolfCount, defaults.fixedWerewolfCount),
            DialogInput.numberRange(KEY_EMERALD, label("一人当たりのエメラルド個数", config.emeraldCount, defaults.emeraldCount), 0f, maxOf(10, config.emeraldCount).toFloat())
                .step(1f)
                .initial(config.emeraldCount.toFloat())
                .labelFormat("%s: %s個")
                .width(300)
                .build(),
            mapOption(config.mapList, config.selectedMap, defaults.selectedMap),
            DialogInput.singleOption(KEY_QUEST, optionLabel("クエストの起きやすさ", config.questFrequency == defaults.questFrequency),
                com.eastcompany.eastsub.jinro.game.quest.QuestFrequency.entries.map { f ->
                    SingleOptionDialogInput.OptionEntry.create(f.name, Component.text(f.label), f == config.questFrequency)
                })
                .width(300)
                .build()
        )

        val base = DialogBase.builder(Component.text("その他の設定"))
            .canCloseWithEscape(true)
            .body(listOf(DialogBody.plainMessage(Component.text(""))))
            .inputs(inputs)
            .build()

        val saveButton = ActionButton.builder(Component.text("保存", NamedTextColor.GREEN))
            .tooltip(Component.text("選んだ内容を保存します"))
            .width(150)
            .action(DialogAction.customClick({ response, audience -> save(response, audience) }, callbackOptions))
            .build()

        val backButton = ActionButton.builder(Component.text("戻る"))
            .tooltip(Component.text("保存せずに設定メニューへ戻ります"))
            .width(150)
            .action(DialogAction.customClick({ _, audience -> backToMenu(audience) }, callbackOptions))
            .build()

        // 初期値に戻す：マップ以外を初期値にした画面を開き直す（「保存」を押すまでは反映しない）
        val resetButton = ActionButton.builder(Component.text("初期値に戻す", NamedTextColor.YELLOW))
            .tooltip(Component.text("時間・人狼の人数固定・エメラルド・クエストの起きやすさを初期値にした画面を開きます（保存はまだ。マップはそのまま）"))
            .width(150)
            .action(DialogAction.customClick({ _, audience ->
                val player = audience as? Player ?: return@customClick
                val current = plugin.configManager.gameConfig
                player.showDialog(create(defaults.copy(
                    selectedMap = current.selectedMap,
                    mapList = current.mapList,
                )))
            }, callbackOptions))
            .build()

        return Dialog.create { factory ->
            factory.empty()
                .base(base)
                .type(DialogType.multiAction(listOf(saveButton, resetButton)).columns(2).exitAction(backButton).build())
        }
    }

    /**
     * 項目名の色：初期値のままなら水色、初期値より大きいと赤、小さいと緑（ショップ設定と同じ）
     */
    private fun label(text: String, current: Int, default: Int): Component =
        Component.text(text, when {
            current == default -> NamedTextColor.AQUA
            current > default -> NamedTextColor.RED
            else -> NamedTextColor.GREEN
        })

    /** 選択式の項目名の色：初期値のままなら水色、変えていたら黄色 */
    private fun optionLabel(text: String, isDefault: Boolean): Component =
        Component.text(text, if (isDefault) NamedTextColor.AQUA else NamedTextColor.YELLOW)

    private fun secondsSlider(key: String, label: Component, current: Int, defaultMax: Int): DialogInput =
        DialogInput.numberRange(key, label, 10f, maxOf(defaultMax, current).toFloat())
            .step(10f)
            .initial(current.toFloat())
            .labelFormat("%s: %s秒")
            .width(300)
            .build()

    /** 人狼の人数固定: -1 = 1/3、0 = なし、1以上 = その人数 */
    private fun werewolfOption(current: Int, default: Int): DialogInput {
        // 「なし」と「1/3」の2択
        val entries = listOf(0 to "なし", -1 to "参加者の1/3").map { (value, label) ->
            SingleOptionDialogInput.OptionEntry.create(value.toString(), Component.text(label), value == current)
        }
        return DialogInput.singleOption(KEY_WEREWOLF, optionLabel("人狼役職の人数固定", current == default), entries)
            .width(300)
            .build()
    }

    private fun mapOption(maps: List<String>, selected: String, default: String): DialogInput {
        // マップ一覧に選択中のマップが無い場合も表示できるようにする
        val names = if (selected in maps) maps else listOf(selected) + maps
        val entries = names.map { name ->
            SingleOptionDialogInput.OptionEntry.create(name, Component.text(name), name == selected)
        }
        return DialogInput.singleOption(KEY_MAP, optionLabel("マップ", selected == default), entries)
            .width(300)
            .build()
    }

    private fun save(response: DialogResponseView, audience: Audience) {
        val player = audience as? Player ?: return
        val manager = plugin.configManager
        val config = manager.gameConfig

        response.getFloat(KEY_FIRST_DAY)?.let { config.firstDayTime = it.toInt().coerceAtLeast(10) }
        response.getFloat(KEY_DAY)?.let { config.dayTime = it.toInt().coerceAtLeast(10) }
        response.getFloat(KEY_NIGHT)?.let { config.nightTime = it.toInt().coerceAtLeast(10) }
        response.getFloat(KEY_EMERALD)?.let { config.emeraldCount = it.toInt().coerceAtLeast(0) }
        response.getText(KEY_WEREWOLF)?.toIntOrNull()?.let { config.fixedWerewolfCount = if (it == -1) -1 else 0 }
        com.eastcompany.eastsub.jinro.game.quest.QuestFrequency.byName(response.getText(KEY_QUEST))?.let { config.questFrequency = it }
        response.getText(KEY_MAP)?.let { map ->
            if (map in config.mapList) config.selectedMap = map
        }

        manager.save()
        DisplayManager.refreshSettingsDisplay()
        player.sendMessage(Component.text("その他の設定を保存しました", NamedTextColor.GREEN))
        com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(player, "その他の設定")
    }

    private fun backToMenu(audience: Audience) {
        val player = audience as? Player ?: return
        SettingCommand().execute(player)
    }
}
