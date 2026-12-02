package com.eastcompany.eastsub.jinro.game.quest

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GameLog
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.quest.list.*
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitTask
import java.time.Duration
import java.util.UUID

/**
 * ランダムクエスト。
 *
 * 昼のあいだに1回、ランダムなタイミングでクエストが1つ起きる（同時に起きるのは1つだけ）。
 * 発生時刻は「その昼の残り時間に、クエストが最後まで収まる」範囲から選ぶ。
 */
object QuestManager : Listener {

    private val plugin: Jinro get() = Jinro.instance

    /** 登録されているクエスト */
    val ALL: List<Quest> = listOf(
        AcidRainQuest,
        InventoryExchangeQuest,
        RandomTeleportQuest,
        LostBreadQuest,
        MaidoOokiniQuest,
        JobHuntQuest,
        BreadDeliveryQuest,
        CaveInQuest,
        HiddenRoomQuest,
        AppleDeliveryQuest,
        SecurityUpQuest,
        CrystalQuest,
        PhantomQuest,
        FallingSalmonQuest,
        AxolotlQuest,
        StrayWolfQuest,
        WhereIsMyWolfQuest,
    )

    private var active: Quest? = null
    private var elapsed = 0
    private var task: BukkitTask? = null
    private var bar: BossBar? = null

    /** この試合ですでに起きたクエスト（1回きりのものの判定と、連続で同じものを避けるため） */
    private val happened = mutableListOf<String>()

    /** 今日の昼に予定しているクエストの発生時刻（昼の残り秒数）。-1 = 今日は予定なし */
    private var scheduledAt = -1
    private var scheduledDay = -1

    val isActive: Boolean get() = active != null

    // ─── クエストが出したエンティティ・アイテムの目印 ───

    /** クエストが出したエンティティ（値：試合が終わるまで残すか） */
    private val spawned = mutableMapOf<UUID, Boolean>()
    private val entityKey by lazy { NamespacedKey(plugin, "quest_entity") }
    /** クエストのアイテムの種類（"fresh_apple" など） */
    val itemKey by lazy { NamespacedKey(plugin, "quest_item") }

    /**
     * クエストが出したエンティティを覚えておく。ワールドには保存しない。
     * @param untilGameEnd true ならクエストが終わっても残し、試合の終わりに消す（手懐けたオオカミなど）
     */
    fun <T : Entity> track(entity: T, untilGameEnd: Boolean = false): T {
        entity.isPersistent = false
        entity.persistentDataContainer.set(entityKey, PersistentDataType.BYTE, 1)
        spawned[entity.uniqueId] = untilGameEnd
        return entity
    }

    fun keepUntilGameEnd(entity: Entity) { if (entity.uniqueId in spawned) spawned[entity.uniqueId] = true }

    fun isQuestEntity(entity: Entity) = entity.persistentDataContainer.has(entityKey, PersistentDataType.BYTE)

    private fun removeSpawned(all: Boolean) {
        val targets = spawned.filter { all || !it.value }.keys.toList()
        targets.forEach { uuid -> Bukkit.getEntity(uuid)?.remove(); spawned.remove(uuid) }
    }

    /** アイテムにクエストの印を付ける */
    fun markItem(item: ItemStack, kind: String): ItemStack = item.apply {
        editMeta { it.persistentDataContainer.set(itemKey, PersistentDataType.STRING, kind) }
    }

    fun itemKind(item: ItemStack?): String? =
        if (item == null || !item.hasItemMeta()) null
        else item.itemMeta.persistentDataContainer.get(itemKey, PersistentDataType.STRING)

    // ─── 最大体力・移動速度などの報酬・罰（試合が終わると外す） ───

    private var modifierCount = 0
    private val modifierPrefix = "quest_bonus_"

