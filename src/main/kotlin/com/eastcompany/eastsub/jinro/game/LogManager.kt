package com.eastcompany.eastsub.jinro.game

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.logger.slf4j.ComponentLogger.logger
import java.time.LocalDateTime
import java.util.Collections

class LogManager {
    // スレッドセーフなコレクションを使用
    private val initialRoles = Collections.synchronizedMap(mutableMapOf<String, Role>())
    private val roleChangeLogs = Collections.synchronizedList(mutableListOf<RoleChangeLog>())
    private val campChangeLogs = Collections.synchronizedList(mutableListOf<CampChangeLog>())
    private val logger = Jinro.instance.logger

    // 追加されたログ用リスト
    private val chatLogs = Collections.synchronizedList(mutableListOf<ChatLog>())
    private val skillLogs = Collections.synchronizedList(mutableListOf<SkillUsageLog>())

    private val sidebarFont = Key.key("minecraft:role_sidebar")

    fun registerInitialRole(playerName: String, role: Role) { initialRoles[playerName] = role }
    private fun debugLog(message: String) {
        if (Jinro.instance.debug) {
            logger.info("[DEBUG] $message")
        }
    }

    // 各メソッドでの利用例
    fun addCampChange(log: CampChangeLog) {
        debugLog("Camp Changed: ${log.player} by ${log.executor ?: "SYSTEM"} (Reason: ${log.reason.description})")
        campChangeLogs.add(log.copy(timestamp = LocalDateTime.now()))
        GameLog.write("CAMP", "${log.player} の陣営が変化：${log.reason.description}（実行: ${log.executor ?: "システム"}）")
    }

    fun addChat(playerName: String, content: Component, team: TeamType) {
        chatLogs.add(ChatLog(playerName, content, team , LocalDateTime.now()))
    }

    fun addRoleChange(log: RoleChangeLog) {
        debugLog("Role Changed: ${log.player} by ${log.executor ?: "SYSTEM"} (Reason: ${log.reason.description})")
        roleChangeLogs.add(log.copy(timestamp = LocalDateTime.now()))
        GameLog.write("ROLE", "${log.player} の役職が変化：${log.reason.description}（実行: ${log.executor ?: "システム"}）")
    }

    /** @param skillName スキルの名前（「切り裂く」など）。省くとその役職のスキル名 */
    fun addSkillUsage(playerName: String, targetName: String, role: Role, skillName: String? = null) {
        debugLog("Skill Used: $playerName -> $targetName (Role: ${role.roleName})")
        skillLogs.add(SkillUsageLog(playerName, targetName, role))

        // 使った人の本当の役職と違えば（ポンコツ・生き返る前の魔法少女）、偽物のスキルだとわかるように書く
        val user = com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers.values.firstOrNull { it.name == playerName }
        val fake = if (user != null && user.role != role) "（偽物：本当は ${user.role.roleName}）" else ""
        GameLog.write("SKILL", "$playerName が ${role.roleName}のスキル → $targetName$fake")
        logSkillEvent(playerName, targetName, role, skillName ?: runCatching { role.specialItemFactory().displayName }.getOrDefault(role.roleName))
    }

    /**
     * 前回のログ用：「名前[使ったスキルの役職] → 名前[相手の役職]」と「結果: 〜」。
     * 結果（倒せたかなど）はスキルの処理が終わってから決まるので、少し待ってから書く。
     */
    private fun logSkillEvent(playerName: String, targetName: String, role: Role, skillName: String) {
        val players = com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers.values
        val user = players.firstOrNull { it.name == playerName }
        val target = players.firstOrNull { it.name == targetName }
        val targetRoleBefore = target?.role
        val targetAliveBefore = target?.isAlive ?: false
        val userAliveBefore = user?.isAlive ?: false
        // 偽物かどうかは使った瞬間の役職で決める（怪盗は盗んだ直後に役職が変わるため、後で見ると偽物に見えてしまう）
        val userRoleBefore = user?.role
        val fake = userRoleBefore != null && userRoleBefore != role

        org.bukkit.Bukkit.getScheduler().runTaskLater(Jinro.instance, Runnable {
            val killed = target != null && targetAliveBefore && !target.isAlive
            val result: String = when {
                fake -> "偽物のスキルなので効果なし（本当は ${userRoleBefore!!.roleName}）"
                else -> when (role) {
                    Role.JINRO, Role.ASSASSIN, Role.SHUFFLER, Role.GRIM_REAPER ->
                        if (killed) "倒した" else if (target == null) "使用した" else "倒せなかった（護衛・妖狐など）"
                    Role.SOUJIYA -> when {
                        killed -> "人狼を掃除した"
                        user != null && userAliveBefore && !user.isAlive -> "相手は人狼ではなく、自分が死んだ"
                        else -> "効果なし"
                    }
                    Role.URANAI -> when {
                        target == null -> "占った"
                        killed -> "妖狐を呪殺した"
                        targetRoleBefore?.camp == Camp.JINRO -> "人狼だった"
                        else -> "人狼ではなかった"
                    }
                    Role.REINOU -> if (targetRoleBefore?.camp == Camp.JINRO) "人狼だった" else "人狼ではなかった"
                    Role.SHAMAN -> "役職は ${targetRoleBefore?.roleName ?: "不明"}"
                    Role.KISHI -> "護衛した"
                    Role.KAITOU -> "役職を盗んだ（${user?.role?.roleName ?: "?"} になった）"
                    Role.CUPID -> "恋人にした"
                    Role.SAIBAN -> "裁判官の後任に指名した"
                    Role.FOX -> "背教者にした"
                    Role.MAGICAL_GIRL -> "盲目にした"
                    Role.OJOSAMA -> "クエストを強制終了させた"
                    Role.TRAPPER -> "罠を置いた"
                    else -> "使用した"
                }
            }
            val line = net.kyori.adventure.text.Component.text()
                .append(GameLog.who(playerName, role))
                .append(net.kyori.adventure.text.Component.text(" 《$skillName》", com.eastcompany.eastsub.jinro.constant.JinroColors.SKILL))
                .append(net.kyori.adventure.text.Component.text(" → ", NamedTextColor.GRAY))
                .append(if (target != null) GameLog.who(targetName, targetRoleBefore) else net.kyori.adventure.text.Component.text(targetName, NamedTextColor.WHITE))
                .append(net.kyori.adventure.text.Component.newline())
                .append(net.kyori.adventure.text.Component.text("  結果: ", NamedTextColor.GRAY))
                .append(net.kyori.adventure.text.Component.text(result, if (fake) NamedTextColor.DARK_GRAY else NamedTextColor.AQUA))
                .build()
            GameLog.event(line)
        }, 3L)
    }

