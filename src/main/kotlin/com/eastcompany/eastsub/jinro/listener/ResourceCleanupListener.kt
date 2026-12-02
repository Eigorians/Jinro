package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.utils.ResourceManager
import org.bukkit.NamespacedKey
import org.bukkit.entity.Entity
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.world.EntitiesLoadEvent
import org.bukkit.persistence.PersistentDataType

/**
 * 片付けの時に読み込まれていなかったチャンクに残ったリソースエンティティ（表示・当たり判定）を、
 * チャンクが読み込まれたタイミングで消す。ゲーム外でも動くよう常時登録する。
 */
class ResourceCleanupListener(plugin: Jinro) : Listener {

    private val managerKey = NamespacedKey(plugin, ResourceManager.MANAGER_KEY_NAME)

    @EventHandler
    fun onEntitiesLoad(event: EntitiesLoadEvent) {
        event.entities.forEach { removeIfStale(it) }
    }

    /** 起動時にすでに読み込まれているチャンクの分を掃除する */
    fun sweepLoadedWorlds(plugin: Jinro) {
        plugin.server.worlds.forEach { world -> world.entities.forEach { removeIfStale(it) } }
    }

    private fun removeIfStale(entity: Entity) {
        if (!entity.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) return
        // 今の試合で出したものは残す
        if (JinroGameManager.resourceManager?.isActiveEntity(entity.uniqueId) == true) return
        entity.remove()
    }
}
