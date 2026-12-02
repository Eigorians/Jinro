package com.eastcompany.eastsub.jinro.item.other

import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.Role
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.bukkit.persistence.PersistentDataType

object RoleBookManager {

    private val bookFont = Key.key("minecraft:role_book")

    fun createRoleBook(role: Role): ItemStack {
        val book = ItemStack(Material.WRITTEN_BOOK)
        val meta = book.itemMeta as? BookMeta ?: return book

        meta.title(Component.text("役職本"))
        meta.author(Component.text("east_company"))

        val modelId = when (role.camp) {
            Camp.VILLAGER -> "camp_villager"
            Camp.JINRO, Camp.KYOJIN -> "camp_wolf"
            else -> "camp_third"
        }

        val modelKey = NamespacedKey.fromString("minecraft:book/$modelId")
        meta.setItemModel(modelKey)

        // 1. コマンドの定義
        val command = when {
            role.camp == Camp.JINRO || role == Role.KYOUSHIN -> "/jinroviewpartner jinro"
            role == Role.KYOUYUU -> "/jinroviewpartner KYOUYUU"
            else -> null
        }

        // 2. メインコンテンツをComponentとして作成し、コマンドを付与
        var content = Component.text(role.role_book_1)
            .append(Component.text("\uF992"))
            .append(Component.text(role.role_book_r))

        command?.let {
            content = content.clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand(it))
        }

        // 3. ページ全体の構築
        val pageComponent = Component.text()
            .append(Component.text("\uF990\uE000\uF991"))
            .append(content)
            .append(Component.text("\uF993"))
            .font(bookFont)
            .color(NamedTextColor.WHITE)
            .build()

        meta.persistentDataContainer.set(JinroKeys.ITEM_TAG, PersistentDataType.STRING, "Book")
        meta.addPages(pageComponent)
        book.itemMeta = meta
        return book
    }
}