package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.*
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.game.Camp
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit

object DisplayManager {
    private val plugin: Jinro get() = Jinro.instance
    private val sidebarFont = Key.key("minecraft:role_sidebar")

    // 前回の試合結果。サーバー再起動までは保持する
    private var lastWinner: Component? = null
    private var lastReport: Component? = null
    /** 前回の試合の出来事（チャット・スキル・キル・クエストなど） */
    private var lastEvents: List<com.eastcompany.eastsub.jinro.game.GameLog.Event> = emptyList()

    /** 前回のログがあるか */
    fun hasLastResult(): Boolean = lastReport != null

    private fun header(text: String): Component =
        Component.text(text, NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true)

    /** すべてのテキストディスプレイを最新の状態にする */
    fun refreshAll() {
        refreshStatusDisplay()
        refreshSettingsDisplay()
        refreshLogDisplay()
    }

    /**
     * ボタンは試合前だけ表示する。
     * 募集中なら「参加」ボタン、まだ募集していなければ「募集」ボタンになる
     */
    fun refreshButtonVisibility() {
        // ゲーム中・開始カウントダウン中は隠す
        val running = JinroGameManager.isGameRunning || JinroMatchManager.isCountingDown
        plugin.displayManager.setDisplayVisible(DisplayConfigManager.BUTTON, !running)
        if (running) return
        val text = if (JinroMatchManager.isRecruiting) {
            Component.text()
                .append(Component.text("▶ クリックで参加 ◀", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true))
                .append(Component.newline())
                .append(Component.text("右クリック", NamedTextColor.GRAY))
                .build()
        } else {
            Component.text()
                .append(Component.text("▶ クリックで募集 ◀", NamedTextColor.AQUA).decoration(TextDecoration.BOLD, true))
                .append(Component.newline())
                .append(Component.text("右クリックで参加者の募集を始める", NamedTextColor.GRAY))
                .build()
        }
        plugin.displayManager.updateDisplayText(DisplayConfigManager.BUTTON, text)
    }

    // --- プレイヤー一覧 ---
    fun refreshStatusDisplay() {
        // 募集の状態が変わったタイミングで呼ばれるので、参加ボタンの表示もここで合わせる
        refreshButtonVisibility()

        val root = Component.text()
        root.append(header("プレイヤー一覧")).append(Component.newline())

        // 募集・試合の状態
        val (stateText, stateColor) = when {
            JinroGameManager.isGameRunning -> "試合中" to NamedTextColor.RED
            JinroMatchManager.isRecruiting -> "参加募集中" to NamedTextColor.GREEN
            else -> "募集していません" to NamedTextColor.GRAY
        }
        root.append(Component.text(stateText, stateColor)).append(Component.newline())

        data class Entry(val order: Int, val label: String, val color: NamedTextColor, val name: String)

        val entries = Bukkit.getOnlinePlayers().map { player ->
            val uuid = player.uniqueId
            when {
                JinroMatchManager.participants.contains(uuid) -> Entry(0, "参加", NamedTextColor.GREEN, player.name)
                JinroMatchManager.spectators.contains(uuid) -> Entry(1, "観戦", NamedTextColor.AQUA, player.name)
                JinroMatchManager.nonParticipants.contains(uuid) -> Entry(3, "不参加", NamedTextColor.DARK_GRAY, player.name)
                else -> Entry(2, "未選択", NamedTextColor.GRAY, player.name)
            }
        }.sortedWith(compareBy({ it.order }, { it.name.lowercase() }))

        // 人数のまとめ
        val joinCount = entries.count { it.order == 0 }
        val watchCount = entries.count { it.order == 1 }
        root.append(Component.text("参加 ${joinCount}人", NamedTextColor.GREEN))
            .append(Component.text("  /  ", NamedTextColor.DARK_GRAY))
            .append(Component.text("観戦 ${watchCount}人", NamedTextColor.AQUA))
            .append(Component.newline()).append(Component.newline())

        if (entries.isEmpty()) {
            root.append(Component.text("誰もいません", NamedTextColor.GRAY))
        } else {
            entries.forEachIndexed { index, e ->
                root.append(Component.text("[${e.label}] ", e.color))
                    .append(Component.text(e.name, NamedTextColor.WHITE))
                if (index < entries.size - 1) root.append(Component.newline())
            }
        }

        plugin.displayManager.updateDisplayText("status", root.build())
    }

