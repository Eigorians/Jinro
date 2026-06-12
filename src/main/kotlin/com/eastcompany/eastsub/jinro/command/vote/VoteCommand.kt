package com.eastcompany.eastsub.jinro.command

import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.manager.JinroCourtManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import io.papermc.paper.command.brigadier.argument.ArgumentTypes
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Player

object VoteCommand {

    /**
     * メインクラスのレジストラで呼び出すためのビルダーを作成
     */
    fun create(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal("vote")
            // 💡 引数 "target" としてプレイヤー選択（タブ補完付き）を要求
            .then(
                Commands.argument("target", ArgumentTypes.players())
                    .executes { context -> execute(context) }
            )
    }

    /**
     * コマンド実行時の実処理
     */
    private fun execute(context: CommandContext<CommandSourceStack>): Int {
        val source = context.source
        val sender = source.sender as? Player ?: return 0

        // 裁判中かどうかのバリデーション
        if (!JinroGameManager.isGameRunning || JinroGameManager.currentPhase != JinroPhase.COURT) {
            sender.sendMessage(Component.text("❌ 現在は裁判フェーズではないため、投票はできません。", NamedTextColor.RED))
            return 0
        }

        // Paperの引数解決を利用して、安全に対象のPlayerオブジェクトを取得
        val selector = context.getArgument("target", PlayerSelectorArgumentResolver::class.java)
        val targetPlayer = selector.resolve(source).firstOrNull() as? Player

        if (targetPlayer == null) {
            sender.sendMessage(Component.text("❌ 指定された生存プレイヤーが見つかりません。", NamedTextColor.RED))
            return 0
        }

        // 投票処理をマネージャーへ送る
        JinroCourtManager.castVote(sender, targetPlayer.name)

        return 1 // 正常終了
    }
}