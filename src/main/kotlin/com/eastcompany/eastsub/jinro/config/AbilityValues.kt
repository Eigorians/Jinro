package com.eastcompany.eastsub.jinro.config

data class AbilityValues(
    val cooldownDays: Int = 1,//再発動に必要な日数
    var denymaxUsess: Boolean = true,//confing値が0か取得できなかったら無制限 falseにする
    val maxUses: Int = 0//最大使用可能回数 0なら無制限
)