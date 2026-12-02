package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.config.DisplayConfigManager
import org.bukkit.Material
import org.bukkit.block.BlockFace

/**
 * マップツールのうち、ロビーのテキストディスプレイを設置するツール。
 * ディスプレイの場所はマップに依存せず、全マップ共通（display.yml）。
 */
object DisplayTools {

    /** ツールのアイテム → ディスプレイの種類 */
    val byMaterial: Map<Material, String> = linkedMapOf(
        Material.OAK_SIGN to DisplayConfigManager.SETTINGS,
        Material.BIRCH_SIGN to DisplayConfigManager.ROLES,
        Material.STONE_BUTTON to DisplayConfigManager.BUTTON,
        // 書ける本だと、右クリックした瞬間に本の画面が開いてしまうので普通の本にする
        Material.BOOK to DisplayConfigManager.LOG,
        Material.NAME_TAG to DisplayConfigManager.STATUS,
        // 説明画像
        Material.LIME_BANNER to DisplayConfigManager.SETSUMEI_VILLAGER1,
        Material.GREEN_BANNER to DisplayConfigManager.SETSUMEI_VILLAGER2,
        Material.RED_BANNER to DisplayConfigManager.SETSUMEI_JINRO,
        Material.PURPLE_BANNER to DisplayConfigManager.SETSUMEI_DAISAN,
    )

    fun typeOf(material: Material): String? = byMaterial[material]

    /**
     * 文字の表面が向く方角 → TextDisplay の yaw。
     * （yaw 0 = 南向き。表と裏が逆に見える場合はここに 180 を足す）
     */
    const val FACING_OFFSET = 0f

    fun yawFacing(face: BlockFace): Float = FACING_OFFSET + when (face) {
        BlockFace.SOUTH -> 0f
        BlockFace.WEST -> 90f
        BlockFace.NORTH -> 180f
        BlockFace.EAST -> -90f
        else -> 0f
    }

    /** プレイヤーが見ている方向に文字の表を向ける yaw（90度単位） */
    fun yawLookingDirection(playerYaw: Float): Float =
        FACING_OFFSET + Math.round(playerYaw / 90f) * 90f

    /** プレイヤーの方を向く yaw（90度単位） */
    fun yawTowardPlayer(playerYaw: Float): Float =
        FACING_OFFSET + Math.round((playerYaw + 180f) / 90f) * 90f
}
