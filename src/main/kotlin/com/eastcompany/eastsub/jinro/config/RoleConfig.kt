package com.eastcompany.eastsub.jinro.config

import com.eastcompany.eastsub.jinro.game.Role

// すべてのConfigをEnumで統一して扱うためのインターフェース
interface IRoleConfig

// 設定を持たない役職用の空Config
object EmptyConfig : IRoleConfig

data class RoleConfig(
    val jinro: JinroConfig,
    val assassin: AssassinConfig,
    val shuffler: ShufflerConfig,
    val trapper: TrapperConfig,
    val uranai: UranaiConfig,
    val reinou: ReinouConfig,
    val shaman: ShamanConfig,
    val kishi: KishiConfig,
    val soujiya: SoujiyaConfig,
    val ponkotsu: PonkotsuConfig,
    val saiban: SaibanConfig,
    val magicalGirl: MagicalGirlConfig,
    val ojousama: OjousamaConfig,
    val meros: MerosConfig
)

// 💡 役職Enumの名前に完全に合わせたConfigクラス定義
data class JinroConfig(val slashDays: Int, val slashMax: Int, val roarSeconds: Int, val roarMax: Int) : IRoleConfig
data class AssassinConfig(val slashDays: Int, val slashMax: Int) : IRoleConfig
data class ShufflerConfig(val slashDays: Int, val slashMax: Int, val shuffleSeconds: Int, val shuffleMax: Int) : IRoleConfig
data class TrapperConfig(val pitfallSeconds: Int, val pitfallMax: Int, val maxSimultaneous: Int) : IRoleConfig
data class UranaiConfig(val cooldownDays: Int, val maxUses: Int) : IRoleConfig
data class ReinouConfig(val cooldownDays: Int, val maxUses: Int) : IRoleConfig
data class ShamanConfig(val cooldownDays: Int, val maxUses: Int) : IRoleConfig
data class KishiConfig(val cooldownDays: Int, val maxUses: Int) : IRoleConfig
data class SoujiyaConfig(val cooldownDays: Int, val maxUses: Int) : IRoleConfig
data class OjousamaConfig(val cooldownDays: Int, val maxUses: Int) : IRoleConfig
/** 走れメロス：stopSeconds 秒止まると死ぬ（0 なら死なない）。rewardMinutes 分走り続けると報酬（0 なら報酬なし） */
data class MerosConfig(val stopSeconds: Int, val rewardMinutes: Int) : IRoleConfig
data class PonkotsuConfig(val isWerewolfRole: Boolean, val selectableRoles: List<Role>) : IRoleConfig
data class SaibanConfig(val durationSeconds: Int, val skipHanging: Boolean, val vanishGraveAfterTrial: Boolean) : IRoleConfig
data class MagicalGirlConfig(
    val isDummyRole: Boolean,
    val selectableRoles: List<Role> // 💡 追加
) : IRoleConfig