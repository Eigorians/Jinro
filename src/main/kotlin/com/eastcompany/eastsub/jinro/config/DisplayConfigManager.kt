package com.eastcompany.eastsub.jinro.config

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.configuration.file.YamlConfiguration
import java.io.File

/**
 * ロビーのテキストディスプレイの設置場所（display.yml）。
 * マップごとではなく、全マップ共通で1か所ずつ持つ。
 */
class DisplayConfigManager(private val plugin: Jinro) {
    private val file = File(plugin.dataFolder, "display.yml")
    private var config = YamlConfiguration.loadConfiguration(file)

    companion object {
        /** ディスプレイの種類（display.yml のキー兼、エンティティの識別名） */
        const val SETTINGS = "settings"
        const val ROLES = "roles"
        const val BUTTON = "button"
        const val LOG = "log"
        const val STATUS = "status"

        // 説明画像（リソースパックの minecraft:setsumei フォント）
        const val SETSUMEI_VILLAGER1 = "setsumei_villager1"
        const val SETSUMEI_VILLAGER2 = "setsumei_villager2"
        const val SETSUMEI_JINRO = "setsumei_jinro"
        const val SETSUMEI_DAISAN = "setsumei_daisan"

        /** 説明画像の種類 → 1枚目のタイルの文字コード（12タイル = 4列×3段） */
        val SETSUMEI_FIRST_CHAR: Map<String, Int> = linkedMapOf(
            SETSUMEI_VILLAGER1 to 0xE100,
            SETSUMEI_VILLAGER2 to 0xE110,
            SETSUMEI_JINRO to 0xE120,
            SETSUMEI_DAISAN to 0xE130,
        )

        val TYPES = listOf(SETTINGS, ROLES, BUTTON, LOG, STATUS) + SETSUMEI_FIRST_CHAR.keys

        fun labelOf(type: String): String = when (type) {
            SETTINGS -> "設定一覧"
            ROLES -> "役職設定"
            BUTTON -> "参加ボタン"
            LOG -> "前回のログ"
            STATUS -> "プレイヤー一覧"
            SETSUMEI_VILLAGER1 -> "説明画像: 村人1"
            SETSUMEI_VILLAGER2 -> "説明画像: 村人2"
            SETSUMEI_JINRO -> "説明画像: 人狼"
            SETSUMEI_DAISAN -> "説明画像: 第三陣営"
            else -> type
        }
    }

    init {
        if (!plugin.dataFolder.exists()) plugin.dataFolder.mkdirs()
        if (!file.exists()) file.createNewFile()
    }

    private fun save() = config.save(file)

    /** 指定した場所をそのまま保存する（マップツール用） */
    fun saveLocation(type: String, loc: Location) {
        writeLocation(type, loc)
        save()
    }

    /** 壁に貼り付けて置いたか（参加ボタン・前回のログは、壁なら固定・それ以外は見る人の方へ回る） */
    fun setOnWall(type: String, onWall: Boolean) {
        config.set("$type.on-wall", onWall)
        save()
    }

    fun isOnWall(type: String): Boolean = config.getBoolean("$type.on-wall", false)

    /** 登録を消す */
    fun removeLocation(type: String) {
        config.set(type, null)
        save()
    }

    fun getLocation(type: String): Location? {
        val worldName = config.getString("$type.world") ?: return null
        val world = Bukkit.getWorld(worldName) ?: return null
        return Location(
            world,
            config.getDouble("$type.x"),
            config.getDouble("$type.y"),
            config.getDouble("$type.z"),
            config.getDouble("$type.yaw").toFloat(),
            config.getDouble("$type.pitch").toFloat()
        )
    }

    /** /jinrodisp set 用：足元の位置から1マス上に保存する（従来どおり） */
    fun saveLocationAboveFeet(type: String, loc: Location) {
        saveLocation(type, loc.clone().add(0.0, 1.0, 0.0))
    }

    // --- 従来の呼び出し口 ---
    fun getSettingsLocation(): Location? = getLocation(SETTINGS)
    fun getRolesLocation(): Location? = getLocation(ROLES)
    fun getButtonLocation(): Location? = getLocation(BUTTON)
    fun getLogLocation(): Location? = getLocation(LOG)
    fun getStatusLocation(): Location? = getLocation(STATUS)

    private fun writeLocation(path: String, loc: Location) {
        config.set("$path.world", loc.world?.name)
        config.set("$path.x", loc.x)
        config.set("$path.y", loc.y)
        config.set("$path.z", loc.z)
        config.set("$path.yaw", loc.yaw.toDouble())
        config.set("$path.pitch", loc.pitch.toDouble())
    }
}
