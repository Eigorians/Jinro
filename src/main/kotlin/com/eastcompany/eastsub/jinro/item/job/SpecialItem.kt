package com.eastcompany.eastsub.jinro.item.job

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.AbilityStatus
import com.eastcompany.eastsub.jinro.config.AbilityValues
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

abstract class SpecialItem {
    abstract val tag: String
    /** アイテム名（短く。例：「切り裂く」） */
    abstract val displayName: String

    /** 使い方の説明。手に持ったときアクションバーに出る（\uE501 = 右クリック、\uE500 = スニーク） */
    abstract val usage: String

    open val lore: List<String> get() = listOf(usage)
    abstract val role: Role
    abstract val model_key: String
    abstract val cooldown_model_key: String

    open val material: Material = Material.STICK
    private val plugin: Jinro get() = Jinro.instance
    open val syncedCooldownTags: List<String> = emptyList()

    /**
     * このスキルの使用制限（クールダウン日数・最大回数）。
     * 各スキルアイテムで必ず定義する（書き忘れるとコンパイルエラーになる）。
     */
    abstract fun abilityValues(): AbilityValues

    /** role.yml の設定値（abilityValues の中で使う） */
    protected val roleData get() = Jinro.instance.roleConfigManager.roleData

    protected fun ability(cooldownDays: Int, maxUses: Int) = AbilityValues(cooldownDays, maxUses)

    fun getAbilityValues(): AbilityValues = abilityValues()

    /** true なら試合開始直後（初日）から使える。false なら最初の夜から使える */
    open val usableFromStart: Boolean = false

    /** true を返す間は、このスキルは期限切れで使えない（例：怪盗は2日目以降） */
    open fun isExpired(): Boolean = false

    /** 手に持っているときのアクションバー表示 */
    fun actionBar(item: ItemStack?): Component {
        val usable = !isCooldownItem(item) && !isExpired()
        val line = Component.text()
            .append(Component.text(displayName, if (usable) com.eastcompany.eastsub.jinro.constant.JinroColors.SKILL else NamedTextColor.GRAY).decoration(TextDecoration.BOLD, true))
            .append(Component.text("  "))
            .append(Component.text(usage, if (usable) NamedTextColor.WHITE else NamedTextColor.GRAY))
        if (!usable) line.append(Component.text("  (使用不能)", NamedTextColor.RED))
        return line.build()
    }

    /** 期限切れのときに出すメッセージ */
    open val expiredMessage: String = "このスキルはもう使えません。"

    /** 手に持っているのが「-使用不能-」版のアイテムか */
    fun isCooldownItem(item: ItemStack?): Boolean {
        val meta = item?.itemMeta ?: return false
        val cooltimeKey = NamespacedKey(plugin, cooldown_model_key)
        return meta.persistentDataContainer.get(cooltimeKey, PersistentDataType.BYTE) == 1.toByte()
    }

    fun create(): ItemStack {
        return ItemStack(material).apply {
            itemMeta = itemMeta?.apply {
                this.displayName(Component.text(this@SpecialItem.displayName, com.eastcompany.eastsub.jinro.constant.JinroColors.SKILL).decoration(TextDecoration.ITALIC, false))
                this.lore(this@SpecialItem.lore.map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })
                this.persistentDataContainer.set(JinroKeys.ITEM_TAG, PersistentDataType.STRING, this@SpecialItem.tag)

                val fullModelString = if (this@SpecialItem.model_key.contains(":")) {
                    this@SpecialItem.model_key
                } else {
                    "minecraft:skill/${this@SpecialItem.model_key}"
                }

                NamespacedKey.fromString(fullModelString)?.let { modelKey ->
                    this.itemModel = modelKey
                }
            }
        }
    }

    fun createCooldownItem(): ItemStack {
        val cooltimeKey = NamespacedKey(plugin, this.cooldown_model_key)
        return ItemStack(material).apply {
            itemMeta = itemMeta?.apply {
                this.displayName(
                    Component.text(this@SpecialItem.displayName, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                        .append(Component.text(" (使用不能)", NamedTextColor.DARK_GRAY))
                )
                this.lore(this@SpecialItem.lore.map { Component.text(it, NamedTextColor.DARK_GRAY).decoration(TextDecoration.ITALIC, false) })

                this.persistentDataContainer.set(JinroKeys.ITEM_TAG, PersistentDataType.STRING, this@SpecialItem.tag)
                this.persistentDataContainer.set(cooltimeKey, PersistentDataType.BYTE, 1.toByte())

                val fullModelString = if (this@SpecialItem.cooldown_model_key.contains(":")) {
                    this@SpecialItem.cooldown_model_key
                } else {
                    "minecraft:skill/${this@SpecialItem.cooldown_model_key}"
                }

                NamespacedKey.fromString(fullModelString)?.let { modelKey ->
                    this.itemModel = modelKey
                }
            }
        }
    }

    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        if (!JinroGameManager.isGameRunning) return
        val itemStack = event.itemDrop.itemStack
        val meta = itemStack.itemMeta ?: return

        if (meta.persistentDataContainer.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING)) {
            event.isCancelled = true
            event.player.sendMessage(Component.text("⚠️ 試合中に役職専用アイテムを捨てることはできません。", NamedTextColor.RED))
        }
    }

    /**
     * 💡 使用可能かどうかの条件チェック（回数制限・クールダウン日数）
     */
    fun canUse(status: AbilityStatus): Boolean {
        val values = getAbilityValues()
        // 回数制限あり（denymaxUsess = false）のときだけ使用回数を見る
        if (!values.denymaxUsess && values.maxUses > 0) {
            if (status.useCount >= values.maxUses) return false
        }
        if (status.daysSinceLastUse < values.cooldownDays) {
            return false
        }
        return true
    }

    open fun onRightClick(player: Player, gamePlayer: GamePlayer, event: PlayerInteractEvent): Boolean {
        return false
    }
    open fun onRightClickEntity(player: Player, gamePlayer: GamePlayer, event: PlayerInteractEntityEvent): Boolean {
        return false
    }


}