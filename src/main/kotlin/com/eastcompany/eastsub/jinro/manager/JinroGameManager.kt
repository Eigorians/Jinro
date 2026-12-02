package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.game.GameEndChecker
import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.*
import com.eastcompany.eastsub.jinro.game.RoleGuide
import com.eastcompany.eastsub.jinro.game.trap.TrapManager
import com.eastcompany.eastsub.jinro.item.JinroInventory
import com.eastcompany.eastsub.jinro.item.other.DummyItem
import com.eastcompany.eastsub.jinro.item.other.GameRuleItem
import com.eastcompany.eastsub.jinro.item.shop.ItemRegistry
import com.eastcompany.eastsub.jinro.listener.JinroPlayerListener
import com.eastcompany.eastsub.jinro.listener.ResourceListener
import com.eastcompany.eastsub.jinro.manager.utils.JinroRoleManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroTeamManager
import com.eastcompany.eastsub.jinro.manager.utils.ResourceManager
import com.eastcompany.eastsub.jinro.manager.utils.ShopManager
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.event.HandlerList
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitRunnable
import java.time.Duration
import java.util.*



object JinroGameManager {



    private val plugin: Jinro get() = Jinro.instance

    private val role_view = Key.key("minecraft:role_view")

    private var gameListener: JinroPlayerListener? = null
    private var resourceListener: ResourceListener? = null

    val gamePlayers = mutableMapOf<UUID, GamePlayer>()
    val activeSpectators = mutableSetOf<UUID>()
    var isGameRunning = false
        // 変わったらロビーの参加／募集ボタンの表示も合わせる
        set(value) {
            if (field == value) return
            field = value
            runCatching { com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshButtonVisibility() }
        }
    var trapManager: TrapManager? = null

    var resourceManager: ResourceManager? = null

    var currentPhase: JinroPhase = JinroPhase.FIRST_DAY
    var currentDayCount: Int = 1
    var isCheckingEnabled = true

    /** デバッグモード：勝敗の判定をしない（1人でも試合を続けられる）。/jinro debug で切り替え */
    var debugMode = false

    private val partnerCache = mutableMapOf<UUID, List<String>>()

    fun getPartnerCache(uuid: UUID) = partnerCache[uuid]
    fun setPartnerCache(uuid: UUID, list: List<String>) { partnerCache[uuid] = list }

    fun clearCache() = partnerCache.clear()

