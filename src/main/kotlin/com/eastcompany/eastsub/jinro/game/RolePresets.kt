package com.eastcompany.eastsub.jinro.game

/**
 * 人数ごとのおすすめ役職構成。
 *
 * 村人は書かない（役職が当たらなかった人は自動で村人になるため）。
 * MIN より少ない人数は MIN の構成、MAX より多い人数は MAX の構成を使い、余った人は村人になる。
 */
object RolePresets {

    const val MIN = 4
    const val MAX = 25

    private val presets: Map<Int, Map<Role, Int>> = mapOf(
        4 to mapOf(Role.JINRO to 1, Role.URANAI to 1),
        5 to mapOf(Role.JINRO to 1, Role.KYOUJIN to 1, Role.URANAI to 1),
        6 to mapOf(Role.JINRO to 1, Role.KYOUJIN to 1, Role.URANAI to 1, Role.SOUJIYA to 1),
        7 to mapOf(Role.JINRO to 2, Role.URANAI to 1, Role.SOUJIYA to 1),
        8 to mapOf(Role.JINRO to 2, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1),
        9 to mapOf(Role.JINRO to 2, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1),
        10 to mapOf(Role.JINRO to 2, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1, Role.REINOU to 1),
        11 to mapOf(Role.JINRO to 3, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1, Role.REINOU to 1),
        12 to mapOf(Role.JINRO to 3, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1, Role.REINOU to 1, Role.FOX to 1),
        13 to mapOf(Role.JINRO to 3, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1, Role.REINOU to 1, Role.FOX to 1, Role.PANYA to 1),
        14 to mapOf(Role.JINRO to 3, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1, Role.REINOU to 1, Role.FOX to 1, Role.KYOUYUU to 2),
        15 to mapOf(Role.JINRO to 4, Role.KYOUSHIN to 1, Role.SOUJIYA to 1, Role.URANAI to 1, Role.KISHI to 1, Role.REINOU to 1, Role.FOX to 1, Role.KYOUYUU to 2),
    ).let { base ->
        // 16人以上は、1人増えるごとに1役職ずつ足していく（村人はどの人数でも3人）
        val additions = listOf(
            16 to Role.KYOUJIN,
            17 to Role.PANYA,
            18 to Role.ASSASSIN,
            19 to Role.SAIBAN,
            20 to Role.CUPID,
            21 to Role.SHAMAN,
            22 to Role.KISHI,
            23 to Role.SHUFFLER,
            24 to Role.KAITOU,
            25 to Role.TERUTERU,
        )
        val result = base.toMutableMap()
        var current = base.getValue(15)
        for ((n, role) in additions) {
            current = current + (role to (current[role] ?: 0) + 1)
            result[n] = current
        }
        result
    }

    /** その人数のおすすめ構成（村人を除く） */
    fun of(playerCount: Int): Map<Role, Int> = presets.getValue(playerCount.coerceIn(MIN, MAX))

    /** その人数で村人になる人数 */
    fun villagersOf(playerCount: Int): Int = (playerCount - of(playerCount).values.sum()).coerceAtLeast(0)

    /** 「人狼2 / 狂信者1 / … / 村人3」の形の説明 */
    fun describe(playerCount: Int): String {
        val parts = of(playerCount).map { (role, n) -> "${role.roleName}$n" }.toMutableList()
        val villagers = villagersOf(playerCount)
        if (villagers > 0) parts += "${Role.MURABITO.roleName}$villagers"
        return parts.joinToString(" / ")
    }
}
