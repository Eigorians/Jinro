package com.eastcompany.eastsub.jinro.command.jinroclick

import io.papermc.paper.dialog.Dialog
import io.papermc.paper.dialog.DialogResponseView
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.body.DialogBody
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.type.DialogType
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import java.time.Duration

/**
 * 設定ウィンドウ（Dialog）を作るための共通部品。
 */
object SettingDialogs {

    /** ボタンのコールバックの有効期限（開いたまま放置された場合に備える） */
    val callbackOptions: ClickCallback.Options = ClickCallback.Options.builder()
        .uses(1)
        .lifetime(Duration.ofMinutes(30))
        .build()

    /** プレイヤーだけで動くボタン */
    fun button(label: Component, tooltip: String, width: Int = 150, onClick: (DialogResponseView, Player) -> Unit): ActionButton =
        ActionButton.builder(label)
            .tooltip(Component.text(tooltip))
            .width(width)
            .action(DialogAction.customClick({ response, audience: Audience ->
                (audience as? Player)?.let { onClick(response, it) }
            }, callbackOptions))
            .build()

    fun slider(key: String, label: Component, min: Int, max: Int, step: Int, current: Int, format: String): DialogInput =
        DialogInput.numberRange(key, label, min.toFloat(), maxOf(max, current).toFloat())
            .step(step.toFloat())
            .initial(current.coerceAtLeast(min).toFloat())
            .labelFormat(format)
            .width(300)
            .build()

    fun checkbox(key: String, label: Component, current: Boolean): DialogInput =
        DialogInput.bool(key, label).initial(current).build()

    fun base(title: String, message: Component?, inputs: List<DialogInput>): DialogBase =
        DialogBase.builder(Component.text(title))
            .canCloseWithEscape(true)
            .body(if (message != null) listOf(DialogBody.plainMessage(message, 300)) else emptyList())
            .inputs(inputs)
            .build()

    /** 「保存」「戻る」の2ボタンのウィンドウ */
    fun confirmation(base: DialogBase, save: ActionButton, back: ActionButton): Dialog =
        Dialog.create { it.empty().base(base).type(DialogType.confirmation(save, back)) }

    /** ボタンをいくつも並べるウィンドウ（exit は一番下の「戻る」など） */
    fun multiAction(base: DialogBase, buttons: List<ActionButton>, exit: ActionButton?, columns: Int = 2): Dialog =
        Dialog.create {
            it.empty().base(base).type(
                DialogType.multiAction(buttons).columns(columns).exitAction(exit).build()
            )
        }

    val SAVE_LABEL: Component = Component.text("保存", NamedTextColor.GREEN)
    val BACK_LABEL: Component = Component.text("戻る")

    /** スライダーの値（整数） */
    fun DialogResponseView.int(key: String): Int? = getFloat(key)?.let { Math.round(it) }
}
