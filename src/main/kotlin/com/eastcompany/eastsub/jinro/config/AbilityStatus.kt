package com.eastcompany.eastsub.jinro.config

data class AbilityStatus(
    val daysSinceLastUse: Int, // プレイヤーごとの使用からの経過日数（最後に使ってからの日数）
    val useCount: Int,          // プレイヤーごとの使用回数
)