package com.eastcompany.eastsub.jinro.game

enum class Camp(
    val campName: String,
    val icon: String,
    val soundName: String, // サウンドのキー名
    val result: String,     // result.jsonの「chars」に対応
    val hat : String,
) {
    // 0: victory_wolf.png
    JINRO("人狼陣営", "\uE507", "minecraft:game_start_wolf", "0" ,"wolf_mask"),

    // 1: victory_villager.png
    VILLAGER("村人陣営", "\uE509", "minecraft:game_start_villager", "1","villager_hat"),

    // 2: victory_maniac.png (狂人)
    KYOJIN("狂人陣営", "\uE508", "minecraft:game_start_wolf", "2","wolf_mask"),

    // 3: victory_youko.png (狐)
    FOX("狐陣営", "\uE50A", "minecraft:game_start_third", "3","fox_mask"),

    // 4: victory_shinigami.png (死神)
    GRIM_REAPER("死神陣営", "\uE50A", "minecraft:game_start_third", "4","shinigami_hat"),

    // 5: victory_cupid.png (恋人 / キューピッド)
    LOVERS("恋人陣営", "\uE50A", "minecraft:game_start_third", "5","cupid_hairpin"),

    // 6: victory_teruteru.png (てるてる)
    TERUTERU("てるてる陣営", "\uE50A", "minecraft:game_start_third", "6","teruteru_hat"),
    DRAW("陣営なし", "\uE50A", "minecraft:game_start_third", "6","teruteru_hat"),
}