package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.DisplayConfigManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.TextDisplay
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.AxisAngle4f
import org.joml.Vector3f

/**
 * ロビーのテキストディスプレイ（設定一覧・役職設定・参加ボタン・前回のログ・プレイヤー一覧）。
 * 設置場所は display.yml（全マップ共通）。向きはすべて固定（回転しない）。
 */
class TextDisplayManager(private val plugin: Jinro) {

    val displayRoleKey = NamespacedKey(plugin, "jinro_display_role")

    val joinCommand = "jinroclick select participant"

    /** クリック判定用 Interaction の識別名 */
    companion object {
        const val BUTTON_INTERACTION = "button_interaction"
        const val LOG_INTERACTION = "log_interaction"
        /** 説明画像の役職カードのクリック範囲（後ろに役職名が付く） */
        const val SETSUMEI_CLICK_PREFIX = "setsumei_click:"
    }

    // ─── 説明画像 ───
    private val setsumeiFont = net.kyori.adventure.key.Key.key("minecraft:setsumei")
    private val SETSUMEI_SCALE = 0.5f // 約 6 x 3.4 ブロック（元の 0.25 の2倍）

    /**
     * 画像は3段のうち2段分が置いた位置より下にはみ出す（下端は 180px 下 = 4.5ブロック × scale）。
     * 大きくした分だけ持ち上げて、下端の位置を 0.25 のときと同じにする。
     */
    private val SETSUMEI_LIFT = (SETSUMEI_SCALE - 0.25f) * 4.5f

    /**
     * クリック範囲の横の微調整（ブロック）。正の値で、画像を正面から見て右へずらす。
     * F3+B で当たり判定の枠を見ながら、カードとずれていたらここで合わせる。
     */
    private val SETSUMEI_CLICK_SHIFT = 0.0

    /**
     * 説明画像の文字列（4列×3段のタイル）。
     * 各タイルの後ろに \uF801（-1）を入れて隙間を消し、段の終わりに \uF802（-480）で左端へ戻す。
     */
    private fun setsumeiText(firstChar: Int): String = buildString {
        for (row in 0 until 3) {
            if (row > 0) append('\uF802')
            for (col in 0 until 4) {
                append((firstChar + row * 4 + col).toChar())
                append('\uF801')
            }
        }
    }

    // 半透明の黒背景（アルファ 0x60 ≒ 37%）。参加ボタン用
    private val panelBackground = Color.fromARGB(0x60, 0, 0, 0)
    // 役職説明の画像と同じ羊皮紙色の背景。設定一覧・役職設定・プレイヤー一覧・前回のログ用（文字は LightPanelColors で濃い色にする）
    private val lightBackground = Color.fromARGB(0xEE, 0xF5, 0xEB, 0xD6)
    private val LIGHT_ROLES = setOf(DisplayConfigManager.SETTINGS, DisplayConfigManager.ROLES, DisplayConfigManager.STATUS, DisplayConfigManager.LOG)

    /** 白背景のディスプレイなら文字の色を濃くする */
    private fun styled(role: String, text: Component): Component =
        if (role in LIGHT_ROLES) com.eastcompany.eastsub.jinro.manager.utils.LightPanelColors.convert(text) else text

    /**
     * 文字ディスプレイ共通の見た目。
     * 一覧系は左揃え・広めの行幅にして、長い行が勝手に折り返されないようにする。
     */
    private fun TextDisplay.applyPanelStyle(role: String, scale: Float, alignLeft: Boolean) {
        billboard = Display.Billboard.FIXED // 回転させず、設置した向きのまま
        val light = role in LIGHT_ROLES
        backgroundColor = if (light) lightBackground else panelBackground
        isShadowed = !light // 白背景では影があると文字がにじむ
        isSeeThrough = false
        lineWidth = 400
        alignment = if (alignLeft) TextDisplay.TextAlignment.LEFT else TextDisplay.TextAlignment.CENTER
        viewRange = 1.5f
        transformation = Transformation(
            Vector3f(0f, 0f, 0f), AxisAngle4f(), Vector3f(scale, scale, scale), AxisAngle4f()
        )
        persistentDataContainer.set(displayRoleKey, PersistentDataType.STRING, role)
    }

    private fun spawnPanel(loc: Location, role: String, scale: Float, alignLeft: Boolean, initial: Component = Component.empty()) {
        loc.world?.spawn(loc, TextDisplay::class.java) { display ->
            display.text(styled(role, initial))
            display.applyPanelStyle(role, scale, alignLeft)
        }
    }

    /**
     * 参加ボタンの向き。
     * 壁に貼り付けて置いたときは壁に固定、地面・空中に置いたときは見る人の方へ回す（縦軸だけ回る）
     */
    private fun applyButtonBillboard(loc: Location, role: String) {
        val board = if (plugin.displayConfigManager.isOnWall(role)) Display.Billboard.FIXED else Display.Billboard.VERTICAL
        loc.world?.getNearbyEntitiesByType(TextDisplay::class.java, loc, 0.1)
            ?.filter { it.persistentDataContainer.get(displayRoleKey, PersistentDataType.STRING) == role }
            ?.forEach { it.billboard = board }
    }

