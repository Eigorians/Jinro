package com.eastcompany.eastsub.jinro.config

import com.eastcompany.eastsub.jinro.game.Role
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin
import java.io.File

class RoleConfigManager(private val plugin: JavaPlugin) {

    companion object {
        // --- JINRO (人狼) ---
        const val DEFAULT_JINRO_SLASH_DAYS = 1
        const val DEFAULT_JINRO_SLASH_MAX = 0
        const val DEFAULT_JINRO_ROAR_SECONDS = 30
        const val DEFAULT_JINRO_ROAR_MAX = 0

        // --- ASSASSIN (アサシン) ---
        const val DEFAULT_ASSASSIN_SLASH_DAYS = 0
        const val DEFAULT_ASSASSIN_SLASH_MAX = 0

        // --- SHUFFLER (シャッフラー) ---
        const val DEFAULT_SHUFFLER_SLASH_DAYS = 1
        const val DEFAULT_SHUFFLER_SLASH_MAX = 0
        const val DEFAULT_SHUFFLER_SHUFFLE_SECONDS = 120
        const val DEFAULT_SHUFFLER_SHUFFLE_MAX = 1

        // --- TRAPPER (罠師) ---
        const val DEFAULT_TRAPPER_PITFALL_SECONDS = 30
        const val DEFAULT_TRAPPER_PITFALL_MAX = 0
        const val DEFAULT_TRAPPER_MAX_SIMULTANEOUS = 4

        // --- URANAI (占い師) ---
        const val DEFAULT_URANAI_COOLDOWN_DAYS = 2
        const val DEFAULT_URANAI_MAX_USES = 0

        // --- REINOU (霊能者) ---
        const val DEFAULT_REINOU_COOLDOWN_DAYS = 1 // 💡 DAYSに変更
        const val DEFAULT_REINOU_MAX_USES = 1

        const val DEFAULT_SHAMAN_COOLDOWN_DAYS = 1 // 💡 DAYSに変更
        const val DEFAULT_SHAMAN_MAX_USES = 1

        // --- KISHI (騎士) ---
        const val DEFAULT_KISHI_COOLDOWN_DAYS = 1
        const val DEFAULT_KISHI_MAX_USES = 1 // 護衛は試合終了まで続くので、初期値は1回

        // --- SOUJIYA (掃除屋) ---
        const val DEFAULT_SOUJIYA_COOLDOWN_DAYS = 1
        const val DEFAULT_SOUJIYA_MAX_USES = 0

        // --- OJOSAMA (お嬢様：お嬢様の一声) 元のデータパックと同じく 回復1日・1回 ---
        const val DEFAULT_OJOSAMA_COOLDOWN_DAYS = 1
        const val DEFAULT_OJOSAMA_MAX_USES = 1

        // --- MEROS (走れメロス) 元のデータパックと同じく 停止許容3秒・報酬まで12分 ---
        const val DEFAULT_MEROS_STOP_SECONDS = 3
        const val DEFAULT_MEROS_REWARD_MINUTES = 12

        // --- PONKOTSU (ポンコツ) ---
        const val DEFAULT_PONKOTSU_IS_WEREWOLF_ROLE = true
        val DEFAULT_PONKOTSU_SELECTABLE_ROLES = listOf(
            Role.URANAI,
            Role.REINOU,
            Role.SHAMAN,
            Role.SOUJIYA,
            Role.SAIBAN,
            Role.KISHI
        )

        // --- SAIBAN (裁判官) ---
        const val DEFAULT_SAIBAN_DURATION_SECONDS = 120
        const val DEFAULT_SAIBAN_SKIP_HANGING = true
        const val DEFAULT_SAIBAN_VANISH_GRAVE_AFTER_TRIAL = false

        // --- MAGICAL_GIRL (魔法少女) ---
        const val DEFAULT_MAGICAL_GIRL_IS_DUMMY_ROLE = false
        val DEFAULT_MAGICAL_GIRL_SELECTABLE_ROLES = listOf(
            Role.URANAI,
            Role.REINOU,
            Role.SHAMAN,
            Role.SOUJIYA,
            Role.SAIBAN,
            Role.KISHI
        )
    }

