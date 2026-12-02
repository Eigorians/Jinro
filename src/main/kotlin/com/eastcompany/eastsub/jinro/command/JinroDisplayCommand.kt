package com.eastcompany.eastsub.jinro.command

import com.eastcompany.eastsub.jinro.Jinro
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import org.bukkit.ChatColor
import org.bukkit.Location
import org.bukkit.entity.Player
import kotlin.math.round

object JinroDisplayCommand {

    fun create(plugin: Jinro): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal("jinrodisp")
            .requires { source -> source.sender.hasPermission("jinro.admin") }

            // ─── /jinrodisp set <settings|button|log|status> ───
            .then(Commands.literal("set")
                .then(Commands.argument("type", StringArgumentType.word())
                    .suggests { _, builder ->
                        com.eastcompany.eastsub.jinro.config.DisplayConfigManager.TYPES.forEach { builder.suggest(it) }
                        builder.buildFuture()
                    }
                    .executes { context ->
                        val player = context.source.sender as? Player ?: return@executes Command.SINGLE_SUCCESS
                        val type = StringArgumentType.getString(context, "type").lowercase()

                        // 💡 座標を+0.5、Yawを90度区切りに丸め、Pitchを0f(垂直)に整形
                        val playerLoc = player.location
                        val adjustedLoc = Location(
                            playerLoc.world,
                            playerLoc.blockX + 0.5,
                            playerLoc.y,
                            playerLoc.blockZ + 0.5,
                            (round(playerLoc.yaw / 90.0) * 90).toFloat(),
                            0f
                        )

                        if (type !in com.eastcompany.eastsub.jinro.config.DisplayConfigManager.TYPES) {
                            player.sendMessage("${ChatColor.RED}無効な種類です。(${com.eastcompany.eastsub.jinro.config.DisplayConfigManager.TYPES.joinToString(", ")})")
                            return@executes Command.SINGLE_SUCCESS
                        }
                        plugin.displayManager.deleteAllEntities()
                        plugin.displayConfigManager.saveLocationAboveFeet(type, adjustedLoc)
                        player.sendMessage("${ChatColor.GREEN}${com.eastcompany.eastsub.jinro.config.DisplayConfigManager.labelOf(type)}の座標を登録しました。（マップツールでも設置できます）")

                        // 配置後に自動で出現・更新
                        plugin.displayManager.spawnAll()
                        Command.SINGLE_SUCCESS
                    }
                )
            )

            // ─── 💡 /jinrodisp spawnall (Configから読み込んで一括出現) ───
            .then(Commands.literal("spawnall")
                .executes { context ->
                    val player = context.source.sender as? Player
                    plugin.displayManager.spawnAll()
                    player?.sendMessage("${ChatColor.GREEN}Configの設定に基づき、すべてのディスプレイを出現させました。")
                    Command.SINGLE_SUCCESS
                }
            )

            // ─── 💡 /jinrodisp removeall (エンティティのみを消去、Configは維持) ───
            .then(Commands.literal("removeall")
                .executes { context ->
                    val player = context.source.sender as? Player

                    // ワールド上のディスプレイのみを消す（Configはリセットしない）
                    plugin.displayManager.deleteAllEntities()

                    player?.sendMessage("${ChatColor.RED}ワールド上のディスプレイエンティティを一括消去しました。(設定は保持されています)")
                    Command.SINGLE_SUCCESS
                }
            )
    }
}