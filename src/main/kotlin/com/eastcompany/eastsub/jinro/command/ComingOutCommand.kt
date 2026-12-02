package com.eastcompany.eastsub.jinro.command

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID

/**
 * /co <役職> : 自分の役職を全員に公表（カミングアウト）する。嘘の CO も可能。
 * /co        : 今の試合で出ている CO の一覧を見る。
 */
object ComingOutCommand {

    private val sidebarFont = Key.key("minecraft:role_sidebar")

    /** 連打防止の待ち時間（ミリ秒） */
    private const val COOLDOWN_MS = 5_000L

    /** 試合中の CO 状況（プレイヤー → 宣言した役職）。宣言順を保つ */
    private val claims = LinkedHashMap<UUID, Role>()
    private val lastUsed = mutableMapOf<UUID, Long>()

    /** 今の CO 状況のコピー（宣言順） */
    fun claims(): Map<UUID, Role> = LinkedHashMap(claims)

    /** CO した役職（していなければ null） */
    fun claimOf(uuid: UUID): Role? = claims[uuid]

    /** 試合の開始・終了時に呼ぶ */
    fun clear() {
        claims.clear()
        lastUsed.clear()
    }

    fun create(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal("co")
            .executes { context -> showList(context) }
            .then(
                // 役職名は日本語なので greedyString で受け取る
                Commands.argument("role", StringArgumentType.greedyString())
                    .suggests { _, builder ->
                        val input = builder.remainingLowerCase
                        selectableRoles()
                            .map { it.roleName }
                            .filter { it.lowercase().startsWith(input) }
                            .forEach { builder.suggest(it) }
                        builder.buildFuture()
                    }
                    .executes { context -> comingOut(context) }
            )
    }

    /** 候補に出す役職：村人（いつでも CO できる）＋今回の設定で入っている役職（設定が空なら全役職） */
    fun selectableRoles(): List<Role> {
        val registered = Jinro.instance.configManager.gameConfig.registeredRoles
            .filterValues { it > 0 }.keys
        return Role.entries.filter { it == Role.MURABITO || registered.isEmpty() || it in registered }
    }

    private fun comingOut(context: CommandContext<CommandSourceStack>): Int {
        val player = context.source.sender as? Player ?: return 0

        if (!JinroGameManager.isGameRunning) {
            player.sendMessage(Component.text("❌ 試合中ではありません。", NamedTextColor.RED))
            return 0
        }
        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId]
        if (gamePlayer == null || !gamePlayer.isAlive) {
            player.sendMessage(Component.text("❌ 生きている参加者だけが CO できます。", NamedTextColor.RED))
            return 0
        }

        val input = StringArgumentType.getString(context, "role").trim()
        val role = Role.entries.firstOrNull {
            it.roleName == input || it.englishName.equals(input, ignoreCase = true) || it.name.equals(input, ignoreCase = true)
        }
        if (role == null) {
            player.sendMessage(Component.text("❌ 「$input」という役職はありません。", NamedTextColor.RED))
            return 0
        }

        val now = System.currentTimeMillis()
        val remaining = COOLDOWN_MS - (now - (lastUsed[player.uniqueId] ?: 0L))
        if (remaining > 0) {
            player.sendMessage(Component.text("❌ あと${(remaining + 999) / 1000}秒待ってください。", NamedTextColor.RED))
            return 0
        }

        val previous = claims[player.uniqueId]
        if (previous == role) {
            player.sendMessage(Component.text("すでに${role.roleName}を CO しています。", NamedTextColor.GRAY))
            return 0
        }
        lastUsed[player.uniqueId] = now
        claims.remove(player.uniqueId) // 出し直しは一覧の末尾へ
        claims[player.uniqueId] = role

        // チームの prefix に CO を出す（タブリストなど。頭上の名前は NameTagManager が CO を付ける）
        com.eastcompany.eastsub.jinro.manager.utils.JinroTeamManager.getJinroTeamOfPlayer(player)?.prefix(coPrefix(role))

        val message = Component.text()
            .append(Component.text("📢 ", NamedTextColor.GOLD))
            .append(Component.text(player.name, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, true))
            .append(Component.text(" が ", NamedTextColor.GRAY))
            .append(roleLabel(role))
            .append(Component.text(" を CO しました", NamedTextColor.GRAY))
        if (previous != null) {
            message.append(Component.text("（${previous.roleName} から変更）", NamedTextColor.DARK_GRAY))
        }

        val sound = Sound.sound(Key.key("minecraft:block.note_block.bell"), Sound.Source.MASTER, 1.0f, 1.2f)
        Bukkit.getOnlinePlayers().forEach {
            it.sendMessage(message.build())
            it.playSound(sound)
        }
        return 1
    }

    private fun showList(context: CommandContext<CommandSourceStack>): Int {
        val sender = context.source.sender
        if (!JinroGameManager.isGameRunning) {
            sender.sendMessage(Component.text("❌ 試合中ではありません。", NamedTextColor.RED))
            return 0
        }
        if (claims.isEmpty()) {
            sender.sendMessage(Component.text("まだ誰も CO していません。 /co <役職> で CO できます。", NamedTextColor.GRAY))
            return 1
        }

        sender.sendMessage(Component.text("=== CO 一覧 ===", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true))
        claims.forEach { (uuid, role) ->
            val gp = JinroGameManager.gamePlayers[uuid]
            val alive = gp?.isAlive ?: false
            val name = gp?.name ?: Bukkit.getOfflinePlayer(uuid).name ?: "?"
            sender.sendMessage(
                Component.text()
                    .append(Component.text(if (alive) "● " else "✕ ", if (alive) NamedTextColor.GREEN else NamedTextColor.RED))
                    .append(Component.text(name, if (alive) NamedTextColor.WHITE else NamedTextColor.DARK_GRAY))
                    .append(Component.text("  "))
                    .append(roleLabel(role))
                    .build()
            )
        }
        return 1
    }

    /** 名前の前に付ける「[占い師CO]」 */
    fun coPrefix(role: Role): Component =
        Component.text("[${role.roleName}CO] ", NamedTextColor.YELLOW)

    private fun roleLabel(role: Role): Component =
        Component.text()
            .append(Component.text(role.character).font(sidebarFont))
            .append(Component.text(" ${role.roleName}", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true))
            .build()
}