    fun startGame(finalParticipants: Set<UUID>, finalSpectators: Set<UUID>) {
        isGameRunning = true
        currentPhase = JinroPhase.FIRST_DAY
        currentDayCount = 1
        gamePlayers.clear()
        activeSpectators.clear()


        plugin.logManager.reset()
        com.eastcompany.eastsub.jinro.command.ComingOutCommand.clear()

        // まだリソースパックが入っていない人（参加者・観戦者）に送る（適用済み・送信中の人には送らない）
        (finalParticipants + finalSpectators).mapNotNull { org.bukkit.Bukkit.getPlayer(it) }.forEach {
            com.eastcompany.eastsub.jinro.listener.ResourcePackTracker.sendIfNeeded(it, quiet = true)
        }

        // チャットを空行で流して、試合前の会話を見えなくする（参加者・観戦者）
        (finalParticipants + finalSpectators).mapNotNull { Bukkit.getPlayer(it) }.forEach { clearChat(it) }

        plugin.displayManager.deleteAllEntities()

        // ─── 💡 チームの初期化（前回のゴミが残っていた場合の安全対策） ───
        JinroTeamManager.removeAllJinroTeams()

        if (gameListener == null) {
            gameListener = JinroPlayerListener()
            Bukkit.getPluginManager().registerEvents(gameListener!!, plugin)
        }

        if (resourceListener == null) {
            resourceListener = ResourceListener(plugin)
            Bukkit.getPluginManager().registerEvents(resourceListener!!, plugin)
        }

        // ─── 💡 観戦者チームの事前作成 ───
        JinroTeamManager.createSpectatorTeam()

        finalParticipants.forEach { uuid ->
            val player = Bukkit.getPlayer(uuid)
            if (player != null && player.isOnline) {
                val gamePlayer = GamePlayer(offlinePlayer = player, player.uniqueId , role = Role.MURABITO , camp = Camp.VILLAGER , jinin = Role.MURABITO )
                gamePlayer.resetState()
                gamePlayers[uuid] = gamePlayer

                // ─── 💡 プレイヤー個別チームの作成 & 参加 ───
                JinroTeamManager.createAndJoinPlayerTeam(player)
            }
        }

        finalSpectators.forEach { uuid ->
            val player = Bukkit.getPlayer(uuid)
            if (player != null && player.isOnline) {
                activeSpectators.add(uuid)
                // ─── 💡 観戦チームへの加入 ───
                JinroTeamManager.joinSpectatorTeam(player)
            }
        }

        // 役職配布の直後に安全チェックを実行
        JinroRoleManager.distributeRoles(gamePlayers)

        // 試合中もサイドバーで役職構成を見られるよう、実際に配られた役職で出し直す
        JinroScoreboardManager.displayGameBoard(gamePlayers.values.map { it.role })

        // 頭上のネームタグ（壁越しには見えない TextDisplay）を出す
        com.eastcompany.eastsub.jinro.manager.utils.NameTagManager.start()

        trapManager = TrapManager(plugin)
        resourceManager = ResourceManager(plugin)

        val endChecker = GameEndChecker(this)

        if (debugMode) {
            broadcastMessage(Component.text("⚠ デバッグモード中：勝敗の判定をしません（/jinro debug off で元に戻す）", NamedTextColor.YELLOW))
        }
        if (!debugMode && endChecker.isInitialStateInvalid()) {
            reset()
            broadcastMessage(
                Component.text("❌ 【ゲーム開始エラー】設定された役職のバランス、または参加人数が原因で、開始時点で終了条件を満たしているため強制終了しました。設定を見を見直してください。", NamedTextColor.RED, TextDecoration.BOLD)
            )
            reset()
            return
        }

        JinroTeleportManager.teleportPlayersToGamePositions()
        ShopManager.setupShops()
        setInventory()
        // 試合ごとのログファイルを開く（本人に見えている役職が決まった後）
        com.eastcompany.eastsub.jinro.game.GameLog.start()
        respawnResource(reset = true)

        sendRoleAssignmentTitles()

        // 役職の説明はチャットには出さない（役職本を持つとアクションバーに使い方が出て、パンチで説明を開ける）
        // 役職発表のタイトルが消えたころに、仲間がわかる役職には仲間を出す（本人に見えている役職で判定）
        object : BukkitRunnable() {
            override fun run() {
                if (!isGameRunning) return
                gamePlayers.values.forEach { gp ->
                    val player = gp.player ?: return@forEach
                    val (label, type) = when {
                        gp.jinin.camp == Camp.JINRO -> "人狼の仲間" to "jinro"
                        gp.jinin == Role.KYOUSHIN -> "人狼" to "jinro"
                        gp.jinin == Role.KYOUYUU -> "共有者の仲間" to "kyouyuu"
                        else -> return@forEach
                    }
                    val partners = com.eastcompany.eastsub.jinro.command.JinroViewPartnerCommand.partnersOf(gp, type)
                    RoleGuide.sendPartners(player, label, partners)
                }
            }
        }.runTaskLater(plugin, 100L)

        object : BukkitRunnable() {
            override fun run() {
                if (!isGameRunning) return
                JinroTimeManager.startTimer()
            }
        }.runTaskLater(plugin, 100L)
    }

    /** 資源を出す。reset = true なら全部出し直し（試合開始）、false なら今ある資源に足す（昼夜の切り替え） */
    fun respawnResource(reset: Boolean = false) {
        resourceManager?.spawnRandomResources(gamePlayers.size * plugin.configManager.gameConfig.emeraldCount, reset)
    }

