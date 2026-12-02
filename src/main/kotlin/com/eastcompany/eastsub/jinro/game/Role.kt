package com.eastcompany.eastsub.jinro.game

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.EmptyConfig
import com.eastcompany.eastsub.jinro.config.IRoleConfig
import com.eastcompany.eastsub.jinro.item.job.list.KishiItem
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.item.job.list.*

enum class Role(
    val roleName: String,
    val englishName: String,
    val camp: Camp,
    val character: String,
    val role_sidebar: String,
    val role_view: String,
    val role_book_1: String,
    val role_book_r: String,
    val specialItemFactory: () -> SpecialItem,
    // 💡 Jinro.instance経由で安全に取得するため、ここを変更
    val configFactory: (Jinro) -> IRoleConfig
) {
    // ==========================================
    // 🔺 人狼陣営 (WEREWOLF)
    // ==========================================
    JINRO("人狼", "Jinrou", Camp.JINRO, "\uE000", "\uE000", "\uE002", "\uE001", "\uE002" , { Jinro_Item() }, { it.roleConfigManager.roleData.jinro }),
    ASSASSIN("アサシン", "Assassin", Camp.JINRO, "\uE004", "\uE004", "\uE006", "\uE009", "\uE00A", { AssasinItem() }, { it.roleConfigManager.roleData.assassin }),
    SHUFFLER("シャッフラー", "Shuffler", Camp.JINRO, "\uE005", "\uE005", "\uE007", "\uE00B", "\uE00C", { ShuffflerItem() }, { it.roleConfigManager.roleData.shuffler }),

    // ==========================================
    // 💀 狂人陣営 (MADMAN)
    // ==========================================
    KYOUJIN("狂人", "Kyoujin", Camp.KYOJIN, "\uE001", "\uE001", "\uE003", "\uE003", "\uE004" , { NoSkill() }, { EmptyConfig }),
    KYOUSHIN("狂信者", "Kyoushin", Camp.KYOJIN, "\uE002", "\uE002", "\uE004", "\uE005", "\uE006", { NoSkill() }, { EmptyConfig }),
    TRAPPER("罠師", "Wanashi", Camp.KYOJIN, "\uE003", "\uE003", "\uE005", "\uE007", "\uE008" , { WanashiItem() }, { it.roleConfigManager.roleData.trapper }),

    // ==========================================
    // 🟢 村人陣営 (VILLAGER)
    // ==========================================
    MURABITO("村人", "Mura", Camp.VILLAGER, "\uE100", "\uE100", "\uE100", "\uE100", "\uE101" , { NoSkill() }, { EmptyConfig }),
    URANAI("占い師", "Uranai", Camp.VILLAGER, "\uE101", "\uE101", "\uE101", "\uE102", "\uE103" , { UranaishiItem() }, { it.roleConfigManager.roleData.uranai }),
    REINOU("霊能者", "Reinou", Camp.VILLAGER, "\uE102", "\uE102", "\uE102", "\uE104", "\uE105" , { ReinouItem() }, { it.roleConfigManager.roleData.reinou }),
    SHAMAN("シャーマン", "Shaman", Camp.VILLAGER, "\uE10E", "\uE10E", "\uE10E", "\uE11C", "\uE11D", { ShamanItem() }, { it.roleConfigManager.roleData.shaman }),
    SOUJIYA("掃除屋", "Soujiya", Camp.VILLAGER, "\uE104", "\uE104", "\uE104", "\uE108", "\uE109", { SoujiyaItem() }, { it.roleConfigManager.roleData.soujiya }),
    SAIBAN("裁判官", "Saibankan", Camp.VILLAGER, "\uE109", "\uE109", "\uE109", "\uE112", "\uE113", { SaibankanItem() }, { it.roleConfigManager.roleData.saiban }),
    KISHI("騎士", "Kishi", Camp.VILLAGER, "\uE103", "\uE103", "\uE103", "\uE106", "\uE107", { KishiItem() }, { it.roleConfigManager.roleData.kishi }),
    KYOUYUU("共有者", "Kyouyuu", Camp.VILLAGER, "\uE105", "\uE105", "\uE105", "\uE10A", "\uE10B", { NoSkill() }, { EmptyConfig }),
    PONKOTSU("ポンコツ", "Ponkotsu", Camp.VILLAGER, "\uE108", "\uE108", "\uE107", "\uE110", "\uE111", { NoSkill() }, { it.roleConfigManager.roleData.ponkotsu }),
    PANYA("パン屋", "Panya", Camp.VILLAGER, "\uE106", "\uE106", "\uE106", "\uE10C", "\uE10D", { NoSkill() }, { EmptyConfig }),
    OJOSAMA("お嬢様", "Ojousama", Camp.VILLAGER, "\uE107", "\uE107", "\uE108", "\uE10E", "\uE10F", { OjousamaItem() }, { it.roleConfigManager.roleData.ojousama }),
    MEROS("走れメロス", "Meros", Camp.VILLAGER, "", "", "", "", "", { NoSkill() }, { it.roleConfigManager.roleData.meros }),
    KAITOU("怪盗", "Kaitou", Camp.VILLAGER, "\uE10B", "\uE10B", "\uE10B", "\uE116", "\uE117", { KaitouItem() }, { EmptyConfig }),
    MAGICAL_GIRL("魔法少女", "Mahou Shoujo", Camp.VILLAGER, "\uE110", "\uE110", "\uE110", "\uE120", "\uE121", { MahouShoujoItem() }, { it.roleConfigManager.roleData.magicalGirl }),

    // ==========================================
    // 🦊 妖狐陣営 (FOX)
    // ==========================================
    FOX("妖狐", "Youko", Camp.FOX, "\uE200", "\uE200", "\uE200", "\uE200", "\uE201", { YoukoItem() }, { EmptyConfig }),

    // ==========================================
    // 🎈 てるてる陣営 (TERUTERU)
    // ==========================================
    TERUTERU("てるてる", "Teruteru", Camp.TERUTERU, "\uE10A", "\uE10A", "\uE10A", "\uE114", "\uE115", { NoSkill() }, { EmptyConfig }),

    // ==========================================
    // 💘 恋人陣営 (LOVERS)
    // ==========================================
    CUPID("キューピット", "Cupid", Camp.LOVERS, "\uE202", "\uE202", "\uE202", "\uE204", "\uE205", { CupidItem() }, { EmptyConfig }),

    // ==========================================
    // 🔮 第三陣営・死神 (GRIM_REAPER)
    // ==========================================
    GRIM_REAPER("死神", "Shinigami", Camp.GRIM_REAPER, "\uE201", "\uE201", "\uE201", "\uE202", "\uE203", { ShinigamiItem() }, { EmptyConfig });

    val specialItem: SpecialItem
        get() = specialItemFactory()

    // 💡 ゲッターが呼ばれた段階で、必ず初期化が完了している Jinro.instance を引数に渡して安全に評価する
    val config: IRoleConfig
        get() = configFactory(Jinro.instance)
}