    fun addAttributeBonus(player: Player, attribute: Attribute, amount: Double) {
        val instance = player.getAttribute(attribute) ?: return
        val key = NamespacedKey(plugin, modifierPrefix + (modifierCount++))
        instance.addModifier(AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER))
        if (attribute == Attribute.MAX_HEALTH && amount > 0) player.heal(amount)
    }

    private fun removeAttributeBonuses() {
        val attributes = listOf(Attribute.MAX_HEALTH, Attribute.MOVEMENT_SPEED)
        Bukkit.getOnlinePlayers().forEach { p ->
            attributes.forEach { attr ->
                val instance = p.getAttribute(attr) ?: return@forEach
                instance.modifiers.filter { it.key.namespace == plugin.name.lowercase() && it.key.key.startsWith(modifierPrefix) }
                    .forEach { instance.removeModifier(it) }
            }
            p.getAttribute(Attribute.MAX_HEALTH)?.let { if (p.health > it.value) p.health = it.value }
        }
    }

    // ─── 時間帯の切り替わりで起きる罰（「今夜〇〇になる」など） ───

    private val atNextNight = mutableListOf<() -> Unit>()
    private val atNextMorning = mutableListOf<() -> Unit>()

    /** 次の夜が始まって3秒後に実行する */
    fun runAtNextNight(action: () -> Unit) { atNextNight += action }
    /** 次の昼が始まったときに実行する（夜だけの罰の後片付けなど） */
    fun runAtNextMorning(action: () -> Unit) { atNextMorning += action }

    /** JinroTimeManager から、時間帯が変わったときに呼ぶ */
    fun onPhaseChanged(phase: JinroPhase) {
        if (phase == JinroPhase.NIGHT && atNextNight.isNotEmpty()) {
            val actions = atNextNight.toList()
            atNextNight.clear()
            Bukkit.getScheduler().runTaskLater(plugin, Runnable {
                if (JinroGameManager.isGameRunning) actions.forEach { it() }
            }, 60L)
        }
        if (phase == JinroPhase.DAY && atNextMorning.isNotEmpty()) {
            val actions = atNextMorning.toList()
            atNextMorning.clear()
            actions.forEach { it() }
        }
    }

    // ─── 霊界の警報：次に誰かが死んだら全員に知らせる ───

    var announceNextDeath = false

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerDeath(event: PlayerDeathEvent) {
        if (!JinroGameManager.isGameRunning) return
        StrayWolfQuest.onOwnerDeath(event.player)
        if (!announceNextDeath) return
        if (event.player.uniqueId !in JinroGameManager.gamePlayers) return
        announceNextDeath = false
        broadcast(Component.text("[システム] 死亡者が発生しました", NamedTextColor.DARK_RED))
        audience().forEach { it.playSound(Sound.sound(Key.key("minecraft:block.bell.use"), Sound.Source.MASTER, 1f, 0.5f)) }
    }

    // ─── クエストのエンティティのクリック ───

    /** クエストが終わってもクリックに反応するエンティティ（隠し部屋の氷の剣など） */
    private val clickHandlers = mutableMapOf<UUID, (Player) -> Unit>()

    fun onClick(entity: Entity, handler: (Player) -> Unit) { clickHandlers[entity.uniqueId] = handler }

    private fun handleClickHandler(player: Player, entity: Entity): Boolean {
        val handler = clickHandlers[entity.uniqueId] ?: return false
        if (player in alivePlayers()) {
            clickHandlers.remove(entity.uniqueId)
            handler(player)
        }
        return true
    }

    @EventHandler(ignoreCancelled = true)
    fun onInteractEntity(event: PlayerInteractEntityEvent) {
        if (!isQuestEntity(event.rightClicked)) return
        // オフハンドの右クリックは無視して止める。
        // メインハンドの処理（手懐けるなど）を止めると、続けてオフハンドの右クリックが来て、
        // 手懐けたばかりのオオカミをバニラの動きで「座らせて」しまい、ついて来なくなっていた
        if (event.hand != EquipmentSlot.HAND) { event.isCancelled = true; return }
        if (handleClickHandler(event.player, event.rightClicked)) { event.isCancelled = true; return }
        // 手懐けたオオカミは、飼い主なら座らせたり立たせたりできる（バニラの動き）
        val clicked = event.rightClicked
        if (clicked is org.bukkit.entity.Wolf && clicked.isTamed && clicked.owner?.uniqueId == event.player.uniqueId) return
        val quest = active
        if (quest == null) { event.isCancelled = true; return }
        if (quest.onClickEntity(event.player, event.rightClicked, attack = false)) event.isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun onAttackEntity(event: PrePlayerAttackEntityEvent) {
        if (!isQuestEntity(event.attacked)) return
        if (handleClickHandler(event.player, event.attacked)) { event.isCancelled = true; return }
        val quest = active ?: return
        if (quest.onClickEntity(event.player, event.attacked, attack = true)) event.isCancelled = true
    }

    /** クエストのモブはバニラのドロップを落とさない（必要なものは各クエストで落とす） */
    @EventHandler
    fun onEntityDeath(event: EntityDeathEvent) {
        if (!isQuestEntity(event.entity)) return
        event.drops.clear()
        event.droppedExp = 0
        active?.onEntityDeath(event.entity)
        QuestDrops.onDeath(event)
    }

    // ─── 時間の進行から呼ばれる（JinroTimeManager の1秒ごと） ───

    /**
     * @param timeLeft その時間帯の残り秒数
     * @param phaseLength その時間帯の長さ（秒）
     */
    fun onSecond(timeLeft: Int, phaseLength: Int) {
        val frequency = plugin.configManager.gameConfig.questFrequency
        if (!frequency.enabled) return
        val phase = JinroGameManager.currentPhase
        // 1日目（初日の昼）は起こさない。2日目の昼から
        if (phase != JinroPhase.DAY || JinroGameManager.currentDayCount < 2) return

        // 新しい昼になったら、その昼の発生時刻を決める
        val day = JinroGameManager.currentDayCount
        if (scheduledDay != day) {
            scheduledDay = day
            // 起きやすさの確率で、この昼にクエストを起こすか決める
            scheduledAt = if ((1..100).random() <= frequency.chance) pickStartTime(phaseLength) else -1
        }

        if (active == null && scheduledAt >= 0 && timeLeft <= scheduledAt) {
            scheduledAt = -1
            pickQuest(timeLeft)?.let { begin(it) }
        }
    }

    /** 昼の始まりから少し待ち、終わり際には起こさない */
    private fun pickStartTime(phaseLength: Int): Int {
        val latest = phaseLength - 15            // 昼が始まって15秒より後
        val earliest = 20                        // 残り20秒より前
        if (latest <= earliest) return -1
        return (earliest..latest).random()
    }

    /** 残り時間に収まるクエストからランダムに選ぶ（1回きりのものと、前回と同じものは除く） */
    private fun pickQuest(timeLeftSeconds: Int): Quest? {
        val last = happened.lastOrNull()
        val candidates = ALL.filter { q ->
            q.durationTicks / 20 <= timeLeftSeconds &&
                !(q.oncePerGame && q.id in happened) &&
                q.id != last &&
                unavailableReason(q) == null &&
                q.canStart()
        }
        return candidates.randomOrNull()
    }

    /**
     * 足りない地点（「スイッチ（2か所必要）」など）。
     * requiredPoints に同じ地点を2回書くと「2か所以上必要」という意味になる。
     */
    fun missingPoints(quest: Quest, data: com.eastcompany.eastsub.jinro.config.MapData): List<String> =
        quest.requiredPoints.groupingBy { it }.eachCount().mapNotNull { (point, need) ->
            // 地上は、到達可能マップがあれば足りている扱い
            val have = if (point == QuestPoint.GROUND && com.eastcompany.eastsub.jinro.manager.utils.WalkableArea.exists(plugin.configManager.gameConfig.selectedMap)) Int.MAX_VALUE
                else point.of(data).size
            when {
                have >= need -> null
                point == QuestPoint.GROUND -> "地上（マップ範囲と基準点を登録して /jinro area build）"
                need == 1 -> point.label
                else -> "${point.label}（${need}か所必要・今${have}か所）"
            }
        }

    /** 今のマップで起こせない理由（起こせるなら null） */
    fun unavailableReason(quest: Quest, mapName: String = plugin.configManager.gameConfig.selectedMap): String? {
        val data = plugin.configManager.gameConfig.mapData[mapName] ?: return "マップのデータがありません"
        val missing = missingPoints(quest, data)
        if (missing.isNotEmpty()) return "地点が未設定: " + missing.joinToString("・")
        if (quest.id in data.disabledQuests) return "このマップではオフ"
        return null
    }

    /** 今起きているクエスト */
    val current: Quest? get() = active

    /** デバッグ用：今のクエストをすぐ終わらせる（時間切れと同じ扱い） */
    fun finishNow(): Boolean {
        if (active == null) return false
        finishActive()
        return true
    }

    /**
     * お嬢様のスキル：今のクエストを取りやめにする。
     * 終わりの処理（報酬・罰・ショップの変化など）はせず、出したものを片付けるだけ。
     * @return クエストが起きていなければ false
     */
    val OJOSAMA_MESSAGE: Component = Component.text("お嬢様の鶴の一声でクエストが完了した。", NamedTextColor.WHITE)
    val OJOSAMA_SOUND: Sound = Sound.sound(Key.key("minecraft:whistle"), Sound.Source.MASTER, 1f, 1f)

    fun cancelByOjousama(): Boolean {
        val quest = active ?: return false
        quest.cleanup()
        removeSpawned(all = false)

        // 元のデータパックと同じ知らせ方（チャットと笛の音。タイトルは出さない）
        audience().forEach {
            it.sendMessage(OJOSAMA_MESSAGE)
            it.playSound(OJOSAMA_SOUND)
        }
        GameLog.write("QUEST", "クエスト中止（お嬢様）：${quest.title}")
        clearRunning()
        return true
    }

    // ─── 開始・終了 ───

    /** クエストを始める（GM が手動で起こすときにも使う） */
    fun begin(quest: Quest) {
        stopActive()
        active = quest
        elapsed = 0
        happened += quest.id

        announceStart(quest)
        GameLog.write("QUEST", "クエスト発生：${quest.title}")
        quest.begin()

        // 長いクエストは専用のボスバーで残り時間を見せる
        if (quest.durationTicks >= 200) {
            bar = Bukkit.createBossBar("クエスト: ${quest.title}",
                if (quest.type == QuestType.DISRUPT) BarColor.RED else BarColor.GREEN, BarStyle.SEGMENTED_10)
            audience().forEach { bar?.addPlayer(it) }
        }

        task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 1L, 1L)
    }

    private fun tick() {
        val quest = active ?: return stopActive()
        if (!JinroGameManager.isGameRunning) return reset()

        elapsed++
        bar?.progress = (1.0 - elapsed.toDouble() / quest.durationTicks).coerceIn(0.0, 1.0)

        val keepGoing = quest.tick(elapsed)
        if (!keepGoing || elapsed >= quest.durationTicks) {
            finishActive()
        }
    }

    private fun finishActive() {
        val quest = active ?: return
        val message = quest.finish()
        val outcome = quest.outcome
        quest.cleanup()
        removeSpawned(all = false)

        outcome.titleText?.let { text ->
            // 元のデータパックと同じタイトル画像と効果音（asset/title/quest/clear・failed）
            val cleared = outcome == QuestOutcome.CLEARED
            val title = Title.title(announce(if (cleared) TITLE_CLEAR else TITLE_FAILED), Component.empty())
            val sound = Sound.sound(Key.key(if (cleared) "minecraft:ui.toast.in" else "minecraft:ui.toast.out"), Sound.Source.MASTER, 1f, 1f)
            audience().forEach { it.showTitle(title); it.playSound(sound) }
        }
        if (message != null) {
            broadcast(Component.text("[システム] ${outcome.chatLabel}: ", outcome.color)
                .append(Component.text(message, NamedTextColor.WHITE)))
        }
        GameLog.write("QUEST", "${outcome.chatLabel}：${quest.title}${message?.let { "（$it）" } ?: ""}")
        clearRunning()
    }

    private fun stopActive() {
        active?.cleanup()
        removeSpawned(all = false)
        clearRunning()
    }

    private fun clearRunning() {
        task?.cancel()
        task = null
        bar?.removeAll()
        bar = null
        active = null
        elapsed = 0
    }

    /** 試合の終了・停止時に呼ぶ */
    fun reset() {
        stopActive()
        removeSpawned(all = true)
        // 前回の起動で残ったものなども消す
        Bukkit.getWorlds().forEach { w -> w.entities.filter { isQuestEntity(it) }.forEach { it.remove() } }
        removeAttributeBonuses()
        QuestCleanup.afterGame()
        clickHandlers.clear()
        QuestBlocks.restoreAll()
        CaveInQuest.resetCollapsed()
        StrayWolfQuest.resetWolves()
        HiddenRoomQuest.resetOpened()
        happened.clear()
        atNextNight.clear()
        atNextMorning.forEach { runCatching { it() } }
        atNextMorning.clear()
        announceNextDeath = false
        scheduledAt = -1
        scheduledDay = -1
    }

    // ─── 表示 ───

    // ─── タイトル画像（リソースパックの announce フォント。'=' と '-' は位置合わせ用の空白） ───
    private const val TITLE_START_WOLF = "=a-b-c-d-e-f-g-="
    private const val TITLE_START_VILLAGER = "=h-i-j-k-l-m-n-="
    private const val TITLE_CLEAR = "=o-p-q-r-s-t-u-="
    private const val TITLE_FAILED = "=v-w-x-y-z-0-1-="
    private val announceFont = Key.key("minecraft:announce")

    private fun announce(text: String): Component =
        // 色を付けると画像が暗くなる（文字色が掛け合わされる）ので白（元の色のまま）にする
        Component.text(text, NamedTextColor.WHITE).font(announceFont)

    private fun announceStart(quest: Quest) {
        // 元のデータパックと同じタイトル画像（announce フォント）と効果音
        // 妨害クエスト＝人狼側の画像（asset/title/quest/start_wolf）、通常クエスト＝村人側の画像（start_villager）
        val title = Title.title(
            announce(if (quest.type == QuestType.DISRUPT) TITLE_START_WOLF else TITLE_START_VILLAGER),
            Component.empty()
        )
        val sound = Sound.sound(Key.key("minecraft:quest_start"), Sound.Source.MASTER, 1f, 1f)

        fun line(label: String, text: String) =
            Component.text("  $label: ", NamedTextColor.GRAY).append(Component.text(text, NamedTextColor.WHITE))

        val chat = Component.text()
            .append(Component.text("[システム] クエスト発生: ", NamedTextColor.GOLD))
            .append(Component.text("【${quest.type.label}】", quest.type.color))
            .append(Component.text(quest.title, NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
            .append(Component.newline()).append(Component.text("  ${quest.startMessage}", NamedTextColor.YELLOW))
            .append(Component.newline()).append(line("目標", quest.goal))
            .append(Component.newline()).append(line("報酬", quest.reward))
            .append(Component.newline()).append(line("失敗", quest.failure))
            .build()

        audience().forEach {
            it.showTitle(title)
            it.playSound(sound)
            it.sendMessage(chat)
        }
    }

    fun broadcast(message: Component) = audience().forEach { it.sendMessage(message) }

    /** 試合に関係する全員（観戦者も含む） */
    fun audience(): List<Player> =
        (JinroGameManager.gamePlayers.values.mapNotNull { it.player } +
            JinroMatchManager.nonParticipants.mapNotNull { Bukkit.getPlayer(it) }).distinct()

    /** クエストの対象になる、生きている参加者 */
    fun alivePlayers(): List<Player> = JinroGameManager.gamePlayers.values
        .filter { it.isAlive && it.uuid !in JinroMatchManager.nonParticipants }
        .mapNotNull { it.player }
        .filter { it.isOnline && !it.isDead && it.gameMode != GameMode.SPECTATOR }

    /** 人狼側（人狼陣営・狂人陣営）か */
    fun isWolfSide(player: Player): Boolean {
        val camp = JinroGameManager.gamePlayers[player.uniqueId]?.camp ?: return false
        return camp == Camp.JINRO || camp == Camp.KYOJIN
    }
}
