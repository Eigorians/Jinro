package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.MapData
import net.kyori.adventure.bossbar.BossBar
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.Sound
import org.bukkit.scheduler.BukkitRunnable
import java.util.*

object JinroMatchManager {
    private val plugin: Jinro get() = Jinro.instance
    private var countdownTask: BukkitRunnable? = null
    private var activeBossBar: BossBar? = null

    // announce.json を指定するフォントキー
    private val announceFont = Key.key("minecraft:announce")

    var hostUniqueId: UUID? = null
    val participants = mutableSetOf<UUID>()
    val spectators = mutableSetOf<UUID>()
    val nonParticipants = mutableSetOf<UUID>()

    /** 開始カウントダウン中か（この間はロビーの参加ボタンを隠す） */
    var isCountingDown = false
        set(value) {
            if (field == value) return
            field = value
            runCatching { com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshButtonVisibility() }
        }

    var isRecruiting = false
        // 変わったらロビーの参加／募集ボタンの表示も合わせる
        set(value) {
            if (field == value) return
            field = value
            runCatching { com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshButtonVisibility() }
        }

    fun getTotalRelevantPlayers(): Int {
        val onlineIds = Bukkit.getOnlinePlayers().map { it.uniqueId }.toSet()
        val activePlayers = onlineIds - nonParticipants
        return activePlayers.size
    }

    /**
     * 15秒のカウントダウンを開始する（事前の安全チェックとロビーテレポート含む）
     */
    fun startCountdown() {

        // 選ばれたマップが不完全なら、設定が揃っているほかのマップに切り替える（ロビー表示を出す前に決める）
        resolveStartableMap()

        plugin.displayManager.deleteAllEntities()

        val configManager = plugin.configManager
        val config = configManager.gameConfig
        val selectedMapName = config.selectedMap
        val mapData = config.mapData[selectedMapName]

        plugin.displayManager.spawnAll()

        // ─── 🛡️ マップロケーションの完全性チェック ───
        if (mapData == null || !isMapDataValid(mapData)) {
            val host = hostUniqueId?.let { Bukkit.getPlayer(it) }
            val errorMsg = Component.text("❌ マップ「$selectedMapName」の設定（ロビー、マップ範囲と基準点〔/jinro area build〕、ショップ、裁判所、処刑場）が不完全なため、ゲームを開始できません。", NamedTextColor.WHITE)

            host?.sendMessage(errorMsg) ?: Bukkit.broadcast(errorMsg)
            return
        }

        // 募集受付を終了、タスク初期化（先にカウント中にして、ボタンが「募集」に一瞬戻らないようにする）
        isCountingDown = true
        isRecruiting = false
        countdownTask?.cancel()
        clearBossBar()

        repeat(20) {
            broadcastMessage(Component.text(""))
        }

        // ─── 🚀 プレイヤーをロビーへ即座にテレポート ───
        val lobbyLocation = mapData.lobby
        if (lobbyLocation != null) {
            (participants + spectators).forEach { uuid ->
                Bukkit.getPlayer(uuid)?.teleport(lobbyLocation)
            }
        }

        // 15秒前のアナウンス
        broadcastMessage(Component.text("まもなくゲームが開始されます！ (残り 15 秒)", NamedTextColor.GREEN))

        // ボスバーを作成して表示
        val initialBarTitle = Component.text("ゲーム開始まであと ", NamedTextColor.WHITE)
            .append(Component.text("15", NamedTextColor.WHITE, TextDecoration.BOLD))
            .append(Component.text(" 秒", NamedTextColor.WHITE))

        val bossBar = BossBar.bossBar(initialBarTitle, 1.0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS)
        activeBossBar = bossBar

        for (player in Bukkit.getOnlinePlayers()) {
            if (!nonParticipants.contains(player.uniqueId)) {
                player.showBossBar(bossBar)
            }
        }
        val time = if (plugin.debug) 3 else 15


        // ─── ⏳ 15秒カウントダウンタスク開始 ───
        countdownTask = object : BukkitRunnable() {
            var timeLeft = time
            val maxTime = time

            override fun run() {
                timeLeft--

                // ボスバーの同期更新
                activeBossBar?.let { bar ->
                    val progress = (timeLeft.toFloat() / maxTime).coerceIn(0.0f, 1.0f)
                    bar.progress(progress)
                    bar.name(
                        Component.text("ゲーム開始まであと ", NamedTextColor.WHITE)
                            .append(Component.text(timeLeft, NamedTextColor.WHITE, TextDecoration.BOLD))
                            .append(Component.text(" 秒", NamedTextColor.WHITE))
                    )
                }

                // 残り3秒から大画面フォントを画面中央に叩き込む！
                when (timeLeft) {
                    3 -> {
                        sendCountdownTitle("\uE009")
                        playCountdownSound()
                    }
                    2 -> {
                        sendCountdownTitle("\uE008")
                        playCountdownSound()
                    }
                    1 -> {
                        sendCountdownTitle("\uE007")
                        playCountdownSound()
                    }
                }

                // 0秒になったら終了、GameManagerを起動！
                if (timeLeft <= 0) {
                    repeat(20) {
                        broadcastMessage(Component.text(""))
                    }
                    cancel()
                    countdownTask = null
                    clearBossBar()

                    // ✨ 💡 ここでJinroGameManagerへ参加者・観戦者リストを渡してバトンタッチ！
                    JinroGameManager.startGame(participants, spectators)
                    isCountingDown = false
                }
            }
        }
        countdownTask?.runTaskTimer(plugin, 20L, 20L)
    }

