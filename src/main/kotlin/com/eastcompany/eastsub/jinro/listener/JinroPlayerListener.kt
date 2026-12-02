package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.game.GameEndChecker
import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.ResourcePackCommand
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.LogManager
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.JinroInventory
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroTeamManager
import com.eastcompany.eastsub.jinro.manager.JinroTimeManager
import com.eastcompany.eastsub.jinro.manager.DisplayManager
import io.papermc.paper.event.player.AsyncChatEvent
import org.bukkit.*
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

class JinroPlayerListener : Listener {

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        JinroTimeManager.getBossBar()?.addPlayer(player)

        // ログアウト中に死亡扱いになった人（不在のまま処刑された人など）は、戻ってきたら観戦にする
        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId] ?: return
        if (JinroGameManager.isGameRunning && !gamePlayer.isAlive) {
            player.gameMode = GameMode.SPECTATOR
            JinroTeamManager.joinSpectatorTeam(player)
        }
    }

    // 💡 追加: 試合中に特定の役職アイテムを捨てるのをキャンセルする
    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        if (!JinroGameManager.isGameRunning) return

        val itemStack = event.itemDrop.itemStack
        val meta = itemStack.itemMeta ?: return

        // 💡 1行でスッキリ判定できるようになります！
        if (meta.persistentDataContainer.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING)) {
            event.isCancelled = true
        }
    }
    @EventHandler
    fun onPlayerClickInventory(event: InventoryClickEvent) {
        if (!JinroGameManager.isGameRunning) return

        val itemStack = event.currentItem ?: return
        val meta = itemStack.itemMeta ?: return

        // 💡 1行でスッキリ判定できるようになります！
        if (meta.persistentDataContainer.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING)) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onPlayerDeath(event: PlayerDeathEvent) {
        if (!JinroGameManager.isGameRunning) return

        val player = event.entity
        val uuid = player.uniqueId
        val gamePlayer = JinroGameManager.gamePlayers[uuid] ?: return

        if (!gamePlayer.isAlive) return

        // 💡 health = 0.0 での即死はEntityDamageEventを通らないため、死亡時にも魔法少女の蘇生を判定する
        // 誰に・何で倒されたか（スキルなら倒す直前に記録してある。なければ最後に受けたダメージから）
        val (killerName, cause) = com.eastcompany.eastsub.jinro.game.GameLog.takeKill(uuid) ?: run {
            val killer = player.killer
            val damageCause = player.lastDamageCause?.cause?.name ?: "不明"
            val how = when (player.lastDamageCause?.cause) {
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_ATTACK,
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK -> "近接攻撃"
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.PROJECTILE -> "飛び道具"
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.ENTITY_EXPLOSION,
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.BLOCK_EXPLOSION -> "爆発"
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.FALL -> "落下"
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.POISON -> "毒"
                org.bukkit.event.entity.EntityDamageEvent.DamageCause.STARVATION -> "餓死"
                else -> damageCause
            }
            killer?.name to how
        }

        if (canMagicalGirlRebirth(gamePlayer)) {
            com.eastcompany.eastsub.jinro.game.GameLog.writeDeath(player.name, gamePlayer.role, killerName, "$cause → 魔法少女として生き返った")
            event.isCancelled = true
            triggerMagicalGirlRebirth(player, gamePlayer)
            return
        }
        com.eastcompany.eastsub.jinro.game.GameLog.writeDeath(player.name, gamePlayer.role, killerName, cause)

        event.keepInventory = true
        event.drops.clear()
        event.deathMessage(null)

        gamePlayer.isAlive = false

        if(gamePlayer.isLovers){
            JinroGameManager.gamePlayers.values.forEach { targetPlayer ->
                if(targetPlayer.isLovers && targetPlayer.uuid != gamePlayer.uuid && targetPlayer.isAlive){
                    com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uuid, null, "恋人（${gamePlayer.name}）の後追い")
                    targetPlayer.player?.health = 0.0
                }
            }
        }
        if(gamePlayer.role == Role.FOX){
            var isFoxAlive = false
            JinroGameManager.gamePlayers.values.forEach { targetPlayer ->
                if(targetPlayer.role == Role.FOX && targetPlayer.uuid != gamePlayer.uuid && targetPlayer.isAlive){
                    isFoxAlive = true
                }
            }
            if(!isFoxAlive){
                JinroGameManager.gamePlayers.values.forEach { targetPlayer ->
                    if(targetPlayer.isAlive && targetPlayer.uuid != gamePlayer.uuid && targetPlayer.isHaitoku){
                        com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uuid, null, "妖狐の全滅による背教者の後追い")
                        targetPlayer.player?.health = 0.0
                    }
                }
            }
        }

        // --- 通常の死亡（スペクテーター化）ルート ---
        JinroGameManager.activeSpectators.add(uuid)

        // ❌ event.isCancelled = true を削除！
        // 代わりにインベントリのドロップを防ぐ設定にする

        // お墓の生成
        spawnGraveVisual(player)

        // 💡 解決の鍵: 死亡処理が完了した「次のTick」で安全にスペクテーターにする
        val plugin = Jinro.instance // ※あなたのプラグインのメインクラスのインスタンスを指定してください
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            if (player.isOnline) {
                player.spigot().respawn()
                player.gameMode = GameMode.SPECTATOR
                JinroTeamManager.joinSpectatorTeam(player)
            }
        }, 10L)

        GameEndChecker(JinroGameManager)
    }

    /** お墓を右クリックした人ごとの最後に名前を出した時刻（連打でチャットが流れないように） */
    private val graveClickTimes = mutableMapOf<UUID, Long>()

    /** お墓を右クリックすると、誰のお墓かチャットに出る（霊能者・シャーマンのスキルはそのまま動く） */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onGraveClick(event: org.bukkit.event.player.PlayerInteractEntityEvent) {
        if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
        val grave = event.rightClicked as? Interaction ?: return
        val pdc = grave.persistentDataContainer
        val graveKey = NamespacedKey.fromString("werewolf:grave") ?: return
        val ownerKey = NamespacedKey.fromString("werewolf:owner") ?: return
        if (!pdc.has(graveKey, PersistentDataType.STRING)) return
        val ownerId = pdc.get(ownerKey, PersistentDataType.STRING)?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: return

        val now = System.currentTimeMillis()
        if (now - (graveClickTimes[event.player.uniqueId] ?: 0L) < 1000L) return
        graveClickTimes[event.player.uniqueId] = now

        val name = JinroGameManager.gamePlayers[ownerId]?.name ?: Bukkit.getOfflinePlayer(ownerId).name ?: "?"
        event.player.sendMessage(
            net.kyori.adventure.text.Component.text("🪦 ", net.kyori.adventure.text.format.NamedTextColor.GRAY)
                .append(net.kyori.adventure.text.Component.text(name, net.kyori.adventure.text.format.NamedTextColor.WHITE))
                .append(net.kyori.adventure.text.Component.text(" のお墓", net.kyori.adventure.text.format.NamedTextColor.GRAY))
        )
    }

    private fun spawnGraveVisual(player: Player) {
        val loc = getGroundLocation(player.location).apply { pitch = 0f }
        val defaultRotation = Quaternionf(0f, 0f, 0f, 1f)

        val graveKey = NamespacedKey.fromString("werewolf:grave") ?: return
        val ownerKey = NamespacedKey.fromString("werewolf:owner") ?: return
        val graveId = UUID.randomUUID().toString()
        val ownerId = player.uniqueId.toString()
        JinroGameManager.graveLocations += loc.clone()

        loc.world.spawn(loc, Interaction::class.java) { ent ->
            ent.interactionWidth = 0.6f
            ent.interactionHeight = 1f
            ent.isResponsive = true
            ent.persistentDataContainer.set(graveKey, PersistentDataType.STRING, graveId)
            ent.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerId)
        }

        val stoneLoc = loc.clone().add(0.0, 0.329, 0.0)
        loc.world.spawn(stoneLoc, ItemDisplay::class.java) { ent ->
            ent.setItemStack(ItemStack(Material.DIRT).apply {
                val modelKey = NamespacedKey.fromString("minecraft:other/grave")
                itemMeta = itemMeta.apply { setItemModel(modelKey) }
            })
            ent.transformation = Transformation(
                Vector3f(0f, 0f, 0f),
                defaultRotation,
                Vector3f(0.67f, 0.67f, 0.67f),
                defaultRotation
            )
            ent.persistentDataContainer.set(graveKey, PersistentDataType.STRING, graveId)
            ent.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerId)
        }

        val headLoc = loc.clone().apply {
            y += 0.245
            yaw += -180f
        }
        loc.world.spawn(headLoc, ItemDisplay::class.java) { ent ->
            ent.setItemStack(ItemStack(Material.PLAYER_HEAD).apply {
                itemMeta = (itemMeta as? SkullMeta)?.apply { owningPlayer = player }
            })
            ent.transformation = Transformation(
                Vector3f(0f, 0f, 0f),
                defaultRotation,
                Vector3f(0.33f, 0.33f, 0.33f),
                defaultRotation
            )
            ent.persistentDataContainer.set(graveKey, PersistentDataType.STRING, graveId)
            ent.persistentDataContainer.set(ownerKey, PersistentDataType.STRING, ownerId)
        }
    }

    private fun getGroundLocation(startLoc: Location): Location {
        // 真下に線を飛ばして、当たったブロックの上面（ハーフブロックや階段も実際の高さ）に置く。
        // 草花などの通り抜けられるブロックと水・溶岩は無視して、その下の地面まで降ろす。
        // 足元のブロックの中に少し埋まっていても拾えるよう、少し上から飛ばす。
        val world = startLoc.world
        val from = startLoc.clone().add(0.0, 0.5, 0.0)
        val maxDistance = from.y - world.minHeight
        if (maxDistance > 0) {
            val hit = world.rayTraceBlocks(from, org.bukkit.util.Vector(0, -1, 0), maxDistance, FluidCollisionMode.NEVER, true)
            if (hit != null) {
                return startLoc.clone().apply { y = hit.hitPosition.y }
            }
        }
        // 真下に何もない（奈落など）ときは、その場所でいちばん高いブロックの上
        val top = world.getHighestBlockAt(startLoc)
        if (!top.type.isAir) return startLoc.clone().apply { y = top.boundingBox.maxY.takeIf { it > top.y } ?: (top.y + 1.0) }
        return startLoc
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onEntityDamage(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (!JinroGameManager.isGameRunning) return

        // 1. 裁判中のダメージ無効化
        if (JinroGameManager.currentPhase == JinroPhase.COURT || JinroGameManager.currentPhase == JinroPhase.EXECUTION) {
            if (event.cause != EntityDamageEvent.DamageCause.CUSTOM) {
                event.damage = 0.0
            }
            return
        }

        // 2. 魔法少女の死亡回避・蘇生判定
        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId] ?: return
        if (canMagicalGirlRebirth(gamePlayer) &&
            (player.health - event.finalDamage) <= 0) { // 次のダメージで死ぬ場合

            // ダメージを無効化して死亡を防ぐ
            event.damage = 0.0
            event.isCancelled = true

            // 蘇生処理（魔法少女への覚醒）を実行
            triggerMagicalGirlRebirth(player, gamePlayer)
        }
    }

    /**
     * 冥界会話：試合中、死んだ参加者の発言は、生きている参加者には届かない。
     * 死んだ参加者・観戦者・参加していない人にだけ「[冥界]」付きで見える。
     * （生きている人の発言は今までどおり全員に届く。夜もチャットできる）
     */
    /**
     * LunaChat（サーバー側）は古い形式のチャットイベントで受け取り、設定によっては自分で配り直す。
     * その前（LOWEST）に、死んだ人の発言の受け取り手から生きている参加者を外しておく。
     */
    @Suppress("DEPRECATION")
    @EventHandler(priority = EventPriority.LOWEST)
    fun onDeadChatLegacy(event: org.bukkit.event.player.AsyncPlayerChatEvent) {
        if (!JinroGameManager.isGameRunning) return
        val gamePlayer = JinroGameManager.gamePlayers[event.player.uniqueId] ?: return
        if (gamePlayer.isAlive) return
        event.recipients.removeIf { JinroGameManager.gamePlayers[it.uniqueId]?.isAlive == true }
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onDeadChat(event: AsyncChatEvent) {
        if (!JinroGameManager.isGameRunning) return
        val gamePlayer = JinroGameManager.gamePlayers[event.player.uniqueId] ?: return
        if (gamePlayer.isAlive) return

        // 生きている参加者を聞き手から外す
        event.viewers().removeIf { viewer ->
            viewer is Player && JinroGameManager.gamePlayers[viewer.uniqueId]?.isAlive == true
        }
        // 先頭に [冥界] を付ける
        val base = event.renderer()
        val prefix = net.kyori.adventure.text.Component.text("[冥界] ", net.kyori.adventure.text.format.NamedTextColor.DARK_PURPLE)
        event.renderer { source, displayName, message, viewer ->
            prefix.append(base.render(source, displayName, message, viewer))
        }
    }

    /**
     * チャットの記録。最後（MONITOR）に、キャンセルされたものも含めて受け取る。
     * LunaChat などがチャットをキャンセルして自分で送り直していても、元の発言を残せる。
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    fun onChat(event: AsyncChatEvent){
        val player = event.player
        if (!JinroGameManager.isGameRunning) return
        val plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
        val original = plain.serialize(event.originalMessage())
        val shown = plain.serialize(event.message())

        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId]
        val who = when {
            gamePlayer == null -> "外部"
            !gamePlayer.isAlive -> "死亡"
            else -> "生存"
        }
        val changed = if (shown != original) "  → 表示: $shown" else ""
        val cancelled = if (event.isCancelled) "（キャンセル済み）" else ""
        com.eastcompany.eastsub.jinro.game.GameLog.write("CHAT", "[$who] ${player.name}: $original$changed$cancelled")
        // 前回のログ用：「名前[役職]: 発言」（死んだ人・参加者以外の発言は灰色）
        if (!event.isCancelled || gamePlayer != null) {
            val color = if (who == "生存") net.kyori.adventure.text.format.NamedTextColor.WHITE else net.kyori.adventure.text.format.NamedTextColor.GRAY
            com.eastcompany.eastsub.jinro.game.GameLog.event(net.kyori.adventure.text.Component.text()
                .append(if (who == "生存") net.kyori.adventure.text.Component.empty() else net.kyori.adventure.text.Component.text("[$who] ", net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY))
                .append(com.eastcompany.eastsub.jinro.game.GameLog.who(player.name))
                .append(net.kyori.adventure.text.Component.text(": $original", color))
                .build())
        }

        if (gamePlayer != null) {
            // 死んだ人の発言は冥界会話（観戦者向け）として記録する
            val team = if (gamePlayer.isAlive) LogManager.TeamType.PUBLIC else LogManager.TeamType.SPECTATOR
            Jinro.instance.logManager.addChat(player.name, event.message(), team)
        }
    }

    private fun canMagicalGirlRebirth(gamePlayer: GamePlayer): Boolean {
        return gamePlayer.isAlive &&
                gamePlayer.role == Role.MAGICAL_GIRL &&
                gamePlayer.camp != Camp.KYOJIN &&
                JinroGameManager.currentPhase != JinroPhase.COURT &&
                JinroGameManager.currentPhase != JinroPhase.EXECUTION
    }

    private fun triggerMagicalGirlRebirth(player: Player, gamePlayer: GamePlayer) {
        // 既存の蘇生処理ロジック
        JinroGameManager.isCheckingEnabled = false

        gamePlayer.camp = Camp.KYOJIN
        gamePlayer.jinin = Role.MAGICAL_GIRL

        // インベントリ（斧・ツルハシ・エメラルド・購入品）は残し、体力と効果だけ戻す
        player.activePotionEffects.forEach { player.removePotionEffect(it.type) }
        player.fireTicks = 0
        player.foodLevel = 20
        player.saturation = 5.0f
        JinroInventory().setRoleItems(gamePlayer, player, Role.MAGICAL_GIRL)

        player.sendMessage("あなたは死亡し魔法少女になった！\n『陣営』狂人に変更")
        player.world.playSound(player.location, Sound.PARTICLE_SOUL_ESCAPE, 1.0f, 1.0f)

        player.health = 20.0

        val log = LogManager.CampChangeLog(
            player = player.name,
            reason = LogManager.Reason.MAGICGIRL,
            executor = null
        )
        Jinro.instance.logManager.addCampChange(log)
        playSpiralEffect(player)
    }
    @EventHandler
    fun onPlayerSwapHandItems(event: PlayerSwapHandItemsEvent) {
        if (!JinroGameManager.isGameRunning) return
        event.isCancelled = true
    }

    fun playSpiralEffect(player: Player,) {
        object : BukkitRunnable() {
            var tick = 0.0

            override fun run() {
                // プレイヤーがオフラインなら終了
                if (!player.isOnline) {
                    this.cancel()
                    return
                }

                // 10秒(200tick)で停止する例
                if (tick > 20.0) {
                    this.cancel()
                    return
                }

                val loc = player.location
                // 螺旋の半径と上昇速度
                val radius = 1.0
                val y = tick * 0.5 // 上昇の高さ

                // 円形の計算
                val x = cos(tick) * radius
                val z = sin(tick) * radius

                val particleLoc = loc.add(x, y, z)

                val dustOptions = Particle.DustOptions(Color.fromRGB(128, 0, 128), 1.0f)

                loc.world?.spawnParticle(Particle.DUST, loc, 1, 0.0, 0.0, 0.0, 0.0, dustOptions)

                tick += 0.2 // 回転の細かさ
            }
        }.runTaskTimer(Jinro.instance, 0L, 1L)
    }
    @EventHandler
    fun onFarmlandTrample(event: PlayerInteractEvent) {
        val player = event.player
        if (!JinroGameManager.isGameRunning) return
        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId] ?: return
        if (event.action == Action.PHYSICAL && event.clickedBlock?.type == Material.FARMLAND) {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onJoinEvnet(event: PlayerJoinEvent) {
        val player = event.player
        if (!JinroGameManager.isGameRunning) return
        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId] ?: return
        // まだセットされていなければ送信（適用済み・ダウンロード中なら何もしない）
        ResourcePackCommand.sendPackToPlayer(player)
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        DisplayManager.refreshStatusDisplay()
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        DisplayManager.refreshStatusDisplay()
    }
}