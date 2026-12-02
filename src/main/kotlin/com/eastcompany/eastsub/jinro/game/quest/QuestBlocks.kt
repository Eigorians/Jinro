package com.eastcompany.eastsub.jinro.game.quest

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.data.BlockData
import org.bukkit.entity.BlockDisplay
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * クエストで変えたブロック（落盤の岩・開いた隠し扉）。
 * 変える前のブロックを覚えておき、試合が終わったら元に戻す。クエストで置いたブロックは壊せない。
 */
object QuestBlocks : Listener {

    private val plugin: Jinro get() = Jinro.instance

    /** 変えたブロックの場所 → 元のブロック */
    private val originals = linkedMapOf<Location, BlockData>()

    /** ブロックを変える（最初に変えたときの姿を覚えておく） */
    fun set(block: Block, data: BlockData) {
        originals.putIfAbsent(block.location, block.blockData.clone())
        block.setBlockData(data, false)
    }

    fun isChanged(block: Block) = block.location in originals

    /** 試合の終わりに、すべて元に戻す */
    fun restoreAll() {
        originals.entries.reversed().forEach { (loc, data) -> loc.block.setBlockData(data, false) }
        originals.clear()
    }

    @EventHandler(ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        if (isChanged(event.block)) event.isCancelled = true
    }

    /**
     * ブロックが動いて見える演出（BlockDisplay を from から to へ動かして消す）。
     * @param from 見た目の始まりの位置（ブロックの位置からのずれ）
     * @param to   見た目の終わりの位置
     * @param onDone 動き終わったとき
     */
    fun animate(block: Block, data: BlockData, from: Vector3f, to: Vector3f, ticks: Int, onDone: () -> Unit = {}) {
        val display = block.world.spawn(block.location, BlockDisplay::class.java) { d ->
            d.block = data
            d.isPersistent = false
            d.transformation = Transformation(from, Quaternionf(), Vector3f(1f, 1f, 1f), Quaternionf())
        }
        // 1tick 後に目的地を設定すると、なめらかに動く
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            display.interpolationDelay = 0
            display.interpolationDuration = ticks
            display.transformation = Transformation(to, Quaternionf(), Vector3f(1f, 1f, 1f), Quaternionf())
        }, 1L)
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            display.remove()
            onDone()
        }, ticks + 2L)
    }
}
