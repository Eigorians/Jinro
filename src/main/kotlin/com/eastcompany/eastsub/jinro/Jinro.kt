package com.eastcompany.eastsub.jinro

import com.eastcompany.eastsub.jinro.command.JinroDisplayCommand
import com.eastcompany.eastsub.jinro.command.JinroViewPartnerCommand
import com.eastcompany.eastsub.jinro.command.vote.VoteCommand
import com.eastcompany.eastsub.jinro.command.jinro.JinroCommand
import com.eastcompany.eastsub.jinro.command.jinroclick.JinroClickCommand
import com.eastcompany.eastsub.jinro.config.DisplayConfigManager
import com.eastcompany.eastsub.jinro.config.JinroConfigManager
import com.eastcompany.eastsub.jinro.config.RoleConfigManager
import com.eastcompany.eastsub.jinro.game.LogManager
import com.eastcompany.eastsub.jinro.item.job.SpecialItemManager
import com.eastcompany.eastsub.jinro.item.shop.CustomItemListener
import com.eastcompany.eastsub.jinro.listener.DisplayClickListener
import com.eastcompany.eastsub.jinro.listener.MapToolListener
import com.eastcompany.eastsub.jinro.listener.ResourceCleanupListener
import com.eastcompany.eastsub.jinro.listener.task.ToolParticleTask
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.TextDisplayManager
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents
import org.bukkit.GameMode
import org.bukkit.plugin.java.JavaPlugin

class Jinro : JavaPlugin() {

    lateinit var configManager: JinroConfigManager
        private set

    // ─── 💡 追加：特化型ディスプレイ管理クラス ───
    lateinit var displayConfigManager: DisplayConfigManager
        private set
    lateinit var displayManager: TextDisplayManager
        private set

    lateinit var toolParticleTask: ToolParticleTask
        private set

    lateinit var itemManager: SpecialItemManager
        private set

    lateinit var logManager: LogManager
        private set

    companion object {
        lateinit var instance: Jinro
            private set
    }

    lateinit var roleConfigManager: RoleConfigManager
        private set

    var debug = false

