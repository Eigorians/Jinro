package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.config.DisplayConfigManager
import com.eastcompany.eastsub.jinro.game.Role

/**
 * 説明画像の上のクリック範囲（役職カード）。
 *
 * 座標は 960x540 の画像上のピクセル（左上が原点）。
 * Downloads/click の白黒マスク画像（黒い四角 = クリック範囲）から読み取った値。
 * role が null の枠は、対応する役職がない（走れメロス・空き枠）のでクリック範囲を作らない。
 */
object SetsumeiClickAreas {

    data class Area(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val role: Role?)

    // 2列のカード。左列 x=61..442 / 右列 x=493..874
    private fun row(y1: Int, y2: Int, left: Role?, right: Role?) = listOf(
        Area(61, y1, 442, y2, left),
        Area(493, y1, 874, y2, right),
    )

    val byType: Map<String, List<Area>> = mapOf(
        DisplayConfigManager.SETSUMEI_VILLAGER1 to
            row(93, 193, Role.MURABITO, Role.URANAI) +
            row(199, 299, Role.REINOU, Role.SHAMAN) +
            row(305, 405, Role.SOUJIYA, Role.SAIBAN) +
            row(412, 512, Role.KISHI, Role.KYOUYUU),
        DisplayConfigManager.SETSUMEI_VILLAGER2 to
            row(140, 240, Role.PONKOTSU, Role.PANYA) +
            row(246, 346, Role.OJOSAMA, Role.MEROS) +
            row(352, 452, Role.KAITOU, Role.MAGICAL_GIRL),
        DisplayConfigManager.SETSUMEI_JINRO to
            row(93, 193, Role.JINRO, Role.ASSASSIN) +
            row(199, 299, Role.SHUFFLER, null) +         // 右：空き
            row(305, 405, Role.KYOUJIN, Role.KYOUSHIN) +
            row(412, 512, Role.TRAPPER, null),           // 右：空き
        DisplayConfigManager.SETSUMEI_DAISAN to
            row(161, 261, Role.GRIM_REAPER, Role.FOX) +
            row(267, 367, Role.CUPID, Role.TERUTERU),
    )
}
