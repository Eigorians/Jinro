package com.eastcompany.eastsub.jinro.game.quest

import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** クエストの種類。妨害＝人狼に有利な事件、通常＝村に有利な出来事 */
enum class QuestType(val label: String, val color: NamedTextColor) {
    DISRUPT("妨害", NamedTextColor.RED),
    NORMAL("通常", NamedTextColor.GREEN),
}

/** クエストの結末。達成・失敗はタイトルでも知らせる */
enum class QuestOutcome(val chatLabel: String, val titleText: String?, val color: NamedTextColor) {
    ENDED("クエスト終了", null, NamedTextColor.GOLD),
    CLEARED("クエスト達成", "クエスト達成", NamedTextColor.GREEN),
    FAILED("クエスト失敗", "クエスト失敗", NamedTextColor.RED),
}

/**
 * クエスト1つ分。
 *
 * 発生すると QuestManager が告知し、毎tick [tick] を呼ぶ。
 * [durationTicks] が経つか [tick] が false を返したら [finish] を呼んで終わる。
 * 結末は [outcome] で決まる（[finish] の中や [tick] で [clear]・[fail] を呼んで決める。何もしなければ「終了」）。
 */
abstract class Quest {
    abstract val id: String
    abstract val title: String
    abstract val type: QuestType

    /** 告知に出す内容 */
    abstract val goal: String
    abstract val reward: String
    abstract val failure: String
    /** 発生時のひとこと（例：「大気が不安定だ… すぐに雨が降るだろう」） */
    abstract val startMessage: String

    /** 発生から終わるまでの長さ（tick） */
    abstract val durationTicks: Int

    /** 必要なクエスト地点。どれか1つでも登録されていないマップでは起きない */
    open val requiredPoints: List<QuestPoint> = emptyList()

    /** 1試合に1回だけ起きるもの（ショップに商品が並ぶなど） */
    open val oncePerGame: Boolean = false

    /** 今の状況で起こせるか（地点が登録されていない・参加者が足りないなど） */
    open fun canStart(): Boolean = true

    var outcome: QuestOutcome = QuestOutcome.ENDED
        private set

    /** 達成にする（呼んだ後に tick で false を返すと、すぐに終わる） */
    protected fun clear() { outcome = QuestOutcome.CLEARED }
    protected fun fail() { outcome = QuestOutcome.FAILED }

    /** 発生した瞬間（QuestManager から呼ぶ） */
    fun begin() {
        outcome = QuestOutcome.ENDED
        start()
    }

    protected open fun start() {}

    /**
     * 毎tick呼ばれる。
     * @param elapsed 発生してからの経過tick
     * @return false を返すとその時点で終わる
     */
    open fun tick(elapsed: Int): Boolean = true

    /** 時間切れ・途中終了のどちらでも最後に呼ばれる。終わりのメッセージを返す（null なら出さない） */
    abstract fun finish(): String?

    /** 試合が終わったときなど、途中で止める。後片付けだけする（出したエンティティは QuestManager が消す） */
    open fun cleanup() {}

    /** このクエストが出したエンティティ（モブ）が倒された */
    open fun onEntityDeath(entity: Entity) {}

    /** このクエストが出したエンティティを右クリック・左クリックした。true なら処理済み（バニラの動作を止める） */
    open fun onClickEntity(player: Player, entity: Entity, attack: Boolean): Boolean = false
}