    // --- 設定一覧 ---
    fun refreshSettingsDisplay() {
        val config = plugin.configManager.gameConfig
        val root = Component.text()

        // 値の色：初期値のままなら白、変えていたら黄色（設定ウィンドウと同じく、変えた所がわかるように）
        val defaults = com.eastcompany.eastsub.jinro.config.JinroGameConfig()

        root.append(header("時間設定")).append(Component.newline())
        root.append(line("初日の昼", "${config.firstDayTime}秒", config.firstDayTime == defaults.firstDayTime))
        root.append(line("昼", "${config.dayTime}秒", config.dayTime == defaults.dayTime))
        root.append(line("夜", "${config.nightTime}秒", config.nightTime == defaults.nightTime)).append(Component.newline())

        root.append(header("ルール設定")).append(Component.newline())
        val werewolfText = if (config.fixedWerewolfCount == -1) "1/3" else "なし"
        root.append(line("人狼人数", werewolfText, config.fixedWerewolfCount == defaults.fixedWerewolfCount))
        root.append(line("エメラルド", "${config.emeraldCount}個 / 人", config.emeraldCount == defaults.emeraldCount))
        root.append(line("マップ", config.selectedMap, config.selectedMap == defaults.selectedMap))
        val changedPrices = config.shopPrices.count { (key, price) -> config.defaultShopPrices[key]?.let { it != price } == true }
        root.append(line("ショップ", if (changedPrices == 0) "初期の値段" else "${changedPrices}品目の値段を変更", changedPrices == 0))
        root.append(Component.newline())

        root.append(header("クエスト設定")).append(Component.newline())
        val frequency = config.questFrequency
        root.append(line("起きやすさ", frequency.label, frequency == defaults.questFrequency))
        if (frequency.enabled) {
            // このマップで起きるクエスト（オンにしていて、地点もそろっているもの）
            val quests = com.eastcompany.eastsub.jinro.game.quest.QuestManager.ALL
            val available = quests.count { com.eastcompany.eastsub.jinro.game.quest.QuestManager.unavailableReason(it) == null }
            val disabled = config.mapData[config.selectedMap]?.disabledQuests?.size ?: 0
            root.append(line("起きるクエスト", "${available} / ${quests.size}種類", disabled == 0 && available == quests.size))
        }

        plugin.displayManager.updateDisplayText(DisplayConfigManager.SETTINGS, root.build())

        // 設定が変わると役職の表示も変わりうるので、役職設定も一緒に更新する
        refreshRoleDisplay()
    }

    // --- 役職設定 ---
    fun refreshRoleDisplay() {
        val config = plugin.configManager.gameConfig
        val root = Component.text()

        // 役職は定義順に並べ、詳細設定のない役職もアイコンと人数を出す
        val activeRoles = Role.entries.filter { (config.registeredRoles[it] ?: 0) > 0 }
        val total = activeRoles.sumOf { config.registeredRoles[it] ?: 0 }
        root.append(header("役職設定")).append(Component.text("  計${total}人", NamedTextColor.WHITE)).append(Component.newline())

        if (activeRoles.isEmpty()) {
            root.append(Component.text("設定なし", NamedTextColor.WHITE))
        } else {
            activeRoles.forEach { role ->
                val count = config.registeredRoles[role] ?: 0
                root.append(Component.text(role.character).font(sidebarFont))
                    .append(Component.text(" ${role.roleName} ×${count}", NamedTextColor.WHITE))
                    .append(Component.newline())
                getRoleDetails(role)?.let { root.append(it) }
            }
        }

        plugin.displayManager.updateDisplayText(DisplayConfigManager.ROLES, root.build())
    }