    private val configFile = File(plugin.dataFolder, "role.yml")
    private lateinit var config: YamlConfiguration

    lateinit var roleData: RoleConfig
        private set

    init {
        loadConfig()
    }

    fun loadConfig() {
        if (!plugin.dataFolder.exists()) {
            plugin.dataFolder.mkdirs()
        }

        if (!configFile.exists()) {
            plugin.saveResource("role.yml", false)
        }

        config = YamlConfiguration.loadConfiguration(configFile)
        mapToClass()
    }

    private fun mapToClass() {
        // ポンコツの職業リスト読み込み
        val rawRoleStrings = config.getStringList("ponkotsu.selectable_roles")
        val loadedRoles = if (rawRoleStrings.isEmpty()) {
            DEFAULT_PONKOTSU_SELECTABLE_ROLES
        } else {
            rawRoleStrings.mapNotNull { name ->
                runCatching { Role.valueOf(name.uppercase()) }.getOrNull()
            }
        }
        val rawMagicalRoles = config.getStringList("magical_girl.selectable_roles")
        val loadedMagicalRoles = if (rawMagicalRoles.isEmpty()) {
            DEFAULT_MAGICAL_GIRL_SELECTABLE_ROLES
        } else {
            rawMagicalRoles.mapNotNull { name ->
                runCatching { Role.valueOf(name.uppercase()) }.getOrNull()
            }
        }

        roleData = RoleConfig(
            jinro = JinroConfig(
                slashDays = config.getInt("werewolf.slash.cooldown_days", DEFAULT_JINRO_SLASH_DAYS),
                slashMax = config.getInt("werewolf.slash.max_uses", DEFAULT_JINRO_SLASH_MAX),
                roarSeconds = config.getInt("werewolf.roar.cooldown_seconds", DEFAULT_JINRO_ROAR_SECONDS),
                roarMax = config.getInt("werewolf.roar.max_uses", DEFAULT_JINRO_ROAR_MAX)
            ),
            assassin = AssassinConfig(
                slashDays = config.getInt("assassin.slash.cooldown_days", DEFAULT_ASSASSIN_SLASH_DAYS),
                slashMax = config.getInt("assassin.slash.max_uses", DEFAULT_ASSASSIN_SLASH_MAX)
            ),
            shuffler = ShufflerConfig(
                slashDays = config.getInt("shuffler.slash.cooldown_days", DEFAULT_SHUFFLER_SLASH_DAYS),
                slashMax = config.getInt("shuffler.slash.max_uses", DEFAULT_SHUFFLER_SLASH_MAX),
                shuffleSeconds = config.getInt("shuffler.shuffle.cooldown_seconds", DEFAULT_SHUFFLER_SHUFFLE_SECONDS),
                shuffleMax = config.getInt("shuffler.shuffle.max_uses", DEFAULT_SHUFFLER_SHUFFLE_MAX)
            ),
            trapper = TrapperConfig(
                pitfallSeconds = config.getInt("trapper.pitfall.cooldown_seconds", DEFAULT_TRAPPER_PITFALL_SECONDS),
                pitfallMax = config.getInt("trapper.pitfall.max_uses", DEFAULT_TRAPPER_PITFALL_MAX),
                maxSimultaneous = config.getInt("trapper.pitfall.max_simultaneous", DEFAULT_TRAPPER_MAX_SIMULTANEOUS)
            ),
            uranai = UranaiConfig(
                cooldownDays = config.getInt("seer.divination.cooldown_days", DEFAULT_URANAI_COOLDOWN_DAYS),
                maxUses = config.getInt("seer.divination.max_uses", DEFAULT_URANAI_MAX_USES)
            ),
            reinou = ReinouConfig(
                // 💡 パスを cooldown_days に修正
                cooldownDays = config.getInt("medium.necromancy.cooldown_days", DEFAULT_REINOU_COOLDOWN_DAYS),
                maxUses = config.getInt("medium.necromancy.max_uses", DEFAULT_REINOU_MAX_USES)
            ),
            shaman = ShamanConfig(
                // 💡 パスを cooldown_days に修正
                cooldownDays = config.getInt("shaman.necromancy.cooldown_days", DEFAULT_SHAMAN_COOLDOWN_DAYS),
                maxUses = config.getInt("shaman.necromancy.max_uses", DEFAULT_SHAMAN_MAX_USES)
            ),
            kishi = KishiConfig(
                cooldownDays = config.getInt("knight.protection.cooldown_days", DEFAULT_KISHI_COOLDOWN_DAYS),
                maxUses = config.getInt("knight.protection.max_uses", DEFAULT_KISHI_MAX_USES)
            ),
            soujiya = SoujiyaConfig(
                cooldownDays = config.getInt("cleaner.cleanup.cooldown_days", DEFAULT_SOUJIYA_COOLDOWN_DAYS),
                maxUses = config.getInt("cleaner.cleanup.max_uses", DEFAULT_SOUJIYA_MAX_USES)
            ),
            ponkotsu = PonkotsuConfig(
                isWerewolfRole = config.getBoolean("ponkotsu.is_werewolf_role", DEFAULT_PONKOTSU_IS_WEREWOLF_ROLE),
                selectableRoles = loadedRoles
            ),
            saiban = SaibanConfig(
                durationSeconds = config.getInt("judge.trial.duration_seconds", DEFAULT_SAIBAN_DURATION_SECONDS),
                skipHanging = config.getBoolean("judge.trial.skip_hanging", DEFAULT_SAIBAN_SKIP_HANGING),
                vanishGraveAfterTrial = config.getBoolean("judge.trial.vanish_grave_after_trial", DEFAULT_SAIBAN_VANISH_GRAVE_AFTER_TRIAL)
            ),
            magicalGirl = MagicalGirlConfig(
                isDummyRole = config.getBoolean("magical_girl.is_dummy_role", DEFAULT_MAGICAL_GIRL_IS_DUMMY_ROLE),
                selectableRoles = loadedMagicalRoles // 💡 反映
            ),
            ojousama = OjousamaConfig(
                cooldownDays = config.getInt("ojousama.order.cooldown_days", DEFAULT_OJOSAMA_COOLDOWN_DAYS),
                maxUses = config.getInt("ojousama.order.max_uses", DEFAULT_OJOSAMA_MAX_USES)
            ),
            meros = MerosConfig(
                stopSeconds = config.getInt("meros.run.stop_seconds", DEFAULT_MEROS_STOP_SECONDS),
                rewardMinutes = config.getInt("meros.run.reward_minutes", DEFAULT_MEROS_REWARD_MINUTES)
            )
        )
    }
    fun updateAndSave(path: String, value: Any) {
        config.set(path, value)
        runCatching {
            config.save(configFile)
            // 再ロードしてメモリ上の roleData を最新にする
            mapToClass()
        }.onFailure {
            plugin.logger.severe("role.yml の保存に失敗しました: ${it.message}")
        }
    }
    // RoleConfigManager 内に追記または確認してください

    fun updateAndSaveList(path: String, value: List<String>) {
        config.set(path, value)
        runCatching {
            config.save(configFile)
            mapToClass() // メモリデータを最新に同期
        }.onFailure {
            plugin.logger.severe("role.yml の保存に失敗しました: ${it.message}")
        }
    }
    /** 複数の値をまとめて書き込み、1回だけ保存する（設定ウィンドウ用） */
    fun updateAndSaveAll(values: Map<String, Any>) {
        values.forEach { (path, value) -> config.set(path, value) }
        runCatching {
            config.save(configFile)
            mapToClass()
        }.onFailure {
            plugin.logger.severe("role.yml の保存に失敗しました: ${it.message}")
        }
    }

    // スキルごとのクールダウン日数・回数上限は、各スキルアイテムの abilityValues() に移動した
}