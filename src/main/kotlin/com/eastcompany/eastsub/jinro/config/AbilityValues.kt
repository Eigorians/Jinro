package com.eastcompany.eastsub.jinro.config

/**
 * スキルの使用制限。各スキルアイテム（SpecialItem.abilityValues）が自分の値を返す。
 * @param cooldownDays 再発動に必要な日数（0 なら日数の制限なし）
 * @param maxUses      最大使用回数（0 なら無制限）
 */
data class AbilityValues(
    val cooldownDays: Int = 1,
    val maxUses: Int = 0
) {
    /** 回数無制限か（maxUses が 0 以下） */
    val denymaxUsess: Boolean get() = maxUses <= 0
}
