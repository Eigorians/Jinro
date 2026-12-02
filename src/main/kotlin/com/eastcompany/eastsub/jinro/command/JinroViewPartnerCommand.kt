package com.eastcompany.eastsub.jinro.command

import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import java.util.*

object JinroViewPartnerCommand {
    fun create(): LiteralArgumentBuilder<CommandSourceStack> {
        return LiteralArgumentBuilder.literal<CommandSourceStack>("jinroviewpartner")
            .then(
                RequiredArgumentBuilder.argument<CommandSourceStack, String>("type", StringArgumentType.string())
                    .executes { context ->
                        val sender = context.source.sender as? org.bukkit.entity.Player ?: return@executes 0
                        val playerUUID = sender.uniqueId
                        val gamePlayer = JinroGameManager.gamePlayers[playerUUID]

                        if (gamePlayer == null || !gamePlayer.isAlive) {
                            sender.sendMessage(Component.text("ゲーム中のみ実行可能です。", NamedTextColor.RED))
                            return@executes 1
                        }

                        val type = StringArgumentType.getString(context, "type").lowercase(Locale.ROOT)
                        if (type != "jinro" && type != "kyouyuu") {
                            sender.sendMessage(Component.text("無効な引数です。", NamedTextColor.RED))
                            return@executes 1
                        }

                        // 試合開始時の表示と同じ形で出す（自分の名前は出さず、ほかにいなければ「いない」）
                        val label = when {
                            type == "kyouyuu" -> "共有者の仲間"
                            gamePlayer.jinin == Role.KYOUSHIN -> "人狼"
                            else -> "人狼の仲間"
                        }
                        com.eastcompany.eastsub.jinro.game.RoleGuide.sendPartners(sender, label, partnersOf(gamePlayer, type))

                        1
                    }
            )
    }

    /**
     * 仲間の名前一覧を返す（役職本・試合開始時の表示で共通）
     * @param type "jinro"（人狼の仲間）または "kyouyuu"（共有者の仲間）
     *
     * 本人に見えている役職と本当の役職が違う（ポンコツなど）場合は、偽の一覧を返す。
     * 偽の一覧は最初に作ったものを使い回す。
     */
    fun partnersOf(gamePlayer: GamePlayer, type: String): List<String> {
        val playerUUID = gamePlayer.uuid
        val isMismatched = gamePlayer.role != gamePlayer.jinin

        if (!isMismatched) {
            // 本物：常に最新の情報（人狼は自分も含む）。死んだ仲間も含めて、一覧から生死がわからないようにする
            val realPartners = if (type == "jinro") {
                JinroGameManager.gamePlayers.values.filter { it.role.camp == Camp.JINRO }.map { it.name }
            } else {
                JinroGameManager.gamePlayers.values.filter { it.role == Role.KYOUYUU && it.uuid != playerUUID }.map { it.name }
            }
            JinroGameManager.setPartnerCache(playerUUID, realPartners)
            return realPartners
        }

        // 偽物：キャッシュがあればそれを、なければダミーを作って保存
        JinroGameManager.getPartnerCache(playerUUID)?.let { return it }

        val realCount = if (type == "jinro") {
            JinroGameManager.gamePlayers.values.count { it.role.camp == Camp.JINRO }
        } else {
            JinroGameManager.gamePlayers.values.count { it.role == Role.KYOUYUU && it.uuid != playerUUID }
        }
        val fakePartners = generateFakePartners(playerUUID, gamePlayer.name, realCount, gamePlayer.role == Role.KYOUSHIN)
        JinroGameManager.setPartnerCache(playerUUID, fakePartners)
        return fakePartners
    }

    /**
     * ダミーの仲間リストを生成する
     */
    private fun generateFakePartners(
        myUuid: UUID,
        myName: String,
        targetCount: Int,
        isKyoushin: Boolean
    ): List<String> {
        if (targetCount <= 0) return emptyList()

        val fakeList = mutableListOf<String>()

        if (isKyoushin) {
            // 【狂信者の場合】絶対に偽の結果に自分を含まない
            val otherAlivePlayers = JinroGameManager.gamePlayers.values
                .filter { it.uuid != myUuid }
                .map { it.name }
                .shuffled()

            fakeList.addAll(otherAlivePlayers.take(targetCount))
        } else {
            // 【それ以外の場合】絶対に偽の結果に自分を含む
            fakeList.add(myName)

            val remainingCount = targetCount - 1
            if (remainingCount > 0) {
                val otherAlivePlayers = JinroGameManager.gamePlayers.values
                    .filter { it.uuid != myUuid }
                    .map { it.name }
                    .shuffled()

                fakeList.addAll(otherAlivePlayers.take(remainingCount))
            }
        }

        return fakeList.shuffled()
    }
}