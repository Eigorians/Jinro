package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SettingCommand
import com.eastcompany.eastsub.jinro.command.jinroclick.SettingDialogs.int
import io.papermc.paper.dialog.Dialog
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

/**
 * ショップの値段設定ウィンドウ。商品ごとのスライダーで値段を決め、「保存」でまとめて反映する。
 */
object ShopSettingDialog {

    private val plugin: Jinro get() = Jinro.instance

    /** 表示名と内部キー（並び順通り） */
    val items = listOf(
        "パン" to "bread_1", "パンx5" to "bread_5", "剣" to "wood_sword",
        "鉄の剣" to "iron_sword", "弓" to "bow", "矢" to "arrow",
        "炎の杖" to "fire_wand", "氷の杖" to "ice_wand", "雷の杖" to "thunder_wand", "回復の杖" to "heal_wand",
        "斧" to "axe", "つるはし" to "pickaxe", "煙玉" to "smoke",
        "爆弾" to "bomb", "盲目付与" to "blind", "容姿統一ツール" to "disguise",
        "発光" to "glowing", "透明ポーション" to "invisibility",
        "俊敏ポーション" to "swiftness", "毒（スプラッシュ）" to "poison",
        "鈍化（スプラッシュ）" to "slowness", "再生（スプラッシュ）" to "regeneration"
    )

    fun open(player: Player) {
        player.showDialog(create(plugin.configManager.gameConfig.shopPrices))
    }

    private fun create(prices: Map<String, Int>): Dialog {
        val defaults = plugin.configManager.gameConfig.defaultShopPrices

        val inputs = items.map { (label, key) ->
            val current = prices[key] ?: defaults[key] ?: 1
            val default = defaults[key]
            // 変更できる項目は水色。初期値と違う商品は色を変える（高い=赤 / 安い=緑）
            val color = when {
                default == null || current == default -> NamedTextColor.AQUA
                current > default -> NamedTextColor.RED
                else -> NamedTextColor.GREEN
            }
            SettingDialogs.slider(key, Component.text(label, color), 1, 20, 1, current, "%s: %sエメラルド")
        }

        val base = SettingDialogs.base(
            "ショップ設定",
            Component.text("商品ごとの値段（エメラルドの個数）を決めて「保存」を押してください。", NamedTextColor.WHITE),
            inputs
        )

        val save = SettingDialogs.button(SettingDialogs.SAVE_LABEL, "選んだ値段を保存します") { response, player ->
            val manager = plugin.configManager
            val newPrices = manager.gameConfig.shopPrices.toMutableMap()
            items.forEach { (_, key) -> response.int(key)?.let { newPrices[key] = it.coerceAtLeast(1) } }
            manager.gameConfig.shopPrices = newPrices
            manager.save()
            player.sendMessage(Component.text("ショップの値段を保存しました", NamedTextColor.GREEN))
            com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshSettingsDisplay()
            com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(player, "ショップの値段")
        }

        val reset = SettingDialogs.button(Component.text("初期値に戻す", NamedTextColor.YELLOW), "すべての値段を初期値に戻した画面を開きます（保存はまだ）") { _, player ->
            player.showDialog(create(defaults))
        }

        val back = SettingDialogs.button(SettingDialogs.BACK_LABEL, "保存せずに設定メニューへ戻ります") { _, player ->
            SettingCommand().execute(player)
        }

        return SettingDialogs.multiAction(base, listOf(save, reset), back)
    }
}
