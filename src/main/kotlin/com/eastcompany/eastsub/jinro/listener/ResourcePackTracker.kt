package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import net.kyori.adventure.resource.ResourcePackInfo
import net.kyori.adventure.resource.ResourcePackRequest
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status
import java.net.URI
import java.util.UUID

/**
 * 人狼用リソースパックを固定の UUID で送り、プレイヤーごとに「適用済みか」を記録する。
 * 適用済み（同じハッシュ）のプレイヤーや、ダウンロード中のプレイヤーには送り直さない。
 */
object ResourcePackTracker : Listener {

    /** 人狼リソースパックの ID。毎回同じ ID で送るので、更新時はクライアント側で差し替えになる */
    val PACK_ID: UUID = UUID.nameUUIDFromBytes("eastsub:jinro-resource-pack".toByteArray())

    /**
     * 読み込みに成功したパックのハッシュは、プレイヤーのデータ（PDC）に覚えておく。
     * メモリだけだと /reload やプラグインの更新で忘れてしまい、パックが入ったままの人にも送り直してしまうため。
     * 切断するとクライアントはサーバーパックを外すので、退出時に消す。
     */
    private val appliedKey by lazy { org.bukkit.NamespacedKey(Jinro.instance, "applied_pack_hash") }

    private fun appliedHash(player: Player): String? =
        player.persistentDataContainer.get(appliedKey, org.bukkit.persistence.PersistentDataType.STRING)

    /** 送信済みで結果待ちのプレイヤー（→ 送ったハッシュ） */
    private val pending = mutableMapOf<UUID, String>()

    /** 今の設定のパックがこのプレイヤーに適用済みか */
    fun isApplied(player: Player): Boolean {
        val hash = currentHash() ?: return false
        return appliedHash(player) == hash
    }

    /**
     * まだセットされていなければ送信する。
     * @param force true なら適用済みでも送り直す（管理者の send コマンド用）
     * @return 送信したら true
     */
    fun sendIfNeeded(player: Player, force: Boolean = false, quiet: Boolean = false): Boolean {
        val plugin = Jinro.instance
        val url = plugin.config.getString("resource-pack.url")
        val hash = currentHash()
        if (url.isNullOrBlank() || hash == null) {
            if (!quiet) player.sendMessage(Component.text("リソースパック情報、またはハッシュが未生成です。", NamedTextColor.RED))
            return false
        }

        if (!force) {
            if (appliedHash(player) == hash) return false
            if (pending[player.uniqueId] == hash) return false
        }

        val info = try {
            ResourcePackInfo.resourcePackInfo(PACK_ID, URI(url), hash)
        } catch (e: Exception) {
            plugin.logger.warning("リソースパックの URL が不正です: $url")
            return false
        }

        pending[player.uniqueId] = hash
        player.sendResourcePacks(
            ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .replace(false) // 他のサーバーパックは残す
                .required(false)
                .prompt(Component.text("人狼ゲーム用のリソースパックです", NamedTextColor.GOLD))
        )
        return true
    }

    private fun currentHash(): String? =
        Jinro.instance.config.getString("resource-pack.hash")?.lowercase()?.takeIf { it.isNotBlank() }

    @EventHandler
    fun onStatus(event: PlayerResourcePackStatusEvent) {
        if (event.id != PACK_ID) return
        val uuid = event.player.uniqueId
        when (event.status) {
            Status.SUCCESSFULLY_LOADED -> {
                val hash = pending.remove(uuid) ?: currentHash()
                if (hash != null) event.player.persistentDataContainer.set(appliedKey, org.bukkit.persistence.PersistentDataType.STRING, hash)
            }
            Status.ACCEPTED, Status.DOWNLOADED -> Unit // まだ途中
            else -> {
                // 拒否・失敗・破棄 → 次の機会に送り直せるようにする
                pending.remove(uuid)
                if (event.status == Status.DISCARDED) event.player.persistentDataContainer.remove(appliedKey)
            }
        }
    }

    /** 入ったばかりのクライアントにはサーバーパックが入っていない（落ちて退出が記録されなかった場合のため、ここでも消す） */
    @EventHandler(priority = org.bukkit.event.EventPriority.LOWEST)
    fun onJoin(event: org.bukkit.event.player.PlayerJoinEvent) {
        event.player.persistentDataContainer.remove(appliedKey)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        // 切断するとクライアントはサーバーパックを外すので記録も消す
        event.player.persistentDataContainer.remove(appliedKey)
        pending.remove(event.player.uniqueId)
    }
}