    /** 設定一覧・役職設定・プレイヤー一覧を、登録した場所からどれだけ上に出すか */
    private val PANEL_LIFT = 0.0
    /** 壁に貼ったディスプレイを、登録した場所からどれだけ上に出すか（どの種類も） */
    private val WALL_LIFT = 0.5

    /** 出す場所：登録した場所 ＋ 壁なら WALL_LIFT ＋ 種類ごとの上乗せ */
    private fun placeOf(type: String, extra: Double = 0.0): Location? {
        val config = plugin.displayConfigManager
        val loc = config.getLocation(type) ?: return null
        return loc.clone().add(0.0, (if (config.isOnWall(type)) WALL_LIFT else 0.0) + extra, 0.0)
    }

    /** 参加ボタンを、登録した場所からどれだけ上に出すか */
    private val BUTTON_LIFT = 0.25

    private fun spawnClickArea(loc: Location, role: String, width: Float, height: Float) {
        loc.world?.spawn(loc, Interaction::class.java) { interaction ->
            interaction.interactionWidth = width
            interaction.interactionHeight = height
            interaction.isResponsive = true
            interaction.persistentDataContainer.set(displayRoleKey, PersistentDataType.STRING, role)
        }
    }

    /**
     * Configに保存されている座標からディスプレイを一括出現させる
     */
    fun spawnAll() {
        // 重複出現を防ぐため、実行時に一度ワールド内のエンティティをクリアする
        deleteAllEntities()

        val config = plugin.displayConfigManager

        // 1. 設定一覧（時間・ルール）
        placeOf(DisplayConfigManager.SETTINGS, PANEL_LIFT)?.let { loc ->
            spawnPanel(loc, DisplayConfigManager.SETTINGS, 1.2f, alignLeft = true, Component.text("設定を読み込み中…", NamedTextColor.GRAY))
        }

        // 2. 役職設定（役職構成と各役職の設定）
        placeOf(DisplayConfigManager.ROLES, PANEL_LIFT)?.let { loc ->
            spawnPanel(loc, DisplayConfigManager.ROLES, 1.2f, alignLeft = true, Component.text("設定を読み込み中…", NamedTextColor.GRAY))
        }

        // 3. 参加ボタン（試合前だけ表示。募集前は「募集」、募集中は「参加」。切り替えは DisplayManager）
        // 参加ボタンは、登録した場所から BUTTON_LIFT マス上に出す
        placeOf(DisplayConfigManager.BUTTON, BUTTON_LIFT)?.let { loc ->
            spawnPanel(
                loc, DisplayConfigManager.BUTTON, 1.0f, alignLeft = false,
                Component.text()
                    .append(Component.text("▶ クリックで参加 ◀", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, true))
                    .append(Component.newline())
                    .append(Component.text("右クリック", NamedTextColor.GRAY))
                    .build()
            )
            applyButtonBillboard(loc, DisplayConfigManager.BUTTON)
            spawnClickArea(loc, BUTTON_INTERACTION, 1.4f, 0.8f)
        }

        // 4. 前回のログ（ログがあるときだけ表示。クリックでログの本がもらえる）
        // 設定一覧と同じ：羊皮紙色の背景・回転しない（置いた向きのまま）・同じ高さ
        placeOf(DisplayConfigManager.LOG, PANEL_LIFT)?.let { loc ->
            spawnPanel(loc, DisplayConfigManager.LOG, 1.0f, alignLeft = false)
            spawnClickArea(loc, LOG_INTERACTION, 1.4f, 0.8f)
        }

        // 5. プレイヤー一覧
        placeOf(DisplayConfigManager.STATUS, PANEL_LIFT)?.let { loc ->
            spawnPanel(loc, DisplayConfigManager.STATUS, 1.0f, alignLeft = true)
        }

        // 6. 説明画像（中身は固定なので、出すときに一度だけ文字を入れる）
        DisplayConfigManager.SETSUMEI_FIRST_CHAR.forEach { (type, firstChar) ->
            placeOf(type)?.let { loc ->
                loc.world?.spawn(loc, TextDisplay::class.java) { display ->
                    display.text(Component.text(setsumeiText(firstChar)).font(setsumeiFont))
                    display.billboard = Display.Billboard.FIXED
                    display.backgroundColor = Color.fromARGB(0, 0, 0, 0) // 背景なし
                    display.isShadowed = false
                    display.isSeeThrough = false
                    display.lineWidth = 1000 // 既定の200だと画像が折り返される
                    display.viewRange = 1.5f
                    display.transformation = Transformation(
                        Vector3f(0f, SETSUMEI_LIFT, 0f), AxisAngle4f(), Vector3f(SETSUMEI_SCALE, SETSUMEI_SCALE, SETSUMEI_SCALE), AxisAngle4f()
                    )
                    display.persistentDataContainer.set(displayRoleKey, PersistentDataType.STRING, type)
                }
                spawnSetsumeiClickAreas(type, loc)
            }
        }

        // 出した直後に中身と表示・非表示を最新にする
        DisplayManager.refreshAll()
    }