    /** 前回のログ用：役職・陣営の変化 */
    private fun logChangeEvent(player: String, what: String, reason: Reason) {
        GameLog.event(net.kyori.adventure.text.Component.text()
            .append(GameLog.who(player))
            .append(net.kyori.adventure.text.Component.text(" の$what（${reason.description}）", NamedTextColor.LIGHT_PURPLE))
            .build())
    }

    // ─── 出力メソッド ───
    fun getFullLogReport(): String {
        return buildString {
            appendLine("=== ゲーム進行ログ ===")

            appendLine("\n【初期役職一覧】")
            initialRoles.forEach { (name, role) -> appendLine("$name : ${role.roleName}") }

            appendLine("\n【役職変更履歴】")
            roleChangeLogs.forEach {
                // 実行者 [理由] -> ターゲット の形式に修正
                appendLine("${it.executor ?: "システム"} [${it.reason.description}] -> ${it.player}")
            }

            appendLine("\n【陣営変更履歴】")
            campChangeLogs.forEach {
                // 実行者 [理由] -> ターゲット の形式に修正（構文エラーも修正）
                appendLine("${it.executor ?: "システム"} [${it.reason.description}] -> ${it.player}")
            }
        }
    }

    // ─── 内部データ構造 ───
    data class RoleChangeLog(
        val player: String,
        val reason: Reason,
        val executor: String?,
        val timestamp: LocalDateTime = LocalDateTime.now() // 追加
    )

    data class CampChangeLog(
        val player: String,
        val reason: Reason,
        val executor: String?,
        val timestamp: LocalDateTime = LocalDateTime.now() // 追加
    )

    enum class Reason(val description: String) {
        KAITOU("怪盗"),
        HAIKYOUSHA("背徳者"),
        LOVERS("恋人化"),
        MAGICGIRL("魔法少女"),
        SHINIGAMI("死神"),
        JOB_GUIDE("就職案内書");
    }

    data class ChatLog(
        val playerName: String,
        val content: Component,
        val team: TeamType,
        val timestamp: LocalDateTime = LocalDateTime.now()
    )

    data class SkillUsageLog(
        val playerName: String,
        val targetName: String,
        val role: Role,
        val timestamp: LocalDateTime = LocalDateTime.now()
    )

    enum class TeamType { PRIVATE, SPECTATOR, PUBLIC }
    /**
     * 役職ごとの現在人数と、これまでの変更履歴を分かりやすく表示するメソッド
     */
    fun getStatusReport(): Component {
        val root = Component.text()

        // 変更されたプレイヤーのセットを作成（色判定用）
        val changedPlayers = roleChangeLogs.map { it.player }.toSet()

        // 1. 【初期役職一覧】を定義順に並び替えて表示
        // Role.entries (定義順) をキーにしてソート
        val initialGrouped = initialRoles.entries
            .groupBy({ it.value }, { it.key })
            .toSortedMap(compareBy { role -> Role.entries.indexOf(role) })

        initialGrouped.forEach { (role, players) ->
            // アイコン行
            root.append(Component.text(role.character).font(sidebarFont))
                .append(Component.newline())

            // 名前行：変更があったプレイヤーは色を変える
            players.forEachIndexed { index, name ->
                val color = if (changedPlayers.contains(name)) NamedTextColor.YELLOW else NamedTextColor.WHITE
                root.append(Component.text(name).color(color))
                if (index < players.size - 1) root.append(Component.text(" "))
            }
            root.append(Component.newline()).append(Component.newline())
        }

        // 2. 【変更履歴】を表示
        if (roleChangeLogs.isNotEmpty() || campChangeLogs.isNotEmpty()) {
            root.append(Component.text("--- 変更履歴 ---").color(NamedTextColor.GRAY))
                .append(Component.newline())

            // 役職変更履歴
            roleChangeLogs.forEach { log ->
                root.append(Component.text("${log.executor ?: "役職変更"} [${log.reason.description}] -> ${log.player}"))
                    .append(Component.newline())
            }

            campChangeLogs.forEach { log ->
                root.append(Component.text("${log.executor ?: "陣営変更"} [${log.reason.description}] -> ${log.player}"))
                    .append(Component.newline())
            }
        }

        return root.build()
    }
    fun reset() {
        initialRoles.clear()
        roleChangeLogs.clear()
        campChangeLogs.clear()
        chatLogs.clear()
        skillLogs.clear()
    }
}
