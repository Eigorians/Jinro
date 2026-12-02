package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import io.papermc.paper.command.brigadier.argument.ArgumentTypes.entity
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType
import java.util.*

class ReinouItem : SpecialItem() {
    override val tag = "reinou_0"
    override val usage = "お墓に\uE501 その人が人狼だったかを調べる"
    override val material = Material.STICK

    override val role = Role.REINOU
    override val displayName = "霊能"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.reinou.cooldownDays, roleData.reinou.maxUses)

    override fun onRightClickEntity(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEntityEvent
    ): Boolean {
        val target = event.rightClicked

        val hitEntity = target as? Interaction ?: return false

        // 永続化キーを定義してお墓のデータをロード
        val graveKey = NamespacedKey.fromString("werewolf:grave") ?: return false
        val ownerKey = NamespacedKey.fromString("werewolf:owner") ?: return false

        // これが有効なお墓（Interaction）かチェック
        if (!hitEntity.persistentDataContainer.has(graveKey, PersistentDataType.STRING)) return false

        // お墓に記録されている死者のUUID文字列を取得
        val deadPlayerUuidStr = hitEntity.persistentDataContainer.get(ownerKey, PersistentDataType.STRING) ?: return false
        val deadPlayerUuid = UUID.fromString(deadPlayerUuidStr)

        // 死亡したプレイヤーのゲームデータを取得
        val deadGamePlayer = JinroGameManager.gamePlayers[deadPlayerUuid] ?: return false

        // クールダウンアイテムに入れ替える（共通化メソッド）
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        Jinro.instance.logManager.addSkillUsage(player.name , deadGamePlayer.name ,role, displayName)

        // ❌ 偽物対策: 使用者の役職が「霊能者」ではない場合、常に「人狼ではない」と表示して終了
        if (gamePlayer.role != this.role) {
            player.sendMessage("§d[霊能結果] ${deadGamePlayer.name} は §b人狼ではない §dようだ。")
            return true
        }

        // ⭕ 本物の霊能者の場合: 実際の陣営をチェック
        if (deadGamePlayer.role.camp == Camp.JINRO) {
            player.sendMessage("§d[霊能結果] ${deadGamePlayer.name} は §c人狼 §dのようだ。")
        } else {
            player.sendMessage("§d[霊能結果] ${deadGamePlayer.name} は §b人狼ではない §dようだ。")
        }


        return true
    }
}