    /** 「項目: 値」の1行。isDefault が false（初期値から変えている）なら値を黄色にする */
    private fun line(label: String, value: String, isDefault: Boolean = true): Component =
        Component.text()
            .append(Component.text("$label: ", NamedTextColor.GRAY))
            .append(Component.text(value, if (isDefault) NamedTextColor.WHITE else NamedTextColor.YELLOW))
            .append(Component.newline())
            .build()

    // --- 前回の結果 ---
    fun recordGameResult(winner: Camp?, report: Component, bonusWinners: List<String> = emptyList()) {
        val base = when (winner) {
            null, Camp.DRAW -> Component.text("引き分け", NamedTextColor.GRAY)
            else -> Component.text("${winner.campName}の勝利", NamedTextColor.YELLOW)
        }
        // 追加勝利（生き残ったお嬢様）
        val winnerText = if (bonusWinners.isEmpty()) base
            else base.append(Component.text(" ＋ ${bonusWinners.joinToString("・")}", NamedTextColor.LIGHT_PURPLE))
        lastWinner = winnerText
        lastReport = report
        lastEvents = com.eastcompany.eastsub.jinro.game.GameLog.events()
        refreshLogDisplay()
    }

    /** 前回のログのパネル。ログがないときは隠す */
    fun refreshLogDisplay() {
        val winner = lastWinner
        if (lastReport == null || winner == null) {
            plugin.displayManager.setDisplayVisible(DisplayConfigManager.LOG, false)
            return
        }
        val text = Component.text()
            .append(header("前回の結果")).append(Component.newline())
            .append(winner).append(Component.newline())
            .append(Component.text("▶ クリックでログを見る", NamedTextColor.AQUA))
            .build()
        plugin.displayManager.updateDisplayText(DisplayConfigManager.LOG, text)
        plugin.displayManager.setDisplayVisible(DisplayConfigManager.LOG, true)
    }

    /** 前回のログを本にして渡す */
    /** 前回の試合ログの本の印（捨てたら消すため） */
    val LOG_BOOK_KEY by lazy { org.bukkit.NamespacedKey(Jinro.instance, "log_book") }

    fun isLogBook(item: org.bukkit.inventory.ItemStack?): Boolean =
        item != null && item.hasItemMeta() &&
            item.itemMeta.persistentDataContainer.has(LOG_BOOK_KEY, org.bukkit.persistence.PersistentDataType.BYTE)

