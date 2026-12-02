package com.eastcompany.eastsub.jinro.game.quest

/**
 * ランダムクエストの起きやすさ。昼になるたびに [chance]% の確率で、その昼のどこかで1つ起きる。
 */
enum class QuestFrequency(val label: String, val chance: Int) {
    NONE("なし", 0),
    EVERY_DAY("毎日", 100),
    ALMOST_DAILY("ほぼ毎日", 80),
    EVERY_OTHER_DAY("2日に1度くらい", 50),
    EVERY_THIRD_DAY("3日に1度くらい", 33),
    RARELY("たまに", 20);

    val enabled get() = chance > 0

    companion object {
        val DEFAULT = EVERY_OTHER_DAY
        fun byName(name: String?): QuestFrequency? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}