    private fun setInventory() {
        val roleConfig = plugin.roleConfigManager.roleData
        val gameConfig = plugin.configManager.gameConfig

        val activeRoles = gameConfig.registeredRoles.filterValues { it > 0 }.keys

        gamePlayers.values.forEach { gPlayer ->
            val player = gPlayer.player ?: return@forEach

            player.inventory.setItem(0, ItemRegistry.get("axe")?.create())
            player.inventory.setItem(1, ItemRegistry.get("pickaxe")?.create())

            when (gPlayer.role) {
                Role.PONKOTSU -> {
                    // 魔法少女の説明は生き返った本物にだけ出すので、ポンコツは魔法少女にはなりすまさない
                    val validRoles = roleConfig.ponkotsu.selectableRoles.filter { it in activeRoles && it != Role.MAGICAL_GIRL }
                    val fakeRole = if (validRoles.isNotEmpty()) validRoles.random() else Role.MURABITO
                    gPlayer.jinin = fakeRole
                    JinroInventory().setRoleItems(gPlayer, player, fakeRole)
                }
                Role.MAGICAL_GIRL -> {
                    // 魔法少女はポンコツだと思い込むことはない（ポンコツも魔法少女だと思い込まない）
                    val validRoles = roleConfig.magicalGirl.selectableRoles.filter { it in activeRoles && it != Role.PONKOTSU }
                    val fakeRole = if (validRoles.isNotEmpty()) validRoles.random() else Role.MURABITO
                    gPlayer.jinin = fakeRole
                    JinroInventory().setRoleItems(gPlayer, player, fakeRole)
                }
                else -> {
                    gPlayer.jinin = gPlayer.role
                    JinroInventory().setRoleItems(gPlayer, player, gPlayer.role)
                }
            }

            val dummyItem = DummyItem.create()
            for (slot in 9..35) {
                player.inventory.setItem(slot, dummyItem)
            }
            // ダミー枠の1つをゲームルール表示に置き換える
            player.inventory.setItem(GameRuleItem.SLOT, GameRuleItem.create(gamePlayers.values.map { it.role }))
        }
    }

    private fun sendRoleAssignmentTitles() {
        gamePlayers.values.forEach { gPlayer ->
            val player = gPlayer.player ?: return@forEach
            showRoleTitle(player, gPlayer.jinin, gPlayer.role.camp)
        }
    }

    /**
     * 役職発表のタイトルを出す（試合開始時・怪盗で盗んだときなど）
     * @param role 画面に出す役職（本人に見えている役職）
     * @param soundCamp 効果音を決める陣営
     */
    fun showRoleTitle(player: org.bukkit.entity.Player, role: Role, soundCamp: Camp = role.camp) {
        val times = Title.Times.times(
            Duration.ofMillis(500),
            Duration.ofMillis(4000),
            Duration.ofMillis(500)
        )
        val mainTitleComponent = Component.text("\uE000").font(role_view)
        val subTitleComponent = Component.text(role.role_view).font(role_view)
        val combinedTitle = Title.title(mainTitleComponent, subTitleComponent, times)
        player.showTitle(combinedTitle)

        val soundKey = net.kyori.adventure.key.Key.key(soundCamp.soundName)
        val campSound = net.kyori.adventure.sound.Sound.sound(
            soundKey,
            net.kyori.adventure.sound.Sound.Source.MASTER,
            1.0f,
            1.0f
        )
        player.playSound(campSound)
    }

    /**
     * ゲーム終了時、または強制停止時の完全初期化リセット
     */
    /** 試合をしたマップのワールドに落ちているアイテムを、すべて消す（クエストの鮭・倒した人の持ち物など） */
    private fun clearDroppedItems() {
        val config = plugin.configManager.gameConfig
        val data = config.mapData[config.selectedMap] ?: return
        val worlds = (listOfNotNull(data.lobby?.world, data.court?.world, data.executionPlace?.world) +
            data.spawns.mapNotNull { it.world }).distinct()
        worlds.forEach { world -> world.getEntitiesByClass(org.bukkit.entity.Item::class.java).forEach { it.remove() } }
    }

