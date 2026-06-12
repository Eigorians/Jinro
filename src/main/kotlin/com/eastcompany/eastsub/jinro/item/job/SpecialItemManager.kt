    package com.eastcompany.eastsub.jinro.item.job

    import com.eastcompany.eastsub.jinro.Jinro
    import com.eastcompany.eastsub.jinro.config.AbilityStatus
    import com.eastcompany.eastsub.jinro.game.GamePlayer
    import com.eastcompany.eastsub.jinro.game.JinroPhase
    import com.eastcompany.eastsub.jinro.game.Role
    import com.eastcompany.eastsub.jinro.item.job.list.*
    import com.eastcompany.eastsub.jinro.manager.JinroGameManager
    import net.kyori.adventure.text.Component
    import net.kyori.adventure.text.format.NamedTextColor
    import org.bukkit.Bukkit
    import org.bukkit.NamespacedKey
    import org.bukkit.event.EventHandler
    import org.bukkit.event.Listener
    import org.bukkit.event.block.Action
    import org.bukkit.event.player.PlayerInteractEvent
    import org.bukkit.inventory.EquipmentSlot
    import org.bukkit.inventory.ItemStack
    import org.bukkit.persistence.PersistentDataType
    import java.util.*

    class SpecialItemManager(private val plugin: Jinro) : Listener {

        private val itemKey = NamespacedKey(plugin, "jinro_custom_item_tag")
        private val registry = HashMap<String, SpecialItem>()

        // 💡 プレイヤーのUUIDとアイテムのtagごとのステータスを保持するマップ
        // 構造: Map<PlayerUUID, Map<ItemTag, AbilityStatus>>
        private val playerAbilityStatuses = HashMap<UUID, HashMap<String, AbilityStatus>>()

        init {
            for (role in Role.entries) {
                val specialItem = role.specialItemFactory()
                register(specialItem)
            }
            register(RoarItem())
            register(ShuffflerAvilityItem())
            register(MahouShoujoItem())
        }

        private fun register(item: SpecialItem) {
            registry[item.tag] = item
        }

        private fun getCustomItem(item: ItemStack?): SpecialItem? {
            if (item == null || !item.hasItemMeta()) return null
            val tag = item.itemMeta.persistentDataContainer.get(itemKey, PersistentDataType.STRING) ?: return null
            return registry[tag]
        }

        /**
         * 💡 特定のプレイヤー・アイテムのステータスを取得、なければ初期値を作成
         */
        private fun getOrCreateStatus(uuid: UUID, tag: String, cooldownDays: Int): AbilityStatus {
            val playerMap = playerAbilityStatuses.getOrPut(uuid) { HashMap() }
            // 初期状態は「前回使用からの経過日数 = cooldownDays」にしておき、最初から使えるようにする
            return playerMap.getOrPut(tag) { AbilityStatus(daysSinceLastUse = cooldownDays, useCount = 0) }
        }

        @EventHandler
        fun onPlayerInteract(event: PlayerInteractEvent) {
            if (!JinroGameManager.isGameRunning) return
            if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
            if (event.hand != EquipmentSlot.HAND) return
            val player = event.player
            val item = event.item ?: return
            val customItem = getCustomItem(item) ?: return

            if (JinroGameManager.currentPhase == JinroPhase.COURT || JinroGameManager.currentPhase == JinroPhase.EXECUTION) {
                player.sendMessage(Component.text("裁判中には使用できません", NamedTextColor.RED))
                return
            }
            val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId] ?: return

            val currentEvent = event

            if((customItem is ShuffflerItem || customItem is ShuffflerAvilityItem || customItem is Jinro_Item || customItem is RoarItem) && player.isSneaking){
                Bukkit.getScheduler().runTask(plugin, Runnable {
                    customItem.onRightClick(player, gamePlayer, currentEvent)
                })
                return
            }

            // 💡 ステータスを取得して使用可能かチェック
            val status = getOrCreateStatus(player.uniqueId, customItem.tag, customItem.getAbilityValues().cooldownDays)
            if (!customItem.canUse(status)) {
                return
            }

            Bukkit.getScheduler().runTask(plugin, Runnable {
                if (!player.isOnline) return@Runnable

                val isSuccess = customItem.onRightClick(player, gamePlayer, currentEvent)

                if (isSuccess) {
                    // 💡 メインのアイテムを更新
                    updatePlayerStatus(player.uniqueId, customItem.tag, customItem, true) // 自身はメインとして加算
                    for (syncedTag in customItem.syncedCooldownTags) {
                        val syncedItem = getSpecialItemByTag(syncedTag) ?: continue
                        updatePlayerStatus(player.uniqueId, syncedTag, syncedItem, false) // 連動先は useCount を増やさない
                    }
                }
            })
        }

        fun getAbilityStatus(uuid : UUID) : HashMap<String, AbilityStatus>{
            return playerAbilityStatuses.getOrPut(uuid) { HashMap() }
        }

        fun setupAbility(gamePlayer: GamePlayer) {
            val player = gamePlayer.player ?: return
            player.inventory.setItem(8, gamePlayer.role.specialItem.createCooldownItem())

            for(key: String in registry.keys) {
                val currentStatus = AbilityStatus(0,0)
                playerAbilityStatuses.getOrPut(player.uniqueId) { HashMap() }[key] = currentStatus
            }
        }

        /**
         * 💡 日付変更時に呼び出されるメソッド。
         * クールダウン日数のカウントを進め、条件が満たされたらアイテムを通常版に戻します。
         */
        fun nextday(gamePlayer: GamePlayer) {
            val player = gamePlayer.player ?: return
            val inventory = player.inventory
            val playerMap = playerAbilityStatuses[player.uniqueId] ?: return

            // 1. まずこのプレイヤーが持っている全能力の「経過日数」を1増やす
            for ((tag, status) in playerMap) {
                playerMap[tag] = status.copy(daysSinceLastUse = status.daysSinceLastUse + 1)
            }

            // 2. インベントリ内のアイテムを走査して、クールダウンが明けたものを復元する
            for (slot in 0 until inventory.size) {
                val item = inventory.getItem(slot) ?: continue
                val specialItem = getCustomItem(item) ?: continue

                val status = playerMap[specialItem.tag] ?: continue

                if (status.daysSinceLastUse >= specialItem.getAbilityValues().cooldownDays) {
                    if (specialItem.getAbilityValues().denymaxUsess || status.useCount < specialItem.getAbilityValues().maxUses) {
                        inventory.setItem(slot, specialItem.create())
                    }
                }
            }
        }

        private fun updatePlayerStatus(uuid: UUID, tag: String, item: SpecialItem, isPrimaryUsage: Boolean) {
            val currentStatus = getOrCreateStatus(uuid, tag, item.getAbilityValues().cooldownDays)

            // 💡 重要な変更：メインスキルとして使用した時のみ useCount を加算する
            val newCount = if (isPrimaryUsage) currentStatus.useCount + 1 else currentStatus.useCount

            val updatedStatus = currentStatus.copy(
                daysSinceLastUse = 0,
                useCount = newCount
            )
            playerAbilityStatuses.getOrPut(uuid) { HashMap() }[tag] = updatedStatus

        }

        fun getSpecialItemByTag(tag: String): SpecialItem? {
            return registry[tag]
        }

        fun resetAllCooldownsImmediately(uuid: UUID, resetUseCount: Boolean = false) {
            val playerMap = playerAbilityStatuses[uuid] ?: return
            // ConcurrentModificationExceptionを避けるため、タグのリストをコピーしてループ
            val tags = playerMap.keys.toList()
            for (tag in tags) {
                resetCooldownImmediately(uuid, tag, resetUseCount)
            }
        }
        fun resetCooldownImmediately(uuid: UUID, tag: String, resetUseCount: Boolean = false) {
            val specialItem = getSpecialItemByTag(tag) ?: return
            val playerMap = playerAbilityStatuses.getOrPut(uuid) { HashMap() }
            val currentStatus = getOrCreateStatus(uuid, tag, specialItem.getAbilityValues().cooldownDays)

            // クールダウン日数を設定値と同じ（＝いつでも使える状態）にし、必要に応じて使用回数もリセット
            val newUseCount = if (resetUseCount) 0 else currentStatus.useCount
            val updatedStatus = currentStatus.copy(
                daysSinceLastUse = specialItem.getAbilityValues().cooldownDays,
                useCount = 0
            )
            playerMap[tag] = updatedStatus

            // プレイヤーがオンラインの場合、インベントリ内の該当アイテムを即座に通常版(使用可能)に差し替える
            val player = Bukkit.getPlayer(uuid) ?: return
            val inventory = player.inventory
            for (slot in 0 until inventory.size) {
                val item = inventory.getItem(slot) ?: continue
                val itemCustom = getCustomItem(item) ?: continue

                if (itemCustom.tag == tag) {
                    if (specialItem.getAbilityValues().denymaxUsess || newUseCount < specialItem.getAbilityValues().maxUses) {
                        inventory.setItem(slot, specialItem.create())
                    }
                }
            }
        }
    }