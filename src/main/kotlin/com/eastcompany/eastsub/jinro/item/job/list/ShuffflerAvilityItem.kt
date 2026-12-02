package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.ShufflerConfig
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

class ShuffflerAvilityItem : SpecialItem() {
    override val tag = "shuffler_avility_2"
    override val usage = "\uE501 生存者全員の位置を入れ替える ／ + 切り裂くに切り替え"
    override val material = Material.BLAZE_ROD

    override val role = Role.SHUFFLER
    override val displayName = "シャッフル"
    override val model_key = "shuffler_2"
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.shuffler.slashDays, roleData.shuffler.shuffleMax) // 切り裂きと同じ日数

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // ─── 💡 固有処理: スニーク（シフト）右クリックによるスキル切り替え ───
        if (player.isSneaking) {
            val nextTag = "shuffler_2"
            val nextItem = Jinro.instance.itemManager.getSpecialItemByTag(nextTag) ?: return false

            // クールダウン管理を含めたアイテム取得（クールダウンはスキルごとに別）
            val status = Jinro.instance.itemManager.getAbilityStatus(player.uniqueId)[nextTag]
            val itemStack = if (status != null && nextItem.canUse(status)) {
                nextItem.create()
            } else {
                nextItem.createCooldownItem()
            }

            player.inventory.setItemInMainHand(itemStack)
            return false
        }

        // ─── 💡 通常処理: 全員の入れ替え発動 ───
        if (player.hasCooldown(material)) return false
        player.setCooldown(material, (role.config as ShufflerConfig).shuffleSeconds * 20)

        Jinro.instance.logManager.addSkillUsage(player.name , "シャッフルスキル" ,role, displayName)

        // 共通化したメソッドで手持ちのアイテムをクールダウン表示に書き換える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        if (gamePlayer.role != this.role) return true
        shuffleAlivePlayersLocation()
        return true
    }

    private fun shuffleAlivePlayersLocation() {
        // 1. 生存中のプレイヤー（オンライン）をリスト化し、ランダムにシャッフルする
        val alivePlayers = gamePlayers.values.filter { it.isAlive && it.player != null }.shuffled()
        if (alivePlayers.size <= 1) return // 1人以下なら入れ替える必要なし

        // 2. シャッフルされたプレイヤーから、現在の座標リストを作成する
        val locations = alivePlayers.map { it.player!!.location }

        // 3. 座標を「1つずつずらして」テレポートさせる
        // 例: プレイヤーAはBの位置へ、BはCの位置へ、最後の人はAの位置へ
        alivePlayers.forEachIndexed { index, gamePlayer ->
            val player = gamePlayer.player!!

            // 次のインデックスの座標を取得（最後の人なら 0 番目の座標）
            val nextIndex = (index + 1) % locations.size
            val targetLocation = locations[nextIndex]

            player.teleport(targetLocation)

            // 演出用：テレポート音とエフェクト
            player.world.playSound(player.location, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f)
            player.world.spawnParticle(Particle.PORTAL, player.location, 30, 0.5, 1.0, 0.5, 0.1)
        }

        Bukkit.broadcast(
            Component.text("🌀 空間が歪み、生存者の位置がシャッフルされた！", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
        )
    }
}