    fun reset() {
        // 勝敗が決まる前に止まった場合（/jinro stop など）。勝敗決着時は endGame で先に閉じている
        com.eastcompany.eastsub.jinro.game.GameLog.end("中断（強制停止など）")
        com.eastcompany.eastsub.jinro.game.quest.QuestManager.reset()
        com.eastcompany.eastsub.jinro.game.MerosManager.reset()
        clearDroppedItems()
        currentPhase = JinroPhase.FIRST_DAY
        currentDayCount = 1

        removeGrave()

        trapManager?.clearAllTraps()
        trapManager = null

        resourceManager?.clearAllResources()
        resourceManager = null

        gamePlayers.clear()
        activeSpectators.clear()
        isGameRunning = false

        gameListener?.let { listener ->
            HandlerList.unregisterAll(listener)
            gameListener = null
        }

        resourceListener?.let { listener ->
            HandlerList.unregisterAll(listener)
            resourceListener = null
        }
        clearCache()
        com.eastcompany.eastsub.jinro.command.ComingOutCommand.clear()

        // ─── 💡 ゲーム終了時に「Jinroeast_」が含まれるチームをすべて削除 ───
        JinroTeamManager.removeAllJinroTeams()
        com.eastcompany.eastsub.jinro.manager.utils.NameTagManager.stop()

        // ショップは試合の外でも見えるように出し直す（取引は試合中だけ）
        ShopManager.setupShops()
        JinroTimeManager.stopTimer()
        // 試合が終わったら（勝敗決着・強制停止どちらでも）ワールドを朝に戻す
        JinroTimeManager.resetWorldToMorning()
        Jinro.instance.displayManager.deleteAllEntities()
        Jinro.instance.displayManager.spawnAll()
    }

    private fun broadcastMessage(component: Component) {
        for (player in Bukkit.getOnlinePlayers()) {
            player.sendMessage(component)
        }
    }

    /** 試合中に建てたお墓の場所（白い光を立ちのぼらせるため） */
    val graveLocations = mutableListOf<org.bukkit.Location>()

    /** お墓から白い光がゆっくり立ちのぼる（定期的に呼ぶ） */
    fun emitGraveParticles() {
        graveLocations.forEach { loc ->
            val world = loc.world ?: return@forEach
            val base = loc.clone().add(0.0, 0.6, 0.0)
            // 数 0 のときは offset が「動く向き」になる → 真上へゆっくり上がる
            world.spawnParticle(org.bukkit.Particle.END_ROD,
                base.clone().add((Math.random() - 0.5) * 0.4, 0.0, (Math.random() - 0.5) * 0.4), 0, 0.0, 1.0, 0.0, 0.04)
            world.spawnParticle(org.bukkit.Particle.WHITE_SMOKE, base, 1, 0.15, 0.1, 0.15, 0.01)
        }
    }

    /** チャットを空行で流す（試合の開始・終了時） */
    fun clearChat(player: org.bukkit.entity.Player) {
        player.sendMessage(Component.text("\n".repeat(20)))
    }

    fun removeGrave(){
        graveLocations.clear()
        val graveKey = NamespacedKey.fromString("werewolf:grave")
        if (graveKey != null) {
            Bukkit.getWorlds().forEach { world ->
                world.entities.forEach { entity ->
                    if (entity is org.bukkit.entity.Interaction || entity is org.bukkit.entity.ItemDisplay) {
                        if (entity.persistentDataContainer.has(graveKey, PersistentDataType.STRING)) {
                            entity.remove()
                        }
                    }
                }
            }
        }
    }

    // 🌐 ==================== 💡 外部用連携・要件メソッド ==================== 🌐

    /**
     * プレイヤーをゲームの進行途中で観戦に移行させるためのメソッド
     * (要件: プレイヤーを観戦にいれる / activeSpectatorsの同期)
     */
}