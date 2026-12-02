package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import org.bukkit.Material

class NoSkill : SpecialItem() {
    override val tag = "noskill"
    override val usage = "この役職にスキルはありません"
    override val material = Material.STICK

    override val role = Role.MURABITO
    override val displayName = "スキルなし"
    override val model_key = tag
    override val cooldown_model_key = model_key
    override fun abilityValues() = ability(1, 1) // スキルなし（使われない）

}