    override fun onEnable() {
        instance = this


        configManager = JinroConfigManager(this)

        // ディスプレイ関連の初期化
        displayConfigManager = DisplayConfigManager(this)
        displayManager = TextDisplayManager(this)

        val manager = this.lifecycleManager
        roleConfigManager = RoleConfigManager(this)
        logManager = LogManager()

        // コマンド登録 (Brigadier)
        manager.registerEventHandler(LifecycleEvents.COMMANDS) { event ->
            val commands: Commands = event.registrar()

            commands.register(JinroCommand.create().build(), "人狼ゲームのメインコマンド")
            commands.register(JinroClickCommand.create().build(), "UIクリックイベント処理用コマンド")
            commands.register(VoteCommand.create().build(), "裁判用の投票コマンド", listOf("v"))
            commands.register(JinroViewPartnerCommand.create().build(), "人狼見る")
            commands.register(com.eastcompany.eastsub.jinro.command.ComingOutCommand.create().build(), "役職をカミングアウトする")
            commands.register(com.eastcompany.eastsub.jinro.command.RoleGuideCommand.create().build(), "役職の職業の仕様の詳細を表示する")

            // ─── 💡 追加：機能を限定した専用コマンド ───
            commands.register(
                JinroDisplayCommand.create(this).build(),
                "人狼ディスプレイ管理コマンド"
            )
        }

        toolParticleTask = ToolParticleTask(this)
        toolParticleTask.runTaskTimer(this, 0L, 5L)

        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.listener.ResourcePackTracker, this)
        // 募集中・試合中に参加した人を人狼スコアボードに切り替える（サイドバー・チーム表示用）
        server.pluginManager.registerEvents(JinroScoreboardManager, this)
        // 以前メインスコアボードに作っていたサイドバー・チームを片付ける（今は人狼専用のスコアボードを使う）
        JinroScoreboardManager.cleanupMainScoreboard()
        // ショップは常に立たせておく（ワールドの読み込みを待ってから出す）
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.manager.utils.ShopManager, this)
        server.scheduler.runTask(this, Runnable { com.eastcompany.eastsub.jinro.manager.utils.ShopManager.setupShops() })
        server.pluginManager.registerEvents(MapToolListener(this), this)
        server.pluginManager.registerEvents(CustomItemListener(), this)
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.game.gimmick.StoneTablet, this)
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.game.gimmick.TrialButton, this)
        com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.start()
        com.eastcompany.eastsub.jinro.game.gimmick.Windmill.start()
        com.eastcompany.eastsub.jinro.game.gimmick.Crystal.start()
        com.eastcompany.eastsub.jinro.manager.utils.AreaHighlight.start()
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.item.shop.list.IceSwordItem, this)
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.game.quest.QuestManager, this)
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.game.quest.QuestItems, this)
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.game.quest.QuestBlocks, this)
        server.pluginManager.registerEvents(com.eastcompany.eastsub.jinro.item.other.RoleInfoBook, this)
        com.eastcompany.eastsub.jinro.item.other.RoleInfoBook.startActionBarTask(this)
        com.eastcompany.eastsub.jinro.game.MerosManager.start()
        // 読み込みのたびにリソースパックのハッシュを取り直す（パックを更新しても set し直さなくてよい）
        com.eastcompany.eastsub.jinro.command.jinro.ResourcePackCommand.refreshHash()
        // 夜の間、花の資源をキラキラ光らせる
        server.scheduler.runTaskTimer(this, Runnable {
            val gm = com.eastcompany.eastsub.jinro.manager.JinroGameManager
            if (gm.isGameRunning && gm.currentPhase == com.eastcompany.eastsub.jinro.game.JinroPhase.NIGHT) {
                gm.resourceManager?.sparkleFlowers()
            }
            // お墓から白い光を立ちのぼらせる（試合中ずっと）
            if (gm.isGameRunning) gm.emitGraveParticles()
        }, 20L, 10L)

        // 読み込まれていなかったチャンクに残ったリソースの表示を、読み込み時に消す
        val resourceCleanupListener = ResourceCleanupListener(this)
        server.pluginManager.registerEvents(resourceCleanupListener, this)
        resourceCleanupListener.sweepLoadedWorlds(this)

        // ─── 💡 追加：参加ボタンクリック監視用リスナー ───
        server.pluginManager.registerEvents(DisplayClickListener(this), this)

        itemManager = SpecialItemManager(this)
        server.pluginManager.registerEvents(itemManager, this)

        // サーバー起動時にConfigから4つのディスプレイを復元
        server.scheduler.runTask(this, Runnable {
            displayManager.spawnAll()
        })
    }

    override fun onDisable() {
        com.eastcompany.eastsub.jinro.game.gimmick.Windmill.removeAll()
        com.eastcompany.eastsub.jinro.game.gimmick.Crystal.removeAll()
        com.eastcompany.eastsub.jinro.game.gimmick.StoneTablet.removeAll()
        com.eastcompany.eastsub.jinro.game.gimmick.TrialButton.removeAll()
        // 重複防止のためワールド上のディスプレイエンティティを全削除
        if (::displayManager.isInitialized) {
            displayManager.deleteAllEntities()
        }

        val config = configManager.gameConfig
        val mapData = config.mapData[config.selectedMap]
        val lobbyLocation = mapData?.lobby

        gamePlayers.values.forEach { gPlayer ->
            val player = gPlayer.player ?: return@forEach
            lobbyLocation?.let { player.teleport(it) }
            player.gameMode = GameMode.SURVIVAL
            player.health = 20.0
            player.foodLevel = 20
            player.activePotionEffects.forEach { effect -> player.removePotionEffect(effect.type) }
            player.inventory.clear()
        }

        JinroMatchManager.reset()
        JinroGameManager.reset()

        if (::toolParticleTask.isInitialized) {
            toolParticleTask.cancel()
            toolParticleTask.clearAll()
        }
        if (::logManager.isInitialized) {
            logManager.reset()
        }
        JinroScoreboardManager.clearBoard()
    }
}