    /**
     * 説明画像の役職カードの上に、クリック範囲（Interaction）を置く。
     *
     * 画像の大きさ（フォント単位）：幅 480 × 高さ 270。1単位 = scale / 40 ブロック。
     * マスク画像（960x540）の 1px = 0.5 単位。
     * 画像の上端は、置いた位置から 93 単位上（1段目の ascent 90 ＋ 行の高さぶん）。
     */
    private fun spawnSetsumeiClickAreas(type: String, loc: Location) {
        val areas = SetsumeiClickAreas.byType[type] ?: return
        val world = loc.world ?: return
        val unit = SETSUMEI_SCALE / 40.0 // 1フォント単位のブロック数

        // 文字の表が向いている方向と、正面から見たときの右方向
        val frontYaw = Math.toRadians((loc.yaw + com.eastcompany.eastsub.jinro.listener.DisplayTools.FACING_OFFSET).toDouble())
        val frontX = -Math.sin(frontYaw)
        val frontZ = Math.cos(frontYaw)
        val rightX = frontZ
        val rightZ = -frontX

        for (area in areas) {
            val role = area.role ?: continue
            val left = area.x1 / 2.0 - 240.0          // 画像の中央からの横位置（単位）
            val right = (area.x2 + 1) / 2.0 - 240.0
            val top = 93.0 - area.y1 / 2.0            // 置いた位置からの高さ（単位）
            val bottom = 93.0 - (area.y2 + 1) / 2.0

            val cardWidth = (right - left) * unit
            val height = (top - bottom) * unit

            // Interaction の当たり判定は上から見て正方形（幅＝奥行き）。
            // 横長のカードを1つの箱にすると手前に大きく飛び出すので、カードの高さくらいの幅の箱を横に並べて埋める
            val count = maxOf(1, Math.ceil(cardWidth / height).toInt())
            val boxWidth = cardWidth / count
            // 箱は奥行きもあるので、前の面が画像の面にそろうよう、奥（表の反対側）へ半分ずらす。
            // （箱が手前に飛び出していると、斜めから押したときに隣のカードの箱に当たってしまう）
            val back = boxWidth / 2
            for (i in 0 until count) {
                val side = left * unit + boxWidth * (i + 0.5) + SETSUMEI_CLICK_SHIFT // 画像の中央からの横位置（ブロック）
                val boxLoc = Location(
                    world,
                    loc.x + rightX * side - frontX * back,
                    loc.y + SETSUMEI_LIFT + bottom * unit,
                    loc.z + rightZ * side - frontZ * back
                )
                world.spawn(boxLoc, Interaction::class.java) { interaction ->
                    interaction.interactionWidth = boxWidth.toFloat()
                    interaction.interactionHeight = height.toFloat()
                    interaction.isResponsive = true
                    interaction.persistentDataContainer.set(displayRoleKey, PersistentDataType.STRING, SETSUMEI_CLICK_PREFIX + role.name)
                }
            }
        }
    }

    /** 指定した種類のディスプレイの文字を書き換える */
    fun updateDisplayText(role: String, newComponent: Component) {
        val text = styled(role, newComponent)
        forEachDisplay(role) { it.text(text) }
    }

    /** 指定した種類のディスプレイを表示する／隠す */
    fun setDisplayVisible(role: String, visible: Boolean) {
        forEachDisplay(role) { if (it.isVisibleByDefault != visible) it.isVisibleByDefault = visible }
    }

    private fun forEachDisplay(role: String, action: (TextDisplay) -> Unit) {
        for (world in plugin.server.worlds) {
            for (entity in world.getEntitiesByClass(TextDisplay::class.java)) {
                if (entity.persistentDataContainer.get(displayRoleKey, PersistentDataType.STRING) == role) {
                    action(entity)
                }
            }
        }
    }

    /**
     * 登録されたディスプレイの場所だけをピンポイントでロードして削除する（Configはリセットしない）
     */
    fun deleteAllEntities() {
        val config = plugin.displayConfigManager
        val locations = DisplayConfigManager.TYPES.mapNotNull { config.getLocation(it) }

        for (loc in locations) {
            loc.world ?: continue
            // 説明画像のクリック範囲は数ブロック横に広がるので、周りのチャンクも見る
            val world = loc.world ?: continue
            val cx = loc.blockX shr 4
            val cz = loc.blockZ shr 4
            for (dx in -1..1) for (dz in -1..1) {
                // チャンクをロード（falseは「生成はしない」というフラグ）
                val chunk = world.getChunkAt(cx + dx, cz + dz)
                if (!chunk.isLoaded) {
                    chunk.load(false)
                }

                // このチャンク内のエンティティから、キーを持つものだけを探して削除
                for (entity in chunk.entities) {
                    if (entity.persistentDataContainer.has(displayRoleKey, PersistentDataType.STRING)) {
                        entity.remove()
                    }
                }
            }
        }
    }
}