    /**
     * デバッグ用：オンラインの全員を参加者にして、カウントダウンなしで即座に開始する
     * @return 開始できたら true
     */
    fun forceStart(host: UUID?, sender: org.bukkit.command.CommandSender): Boolean {
        resolveStartableMap()
        val config = plugin.configManager.gameConfig
        val mapData = config.mapData[config.selectedMap]
        if (mapData == null || !isMapDataValid(mapData)) {
            sender.sendMessage(Component.text("❌ マップ「${config.selectedMap}」の設定（ロビー、マップ範囲と基準点〔/jinro area build〕、ショップ、裁判所、処刑場）が不完全なため、開始できません。", NamedTextColor.RED))
            return false
        }

        // 対象：実行者と同じワールドにいる、スペクテーター以外のプレイヤー
        // （コンソールから実行した場合はロビーのワールド）
        val world = (sender as? org.bukkit.entity.Player)?.world ?: mapData.lobby?.world
        if (world == null) {
            sender.sendMessage(Component.text("❌ 対象のワールドがわかりません。", NamedTextColor.RED))
            return false
        }

        reset()
        hostUniqueId = host
        world.players
            .filter { it.gameMode != org.bukkit.GameMode.SPECTATOR }
            .forEach { participants += it.uniqueId }
        if (participants.isEmpty()) {
            sender.sendMessage(Component.text("❌ ワールド「${world.name}」に、スペクテーター以外のプレイヤーがいません。", NamedTextColor.RED))
            return false
        }

        broadcastMessage(Component.text("⚡ 強制開始：ワールド「${world.name}」のスペクテーター以外の${participants.size}人を参加者として開始します。", NamedTextColor.GOLD))
        JinroGameManager.startGame(participants.toSet(), emptySet())
        return true
    }

    /**
     * 選ばれているマップで開始できないとき、開始できるほかのマップを探して切り替える。
     * どのマップもだめなら何もしない（そのあとのチェックでエラーを出す）。
     */
    private fun resolveStartableMap() {
        val manager = plugin.configManager
        val config = manager.gameConfig
        val current = config.selectedMap
        if (config.mapData[current]?.let { isMapDataValid(it, current) } == true) return

        val candidates = (config.mapList + config.mapData.keys).distinct()
        val found = candidates.firstOrNull { name -> config.mapData[name]?.let { isMapDataValid(it, name) } == true } ?: return

        config.selectedMap = found
        manager.save()
        broadcastMessage(Component.text("⚠ マップ「$current」は設定が不完全なため、開始できるマップ「$found」に切り替えました。", NamedTextColor.YELLOW))
    }

    private fun isMapDataValid(data: MapData, mapName: String = plugin.configManager.gameConfig.selectedMap): Boolean {
        return data.lobby != null &&
                (data.spawns.isNotEmpty() || com.eastcompany.eastsub.jinro.manager.utils.WalkableArea.exists(mapName)) &&
                (data.shops.isNotEmpty() || data.categoryShops.values.any { it.isNotEmpty() }) &&
                data.court != null &&
                data.executionPlace !=  null
    }

    private fun sendCountdownTitle(character: String) {
        val titleComponent = Component.text(character).font(announceFont)
        val title = Title.title(titleComponent, Component.empty())

        for (player in Bukkit.getOnlinePlayers()) {
            val uuid = player.uniqueId
            if (!nonParticipants.contains(uuid)) {
                player.showTitle(title)
            }
        }
    }

    private fun clearBossBar() {
        activeBossBar?.let { bar ->
            for (player in Bukkit.getOnlinePlayers()) {
                player.hideBossBar(bar)
            }
        }
        activeBossBar = null
    }

    fun reset() {
        countdownTask?.cancel()
        countdownTask = null
        isCountingDown = false
        clearBossBar()
        hostUniqueId = null
        participants.clear()
        spectators.clear()
        nonParticipants.clear()
        isRecruiting = false
    }

    private fun playCountdownSound() {
        for (player in Bukkit.getOnlinePlayers()) {
            if (!nonParticipants.contains(player.uniqueId)) {
                // UI_BUTTON_CLICK を 音量1.0, ピッチ1.0 で再生（お好みで BLOCK_NOTE_BLOCK_HAT などに変更も可）
                player.playSound(player.location, Sound.UI_BUTTON_CLICK, 1.0f, 1.0f)
            }
        }
    }

    private fun broadcastMessage(component: Component) {
        for (player in Bukkit.getOnlinePlayers()) {
            player.sendMessage(component)
        }
    }
}