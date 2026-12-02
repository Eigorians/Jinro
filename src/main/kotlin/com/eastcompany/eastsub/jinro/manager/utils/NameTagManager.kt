package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID

/**
 * 試合中のネームタグ。
 *
 * バニラのネームタグは壁越しに見えてしまうので、チーム設定で非表示（NEVER）にしてある。
 * 代わりに各プレイヤーの頭に TextDisplay を乗せる（passenger）。
 * TextDisplay は「壁越しに見えない（isSeeThrough = false）」ので、
 * 視界が遮られていないときだけ名前が見える。
 *
 * ・本人には自分のネームタグを見せない
 * ・透明化中（透明化ポーション・アサシン・容姿統一ツール）・スニーク中は誰にも見せない
 * ・死亡・観戦・オフラインになったら消す
 *
 * 注意：同じワールド内なら乗せたままテレポートできるが、別のワールドへのテレポートは失敗する。
 * ロビーへ戻すなど別ワールドへ送る前に stop() でネームタグを外すこと。
 */
object NameTagManager {

    private val plugin: Jinro get() = Jinro.instance
    private val nameTagKey: NamespacedKey by lazy { NamespacedKey(plugin, "name_tag") }

    /** プレイヤー → 頭に乗せた TextDisplay */
    private val displays = mutableMapOf<UUID, UUID>()
    private var task: BukkitTask? = null

    /** 乗る位置（頭のてっぺん）からさらに上にずらす量 */
    private const val OFFSET_Y = 0.25f

    /** 状態チェックの間隔（tick）。乗っているので位置の追従には使わない */
    private const val CHECK_INTERVAL = 2L

    fun start() {
        stop()
        task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 1L, CHECK_INTERVAL)
    }

    fun stop() {
        task?.cancel()
        task = null
        displays.values.forEach { Bukkit.getEntity(it)?.remove() }
        displays.clear()
        shownText.clear()
        // 念のため、残っているネームタグも全部消す
        Bukkit.getWorlds().forEach { world ->
            world.getEntitiesByClass(TextDisplay::class.java)
                .filter { it.persistentDataContainer.has(nameTagKey, PersistentDataType.BYTE) }
                .forEach { it.remove() }
        }
    }

    private fun tick() {
        if (!JinroGameManager.isGameRunning) {
            stop()
            return
        }

        val alive = HashSet<UUID>()
        for (gamePlayer in JinroGameManager.gamePlayers.values) {
            val player = gamePlayer.player ?: continue
            if (!gamePlayer.isAlive || player.gameMode == GameMode.SPECTATOR || player.isDead) continue
            alive += player.uniqueId
            update(player)
        }

        // 死亡・観戦・退出した人のネームタグを消す
        val gone = displays.keys.filter { it !in alive }
        gone.forEach { uuid -> displays.remove(uuid)?.let { Bukkit.getEntity(it)?.remove() } }
    }

    private fun update(player: Player) {
        var display = displays[player.uniqueId]?.let { Bukkit.getEntity(it) as? TextDisplay }

        // ない・消えた・頭から外れた（別ワールド移動など）ときは作り直して乗せ直す
        if (display == null || !display.isValid || display.vehicle != player) {
            display?.remove()
            display = spawn(player)
            displays[player.uniqueId] = display.uniqueId
        }

        // 上から「CO」「体力」「名前」の3行（CO していなければ2行）。変わったときだけ書き換える
        val co = com.eastcompany.eastsub.jinro.command.ComingOutCommand.claimOf(player.uniqueId)
        val wanted = (co?.roleName ?: "") + "|" + hpOf(player) + "|" + player.name
        if (shownText[player.uniqueId] != wanted) {
            shownText[player.uniqueId] = wanted
            display.text(nameText(player, co))
        }

        // 透明化中・スニーク中・煙玉の煙の中にいる間は誰にも見せない
        val invisible = player.hasPotionEffect(PotionEffectType.INVISIBILITY) || player.isSneaking ||
            com.eastcompany.eastsub.jinro.item.shop.list.SmokeBombItem.isInSmoke(player.location)
        if (display.isVisibleByDefault == invisible) display.isVisibleByDefault = !invisible

        // 本人には見せない（再ログイン後も効くように毎回確認）
        if (player.canSee(display)) player.hideEntity(plugin, display)
    }

    /** 今出している名前（CO が変わったら書き換えるため） */
    private val shownText = mutableMapOf<UUID, String>()

    /** 体力（切り上げた整数） */
    private fun hpOf(player: Player): Int = kotlin.math.ceil(player.health).toInt()

    private fun nameText(player: Player, co: com.eastcompany.eastsub.jinro.game.Role?): Component {
        val lines = mutableListOf<Component>()
        if (co != null) lines += Component.text("[${co.roleName}CO]", NamedTextColor.YELLOW)
        lines += Component.text("❤ ", NamedTextColor.RED).append(Component.text(hpOf(player), NamedTextColor.WHITE))
        lines += Component.text(player.name, NamedTextColor.WHITE)
        return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines)
    }

    private fun spawn(player: Player): TextDisplay {
        val display = player.world.spawn(player.location, TextDisplay::class.java) { d ->
            d.text(nameText(player, com.eastcompany.eastsub.jinro.command.ComingOutCommand.claimOf(player.uniqueId)))
            d.billboard = Display.Billboard.CENTER
            d.alignment = TextDisplay.TextAlignment.CENTER // 各行を中央ぞろえ
            d.isSeeThrough = false          // 壁越しには見えない
            d.isShadowed = true
            d.backgroundColor = Color.fromARGB(64, 0, 0, 0) // バニラのネームタグに近い半透明の背景
            d.viewRange = 1.0f
            d.transformation = Transformation(Vector3f(0f, OFFSET_Y, 0f), Quaternionf(), Vector3f(1f, 1f, 1f), Quaternionf())
            d.isPersistent = false          // ワールドに保存しない
            d.persistentDataContainer.set(nameTagKey, PersistentDataType.BYTE, 1.toByte())
        }
        player.hideEntity(plugin, display)
        player.addPassenger(display)
        return display
    }
}
