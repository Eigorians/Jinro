package com.eastcompany.eastsub.jinro.command.jinroclick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.command.jinro.SubCommand
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import io.papermc.paper.command.brigadier.CommandSourceStack
import io.papermc.paper.command.brigadier.Commands
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

class MapToolClickCommand : SubCommand {
    override val name: String = "maptool"
    private val plugin: Jinro get() = Jinro.instance

    /**
     * /jinroclick maptool            : ツールの種類を選ぶボタンを出す
     * /jinroclick maptool map        : マップ設定ツール（ロビー・ショップ・裁判所・マップ範囲など）
     * /jinroclick maptool resource   : 資源設定ツール
     * /jinroclick maptool gimmick    : マップギミック設定ツール（石版・転移の炎・風車）
     * /jinroclick maptool lobby      : ロビー設定ツール（ロビー・ディスプレイ。全マップ共通）
     */
    override fun register(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name)
            .executes { context ->
                val sender = context.source.sender as? Player ?: return@executes 1
                sendMenu(sender)
                1
            }
            .then(Commands.literal("map").executes { context ->
                val sender = context.source.sender as? Player ?: return@executes 1
                giveMapTools(sender)
                1
            })
            .then(Commands.literal("resource").executes { context ->
                val sender = context.source.sender as? Player ?: return@executes 1
                giveResourceTools(sender)
                1
            })
            .then(Commands.literal("gimmick").executes { context ->
                val sender = context.source.sender as? Player ?: return@executes 1
                giveGimmickTools(sender)
                1
            })
            .then(Commands.literal("quest").executes { context ->
                val sender = context.source.sender as? Player ?: return@executes 1
                giveQuestTools(sender)
                1
            })
            .then(Commands.literal("lobby").executes { context ->
                val sender = context.source.sender as? Player ?: return@executes 1
                giveLobbyTools(sender)
                1
            })
            .then(Commands.literal("display").executes { context -> // 古い名前（ロビー設定と同じ）
                val sender = context.source.sender as? Player ?: return@executes 1
                giveLobbyTools(sender)
                1
            })
    }

    /** ツールの種類を選ぶボタン */
    fun sendMenu(sender: Player) {
        // 設定画面（/jinro setting）と同じ画像ボタン（リソースパックの font/ui）。色はボタンごとの色味
        fun button(glyph: String, sub: String, hover: String, rgb: Int) =
            Component.text(glyph, net.kyori.adventure.text.format.TextColor.color(rgb))
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/jinroclick maptool $sub"))
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Component.text("ツールを入手: $hover")))
        val space = Component.text(" ")

        sender.sendMessage(Component.text()
            .append(button("", "map", "ショップ・裁判所・地下・処刑場・マップ範囲・基準点", 0x8FE3FF)).append(space)
            .append(button("", "resource", "花・チェスト・鉄鉱石・木・小麦・キノコ", 0x9DF29D)).append(space)
            .append(button("", "gimmick", "石版・転移の炎・風車・クリスタル・緊急裁判の呼び鈴", 0x7FE0D0))
            .build())
        sender.sendMessage(Component.text()
            .append(button("", "quest", "納品BOX・空・果実・水晶・落盤・隠し扉・スイッチ・剣の台座", 0xFFC266)).append(space)
            .append(button("", "lobby", "ロビー・設定一覧・役職設定・参加ボタン・前回のログ・プレイヤー一覧・役職説明（全マップ共通）", 0xE0A8FF))
            .build())
    }

    private fun giveMapTools(sender: Player) {
        clearTools(sender)
        val currentMap = plugin.configManager.gameConfig.selectedMap
        // 基本ツール
        // 種類ごとのショップ
        com.eastcompany.eastsub.jinro.item.shop.ShopCategory.entries.forEach { category ->
            sender.inventory.addItem(createTool(category.toolMaterial, "ショップ登録ツール [${category.label}]", currentMap, "右クリック: 追加 / 左クリック: 2マス以内削除"))
        }
        sender.inventory.addItem(createTool(Material.IRON_SWORD, "裁判所登録ツール", currentMap, "右クリック: 裁判所位置を登録 (1箇所)"))
        sender.inventory.addItem(createTool(Material.BONE, "地下範囲指定ツール", currentMap, "右クリック: 地下のY座標基準位置を指定"))
        sender.inventory.addItem(createTool(Material.NETHERITE_SWORD, "処刑場登録ツール", currentMap, "右クリック: 処刑用位置を登録 (1箇所)")) // ✨ 追加
        sender.inventory.addItem(createTool(Material.GOLDEN_AXE, "マップ範囲ツール", currentMap, "左クリック: 角1 / 右クリック: 角2（ブロックをクリックしたらそのブロック、空中で振ったら自分のいる場所）。範囲の中の歩ける場所がスポーン・地上の地点になる"))
        sender.inventory.addItem(createTool(Material.LODESTONE, "基準点ツール", currentMap, "置く: 置いた場所を基準点に追加（複数置ける。どれかから歩いて行ける場所を調べる） / 左クリック: 見ている基準点を消す。持っている間、範囲内なら歩ける地面が緑に光る"))
        sender.sendMessage(Component.text("「${currentMap}」用のマップ設定ツールを付与しました。", NamedTextColor.GREEN))
    }

    /** マップギミック（石版・転移の炎・風車） */
    private fun giveGimmickTools(sender: Player) {
        clearTools(sender)
        val currentMap = plugin.configManager.gameConfig.selectedMap
        sender.inventory.addItem(createTool(Material.CHISELED_DEEPSLATE, "石版登録ツール", currentMap, "置く: 石版（datapack と同じモデル）を置く・置いた人の方を向く / 左クリック: 見ている石版を消す（試合中に右クリックすると全員の生存／死亡がわかる）"))
        sender.inventory.addItem(createTool(Material.WIND_CHARGE, "風車ツール", currentMap, "右クリック: クリックしたブロックの手前に風車の羽根を置く（自分の方を向く） / 左クリック: 5マス以内の風車を消す"))
        // 転移の炎：1本のツールで番号を切り替える（同じ番号の炎どうしでワープする）
        sender.inventory.addItem(createTool(Material.SOUL_TORCH, "転移の炎ツール [1番]", currentMap,
            com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.TOOL_USAGE).apply {
            editMeta { it.persistentDataContainer.set(com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.TOOL_GROUP_KEY, org.bukkit.persistence.PersistentDataType.INTEGER, 1) }
        })
        sender.inventory.addItem(createTool(Material.BELL, "緊急裁判の呼び鈴ツール", currentMap, "置く: 呼び鈴を置く（裁判官が死んだあと、後任が1度だけ鳴らして緊急裁判を招集できる） / 左クリック: 見ている呼び鈴を消す"))
        // クリスタル：1本のツールでモード（本体・柱・デバフ地点）を切り替える
        sender.inventory.addItem(createTool(Material.AMETHYST_SHARD, "クリスタルツール [クリスタル本体]", currentMap,
            com.eastcompany.eastsub.jinro.game.gimmick.Crystal.TOOL_USAGE).apply {
            editMeta { it.persistentDataContainer.set(com.eastcompany.eastsub.jinro.game.gimmick.Crystal.TOOL_MODE_KEY, org.bukkit.persistence.PersistentDataType.STRING, "CORE") }
        })
        sender.sendMessage(Component.text("「${currentMap}」用のギミック設定ツールを付与しました。", NamedTextColor.GREEN))
    }

    private fun giveResourceTools(sender: Player) {
        clearTools(sender)
        val currentMap = plugin.configManager.gameConfig.selectedMap
        // 資源ツール
        sender.inventory.addItem(createTool(Material.POPPY, "資源登録ツール [花]", currentMap, "右クリック: 置く感覚で登録（その資源のブロックならその場所） / 左クリック: 見ている地点を削除"))
        sender.inventory.addItem(createTool(Material.CHEST, "資源登録ツール [チェスト]", currentMap, "右クリック: 置く感覚で登録（その資源のブロックならその場所） / 左クリック: 見ている地点を削除"))
        sender.inventory.addItem(createTool(Material.IRON_ORE, "資源登録ツール [鉄鉱石]", currentMap, "右クリック: 置く感覚で登録（その資源のブロックならその場所） / 左クリック: 見ている地点を削除"))
        sender.inventory.addItem(createTool(Material.OAK_LOG, "資源登録ツール [木]", currentMap, "右クリック: 置く感覚で登録（その資源のブロックならその場所） / 左クリック: 見ている地点を削除"))
        sender.inventory.addItem(createTool(Material.WHEAT, "資源登録ツール [小麦]", currentMap, "右クリック: 置く感覚で登録（その資源のブロックならその場所） / 左クリック: 見ている地点を削除")) // ✨ 追加
        sender.inventory.addItem(createTool(Material.RED_MUSHROOM, "資源登録ツール [キノコ]", currentMap, "右クリック: 置く感覚で登録（その資源のブロックならその場所） / 左クリック: 見ている地点を削除"))
        sender.sendMessage(Component.text("「${currentMap}」用の資源設定ツールを付与しました。", NamedTextColor.GREEN))
    }

    private fun giveQuestTools(sender: Player) {
        clearTools(sender)
        val currentMap = plugin.configManager.gameConfig.selectedMap
        // 「地上」はマップ範囲＋基準点（到達可能マップ）から自動で決まるので、ツールは配らない
        com.eastcompany.eastsub.jinro.game.quest.QuestPoint.entries.filter { it != com.eastcompany.eastsub.jinro.game.quest.QuestPoint.GROUND }.forEach { point ->
            sender.inventory.addItem(createTool(point.tool, "クエスト地点登録ツール [${point.label}]", currentMap,
                "${point.usage} / 右クリック: 追加 / 左クリック: 3マス以内削除"))
        }
        sender.sendMessage(Component.text("「${currentMap}」用のクエスト設定ツールを付与しました。", NamedTextColor.GREEN))
    }

    private fun giveLobbyTools(sender: Player) {
        clearTools(sender)
        // ロビーとディスプレイはマップに依存しないが、ツールの判定にマップ名を使うので今のマップ名を入れておく
        val currentMap = plugin.configManager.gameConfig.selectedMap
        sender.inventory.addItem(createTool(Material.WHITE_WOOL, "ロビー登録ツール", currentMap, "全マップ共通 / 右クリック: 自分の位置をロビーに登録 (1箇所)"))
        // ロビーのディスプレイ（全マップ共通）
        com.eastcompany.eastsub.jinro.listener.DisplayTools.byMaterial.forEach { (material, type) ->
            val label = com.eastcompany.eastsub.jinro.config.DisplayConfigManager.labelOf(type)
            sender.inventory.addItem(createTool(material, "ディスプレイ設置ツール [$label]", currentMap, "全マップ共通 / 右クリック: 自分の位置に設置（見ている方向に向く） / 左クリック: 登録を消す"))
        }
        sender.sendMessage(Component.text("ロビー設定ツールを付与しました。（全マップ共通）", NamedTextColor.GREEN))
    }

    /** 持っているマップツール（どの種類も）を全部捨てる。新しいツールを配る前に呼ぶ */
    private fun clearTools(player: Player) {
        val key = NamespacedKey(plugin, "tool_map_name")
        val inv = player.inventory
        var removed = 0
        for (slot in 0 until inv.size) {
            val item = inv.getItem(slot) ?: continue
            if (item.itemMeta?.persistentDataContainer?.has(key, PersistentDataType.STRING) == true) {
                inv.setItem(slot, null); removed++
            }
        }
        if (removed > 0) plugin.toolParticleTask.forceRefresh(player)
    }

    private fun createTool(material: Material, name: String, mapName: String, description: String, resourceType: String? = null): ItemStack {
        return ItemStack(material).apply {
            editMeta { meta ->
                meta.displayName(Component.text(name, NamedTextColor.AQUA))
                meta.lore(listOf(
                    Component.text("対象マップ: $mapName", NamedTextColor.YELLOW),
                    Component.text(description, NamedTextColor.GRAY)
                ))

                // マップ名保存用NBT
                val mapKey = NamespacedKey(plugin, "tool_map_name")
                meta.persistentDataContainer.set(mapKey, PersistentDataType.STRING, mapName)

                // 資源タイプ保存用NBT（必要に応じて）
                if (resourceType != null) {
                    val resourceKey = NamespacedKey(plugin, "tool_resource_type")
                    meta.persistentDataContainer.set(resourceKey, PersistentDataType.STRING, resourceType)
                }
            }
        }
    }
}