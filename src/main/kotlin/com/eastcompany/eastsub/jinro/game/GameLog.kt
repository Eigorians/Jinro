package com.eastcompany.eastsub.jinro.game

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import java.io.BufferedWriter
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * 試合ごとのログファイル（plugins/Jinro/logs/game_年月日_時分秒.log）。
 *
 * チャット（他プラグインにキャンセルされたものも含む）・キル・スキルの使用・役職や陣営の変化・
 * 時間帯の切り替わりを、起きた順に1行ずつ書き込む。書くたびにファイルへ保存するので、
 * サーバーが落ちてもそこまでの記録は残る。
 */
object GameLog {

    private val plugin: Jinro get() = Jinro.instance
    private val fileTime = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    private val lineTime = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val shortTime = DateTimeFormatter.ofPattern("HH:mm")

    private val lock = Any()

    /** 1行分の記録（ロビーの「前回の試合ログ」の本にも使う） */
    data class Entry(val time: String, val day: Int, val phase: String, val category: String, val text: String)

    /** 今の試合（終わった後は直前の試合）の記録 */
    private val entries = mutableListOf<Entry>()

    /** 記録のコピー */
    fun entries(): List<Entry> = synchronized(lock) { entries.toList() }

    // ─── ロビーの「前回のログ」用（チャットで見せる、わかりやすい形の記録） ───
    // 時刻は出さず、「名前[役職アイコン]」の形で書く。最初の役職配布は入れない。

    data class Event(val day: Int, val phase: String, val line: net.kyori.adventure.text.Component)
    private val events = mutableListOf<Event>()

    fun events(): List<Event> = synchronized(lock) { events.toList() }

    /** 試合中だけ記録する */
    fun event(line: net.kyori.adventure.text.Component) {
        synchronized(lock) {
            if (writer == null) return
            events += Event(JinroGameManager.currentDayCount, JinroGameManager.currentPhase.phaseName, line)
        }
    }

    private val roleFont = net.kyori.adventure.key.Key.key("minecraft:role_sidebar")

    /** 役職アイコン */
    fun icon(role: Role): net.kyori.adventure.text.Component =
        net.kyori.adventure.text.Component.text(role.character).font(roleFont)
            .color(net.kyori.adventure.text.format.NamedTextColor.WHITE)

    /** 「名前[役職アイコン]」。role を省くと、その人の今の本当の役職 */
    fun who(name: String, role: Role? = null): net.kyori.adventure.text.Component {
        val r = role ?: JinroGameManager.gamePlayers.values.firstOrNull { it.name == name }?.role
        val c = net.kyori.adventure.text.Component.text()
            .append(net.kyori.adventure.text.Component.text(name, net.kyori.adventure.text.format.NamedTextColor.WHITE))
        if (r != null) c.append(icon(r))
        return c.build()
    }
    private var writer: BufferedWriter? = null
    var currentFile: File? = null
        private set

    // ─── ファイルの開始・終了 ───

    /** 試合開始時に呼ぶ。新しいログファイルを作り、参加者と初期役職を書く */
    fun start() {
        synchronized(lock) {
            close()
            entries.clear()
            events.clear()
            val dir = File(plugin.dataFolder, "logs").apply { mkdirs() }
            val file = File(dir, "game_${LocalDateTime.now().format(fileTime)}.log")
            currentFile = file
            writer = file.bufferedWriter(Charsets.UTF_8)
        }
        write("GAME", "試合開始（マップ: ${plugin.configManager.gameConfig.selectedMap} / 参加 ${JinroGameManager.gamePlayers.size}人）")
        JinroGameManager.gamePlayers.values
            .sortedBy { it.role.ordinal }
            .forEach { gp ->
                val seen = if (gp.jinin != gp.role) "（本人には ${gp.jinin.roleName}）" else ""
                write("ROLE", "${gp.name} : ${gp.role.roleName} [${gp.camp.campName}]$seen")
            }
    }

    /** 試合終了・強制停止時に呼ぶ */
    fun end(result: String) {
        if (writer == null) return
        write("GAME", "試合終了：$result")
        synchronized(lock) { close() }
    }

    private fun close() {
        runCatching { writer?.close() }
        writer = null
    }

    /**
     * 1行書く。チャットは別スレッドから来るので、同時に書かないよう排他する。
     * 試合中でない（ファイルが開いていない）ときは何もしない。
     */
    fun write(category: String, text: String) {
        synchronized(lock) {
            val w = writer ?: return
            val phase = "${JinroGameManager.currentDayCount}日目 ${JinroGameManager.currentPhase.phaseName}"
            entries += Entry(LocalDateTime.now().format(shortTime), JinroGameManager.currentDayCount,
                JinroGameManager.currentPhase.phaseName, category, text)
            // クエスト・走れメロスの出来事は、そのまま前回のログにも出す
            if (category == "QUEST" || category == "MEROS") {
                events += Event(JinroGameManager.currentDayCount, JinroGameManager.currentPhase.phaseName,
                    net.kyori.adventure.text.Component.text(text, net.kyori.adventure.text.format.NamedTextColor.GOLD))
            }
            runCatching {
                w.write("[${LocalDateTime.now().format(lineTime)}] [$phase] [$category] $text")
                w.newLine()
                w.flush()
            }.onFailure { plugin.logger.warning("ゲームログの書き込みに失敗しました: ${it.message}") }
        }
    }

    // ─── キルの記録 ───
    // スキルでのキルは health = 0 で倒すため、死亡イベントからは誰が・何で倒したかわからない。
    // 倒す直前に markKill で覚えておき、死亡イベントで取り出して書く。

    private data class PendingKill(val killer: String?, val cause: String, val tick: Int)
    private val pendingKills = mutableMapOf<UUID, PendingKill>()

    /** これから倒す人の「倒した人・原因」を覚えておく（直後の死亡イベントで使う） */
    fun markKill(victim: UUID, killer: String?, cause: String) {
        pendingKills[victim] = PendingKill(killer, cause, plugin.server.currentTick)
    }

    /** 覚えておいた原因を取り出す（数tick以内のものだけ） */
    fun takeKill(victim: UUID): Pair<String?, String>? {
        val p = pendingKills.remove(victim) ?: return null
        if (plugin.server.currentTick - p.tick > 5) return null
        return p.killer to p.cause
    }

    /** スキルでのキルの原因（markKill に渡す名前） */
    private val SKILL_KILL_CAUSES = setOf("切り裂く", "暗殺", "咆哮", "魂の強奪", "占いの呪殺", "悪の掃除")

    /** キル（倒した人がいる）・死亡（いない）を書く */
    fun writeDeath(victim: String, victimRole: Role, killer: String?, cause: String) {
        val red = net.kyori.adventure.text.format.NamedTextColor.RED
        // スキルで倒した場合は、スキルの行（結果: 倒した）に出るので、ここでは書かない
        if (killer != null && cause in SKILL_KILL_CAUSES) {
            // ファイルのログには書く
        } else event(if (killer != null) {
            net.kyori.adventure.text.Component.text().append(who(killer))
                .append(net.kyori.adventure.text.Component.text(" が ", red)).append(who(victim, victimRole))
                .append(net.kyori.adventure.text.Component.text(" を倒した（$cause）", red)).build()
        } else {
            net.kyori.adventure.text.Component.text().append(who(victim, victimRole))
                .append(net.kyori.adventure.text.Component.text(" が死亡（$cause）", red)).build()
        })
        if (killer != null) {
            write("KILL", "$killer → $victim（${victimRole.roleName}）：$cause")
        } else {
            write("DEATH", "$victim（${victimRole.roleName}）：$cause")
        }
    }
}