    /**
     * 前回の試合のログをチャットに出す（本では文字が入りきらないため）。
     * 時刻は出さず、時間帯ごとに「名前[役職]」の形で並べる。最初の役職配布は出さない。
     */
    fun showLog(player: org.bukkit.entity.Player) {
        val winner = lastWinner
        if (winner == null) {
            player.sendMessage(Component.text("まだ試合のログがありません。", NamedTextColor.GRAY))
            return
        }
        val line = Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)
        player.sendMessage(line)
        player.sendMessage(Component.text().append(header("前回の結果")).append(Component.text("  ")).append(winner).build())
        var lastPhase = ""
        for (e in lastEvents) {
            val phase = "${e.day}日目 ${e.phase}"
            if (phase != lastPhase) {
                lastPhase = phase
                player.sendMessage(Component.text("― $phase ―", NamedTextColor.YELLOW))
            }
            player.sendMessage(e.line)
        }
        if (lastEvents.isEmpty()) player.sendMessage(Component.text("記録された出来事はありません。", NamedTextColor.GRAY))
        player.sendMessage(line)
    }

    fun giveLogBook(player: org.bukkit.entity.Player) {
        val report = lastReport
        if (report == null) {
            player.sendMessage(Component.text("まだ試合のログがありません。", NamedTextColor.GRAY))
            return
        }
        val pages = mutableListOf<Component>()
        lastWinner?.let { pages += paginate(Component.text().append(header("前回の結果")).append(Component.newline()).append(it).build()) }
        pages += paginate(report)

        val book = org.bukkit.inventory.ItemStack(org.bukkit.Material.WRITTEN_BOOK)
        val meta = book.itemMeta as org.bukkit.inventory.meta.BookMeta
        meta.title(Component.text("前回の試合ログ"))
        meta.author(Component.text("Jinro"))
        meta.addPages(*pages.toTypedArray())
        meta.persistentDataContainer.set(LOG_BOOK_KEY, org.bukkit.persistence.PersistentDataType.BYTE, 1)
        book.itemMeta = meta

        val leftover = player.inventory.addItem(book)
        leftover.values.forEach { player.world.dropItemNaturally(player.location, it) }
        player.sendMessage(Component.text("前回の試合ログを受け取りました。", NamedTextColor.GREEN))
    }

    /**
     * 試合の出来事を、時間帯ごとの見出しをつけて並べる。
     * 種類ごとに色を変える（会話＝黒、スキル＝青、死亡＝赤、クエスト＝金、役職・陣営の変化＝紫）
     */
    private fun timelineText(entries: List<com.eastcompany.eastsub.jinro.game.GameLog.Entry>): Component {
        val text = Component.text()
            .append(header("試合の記録"))
        var lastPhase = ""
        for (e in entries) {
            if (e.category == "PHASE" || e.category == "GAME") continue
            val phase = "${e.day}日目 ${e.phase}"
            if (phase != lastPhase) {
                lastPhase = phase
                text.append(Component.newline()).append(Component.text("― $phase ―", NamedTextColor.DARK_GRAY))
            }
            val (label, color) = when (e.category) {
                "CHAT" -> "" to NamedTextColor.BLACK
                "SKILL" -> "[スキル] " to NamedTextColor.DARK_BLUE
                "KILL", "DEATH" -> "[死亡] " to NamedTextColor.DARK_RED
                "QUEST" -> "[クエスト] " to NamedTextColor.GOLD
                "ROLE", "CAMP" -> "[変化] " to NamedTextColor.DARK_PURPLE
                else -> "" to NamedTextColor.DARK_GREEN
            }
            text.append(Component.newline())
                .append(Component.text("${e.time} ", NamedTextColor.GRAY))
                .append(Component.text(label + e.text, color))
        }
        return text.build()
    }

    /**
     * 長いログを本のページに分ける。色とフォント（役職アイコン）は残す（クリック・ホバーは本では使えないので落とす）。
     * 以前は § 付きの文字列に変換して分けていたため、フォントが消えて役職アイコンが □ になっていた。
     * 1ページに入る行数は折り返しを含めて約14行なので、余裕を見て12行で区切る。
     */
    private fun paginate(report: Component): List<Component> {
        val lines = splitLines(report)
        val pages = mutableListOf<Component>()
        var current = mutableListOf<Component>()
        var used = 0
        val charsPerLine = 12 // 1行あたりの文字数（全角で約12文字）
        val plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
        fun flush() {
            if (current.isEmpty()) return
            pages += Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), current)
            current = mutableListOf()
            used = 0
        }
        for (line in lines) {
            val height = maxOf(1, (plain.serialize(line).length + charsPerLine - 1) / charsPerLine)
            if (used + height > 12) flush()
            current += line
            used += height
        }
        flush()
        // 末尾の空行だけのページは出さない
        return pages.filter { plain.serialize(it).isNotBlank() }.ifEmpty { listOf(Component.empty()) }
    }

    /**
     * 本のページ（明るい紙）で読めるように色を変える。
     * チャット用の白・黄色などの明るい色は紙の上では見えないので、濃い色にする。
     * 役職アイコン（フォントの画像）は色が掛かると黒くなるので、白（元の色のまま）にする。
     */
    private fun forBook(style: net.kyori.adventure.text.format.Style): net.kyori.adventure.text.format.Style {
        val font = style.font()
        if (font != null && font.asString() != "minecraft:default") return style.color(NamedTextColor.WHITE)
        val dark = when (style.color()) {
            NamedTextColor.WHITE, null -> NamedTextColor.BLACK
            NamedTextColor.YELLOW -> NamedTextColor.GOLD
            NamedTextColor.GREEN -> NamedTextColor.DARK_GREEN
            NamedTextColor.AQUA -> NamedTextColor.DARK_AQUA
            NamedTextColor.RED -> NamedTextColor.DARK_RED
            NamedTextColor.LIGHT_PURPLE -> NamedTextColor.DARK_PURPLE
            NamedTextColor.GRAY -> NamedTextColor.DARK_GRAY
            else -> style.color()
        }
        return style.color(dark)
    }

    /** コンポーネントを改行ごとに分ける（各部分の色・フォントなどの見た目はそのまま残す） */
    private fun splitLines(root: Component): List<Component> {
        val lines = mutableListOf<MutableList<Component>>(mutableListOf())
        fun walk(c: Component, parentStyle: net.kyori.adventure.text.format.Style) {
            val style = parentStyle.merge(c.style())
                .clickEvent(null).hoverEvent(null) // 本ではクリック・ホバーは使わない
            if (c is net.kyori.adventure.text.TextComponent) {
                val parts = c.content().split('\n')
                parts.forEachIndexed { i, part ->
                    if (i > 0) lines += mutableListOf<Component>()
                    if (part.isNotEmpty()) lines.last() += Component.text(part, forBook(style))
                }
            } else if (c.children().isEmpty()) {
                // 文字以外（翻訳文など）はそのまま入れる
                lines.last() += c.style(style).children(emptyList())
            }
            c.children().forEach { walk(it, style) }
        }
        walk(root, net.kyori.adventure.text.format.Style.empty())
        return lines.map { parts -> Component.text().append(parts).build() }
    }

    private fun getRoleDetails(role: Role): Component? {
        val c = role.config
        // 1行分： 「項目: 値」を並べる。項目は白、値（設定で変えられる所）は水色
        fun row(vararg items: Pair<String, String>): Component {
            val line = Component.text().append(Component.text(" "))
            items.forEachIndexed { index, (label, value) ->
                if (index > 0) line.append(Component.text("  "))
                line.append(Component.text("$label: ", NamedTextColor.WHITE))
                line.append(Component.text(value, NamedTextColor.AQUA))
            }
            return line.append(Component.newline()).build()
        }
        fun uses(v: Int) = formatValue("回数", v, "回")
        fun onOff(v: Boolean) = if (v) "有効" else "無効"

        return when (c) {
            is JinroConfig -> Component.text()
                .append(row("切り裂き回復" to "${c.slashDays}日", "回数" to uses(c.slashMax)))
                .append(row("咆哮回復" to "${c.roarSeconds}秒", "回数" to uses(c.roarMax)))
                .build()
            is AssassinConfig -> row("切り裂き回復" to "${c.slashDays}日", "回数" to uses(c.slashMax))
            is ShufflerConfig -> Component.text()
                .append(row("切り裂き回復" to "${c.slashDays}日", "回数" to uses(c.slashMax)))
                .append(row("シャッフル時間" to "${c.shuffleSeconds}秒", "回数" to uses(c.shuffleMax)))
                .build()
            is TrapperConfig -> row("落とし穴時間" to "${c.pitfallSeconds}秒", "回数" to uses(c.pitfallMax), "同時設置" to "${c.maxSimultaneous}個")
            is UranaiConfig -> row("回復日数" to "${c.cooldownDays}日", "最大回数" to uses(c.maxUses))
            is ReinouConfig -> row("回復日数" to "${c.cooldownDays}日", "最大回数" to uses(c.maxUses))
            is ShamanConfig -> row("回復日数" to "${c.cooldownDays}日", "最大回数" to uses(c.maxUses))
            is KishiConfig -> row("回復日数" to "${c.cooldownDays}日", "最大回数" to uses(c.maxUses))
            is SoujiyaConfig -> row("回復日数" to "${c.cooldownDays}日", "最大回数" to uses(c.maxUses))
            is SaibanConfig -> row("裁判時間" to "${c.durationSeconds}秒", "吊りスキップ" to (if (c.skipHanging) "ON" else "OFF"))
            is PonkotsuConfig -> row("人狼役職抜き" to onOff(c.isWerewolfRole))
            is MagicalGirlConfig -> row("ダミー役職" to onOff(c.isDummyRole))
            else -> null
        }
    }

    private fun formatValue(label: String, value: Int, unit: String): String {
        return if (label.contains("回数") && value == 0) "無限" else "$value$unit"
    }
}