package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

/**
 * お嬢様のスキル「お嬢様の一声」：今起きているクエストを強制的に終わらせる（報酬も罰もなし）。
 * 元のデータパックに合わせ、本物なら全員に、偽物（ポンコツ・生き返る前の魔法少女）なら本人にだけ
 * 「お嬢様の鶴の一声でクエストが完了した。」と知らせる。偽物のときはクエストは止まらない。
 */
class OjousamaItem : SpecialItem() {
    override val tag = "ojousama_0"
    override val usage = " 一度だけクエストを強制的に終了させる"
    override val material = Material.STICK

    override val role = Role.OJOSAMA
    override val displayName = "お嬢様の一声"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.ojousama.cooldownDays, roleData.ojousama.maxUses)

    override fun onRightClick(player: Player, gamePlayer: GamePlayer, event: PlayerInteractEvent): Boolean {
        val quest = QuestManager.current
        if (quest == null) {
            player.sendMessage(Component.text("今はまだ使えない"))
            player.playSound(player.location, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.5f)
            return false
        }

        player.inventory.setItemInMainHand(createCooldownItem())
        Jinro.instance.logManager.addSkillUsage(player.name, "クエスト「${quest.title}」", role, displayName)

        if (gamePlayer.role == Role.OJOSAMA) {
            // 本物：クエストを終わらせ、全員に知らせる
            QuestManager.cancelByOjousama()
        } else {
            // 偽物：本人にだけ同じ知らせが届くが、クエストはそのまま
            player.sendMessage(QuestManager.OJOSAMA_MESSAGE)
            player.playSound(QuestManager.OJOSAMA_SOUND)
        }
        return true
    }
}
