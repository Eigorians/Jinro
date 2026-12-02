package com.eastcompany.eastsub.jinro.command.jinro

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.utils.WalkableArea
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * 到達可能マップ（今選んでいるマップ）
 * /jinro area        : 状態（範囲・基準点・作ったか）を表示
 * /jinro area build  : 作る（作り直す）
 * /jinro area show   : 自分の周り（40マス）の歩ける場所を、15秒だけ緑の粒で見せる
 */
class AreaCommand : SubCommand {
    override val name: String = "area"
    private val plugin: Jinro get() = Jinro.instance

    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .requires { it.sender.hasPermission("jinro.admin") }
            .executes { context -> info(context.source.sender); 1 }
            .then(Commands.literal("build").executes { context -> build(context.source.sender); 1 })
            .then(Commands.literal("show").executes { context ->
                (context.source.sender as? Player)?.let { show(it) }
                1
            })
    }

    private fun info(sender: CommandSender) {
        val config = plugin.configManager.gameConfig
        val map = config.selectedMap
        val data = config.mapData[map]
        fun loc(l: org.bukkit.Location?) = l?.let { "${it.blockX}, ${it.blockY}, ${it.blockZ}" } ?: "未登録"
        sender.sendMessage(Component.text("─── 到達可能マップ（マップ: $map）───", NamedTextColor.GOLD))
        sender.sendMessage(Component.text("範囲の角1: ${loc(data?.areaCorner1)} / 角2: ${loc(data?.areaCorner2)}", NamedTextColor.WHITE))
        val seeds = data?.areaSeeds.orEmpty()
        sender.sendMessage(Component.text("基準点（${seeds.size}か所）: " + (seeds.joinToString(" / ") { loc(it) }.ifEmpty { "未登録" }), NamedTextColor.WHITE))
        val area = WalkableArea.get(map)
        sender.sendMessage(Component.text(
            if (area != null) "作成済み：歩ける場所 ${area.cells.size} マス（スポーン・クエストの地上に使用中）"
            else "まだ作っていません（スポーン・クエストの地上に必要です）",
            if (area != null) NamedTextColor.GREEN else NamedTextColor.YELLOW))
        sender.sendMessage(Component.text()
            .append(Component.text("[作る/作り直す]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/jinro area build")))
            .append(Component.text("  "))
            .append(Component.text("[周りを見る]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/jinro area show")))
            .build())
    }

    private fun build(sender: CommandSender) {
        val config = plugin.configManager.gameConfig
        val map = config.selectedMap
        val data = config.mapData[map]
        val c1 = data?.areaCorner1; val c2 = data?.areaCorner2; val seeds = data?.areaSeeds.orEmpty()
        if (c1 == null || c2 == null || seeds.isEmpty()) {
            sender.sendMessage(Component.text("先にマップツールで「範囲の角1・角2」と「基準点」を登録してください。", NamedTextColor.RED))
            return
        }
        sender.sendMessage(Component.text("到達可能マップを作っています…", NamedTextColor.GRAY))
        val started = System.currentTimeMillis()
        WalkableArea.build(map, c1, c2, seeds, warn = { sender.sendMessage(Component.text(it, NamedTextColor.YELLOW)) }) { result ->
            result.onSuccess { count ->
                val sec = (System.currentTimeMillis() - started) / 1000.0
                sender.sendMessage(Component.text("✔ 完成：歩ける場所 $count マス（${"%.1f".format(sec)}秒）。", NamedTextColor.GREEN)
                    .append(Component.text("[周りを見る]", NamedTextColor.AQUA).clickEvent(ClickEvent.runCommand("/jinro area show"))))
                if (count < 50) sender.sendMessage(Component.text("歩ける場所がとても少ないです。基準点が狭い場所に閉じ込められていないか確認してください。", NamedTextColor.YELLOW))
                com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshSettingsDisplay()
            }.onFailure {
                sender.sendMessage(Component.text("✘ 作れませんでした：${it.message}", NamedTextColor.RED))
            }
        }
    }

    /** 自分の周りの歩ける場所を、自分にだけ緑の粒で見せる */
    private fun show(player: Player) {
        val area = WalkableArea.get(plugin.configManager.gameConfig.selectedMap)
        if (area == null || area.world != player.world) {
            player.sendMessage(Component.text("このワールドの到達可能マップはまだありません。", NamedTextColor.RED))
            return
        }
        val here = player.location
        val near = area.cells.map { WalkableArea.toLocation(area.world, it) }
            .filter { it.distanceSquared(here) <= 40.0 * 40.0 }
        player.sendMessage(Component.text("周り40マスの歩ける場所 ${near.size} マスを、15秒間 緑で表示します。", NamedTextColor.GREEN))
        val dust = Particle.DustOptions(Color.LIME, 1.0f)
        var count = 0
        val task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            near.forEach { player.spawnParticle(Particle.DUST, it.clone().add(0.0, 0.1, 0.0), 1, 0.0, 0.0, 0.0, 0.0, dust) }
        }, 0L, 10L)
        Bukkit.getScheduler().runTaskLater(plugin, Runnable { task.cancel() }, 300L)
        count++
    }
}
