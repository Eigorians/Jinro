package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import io.papermc.paper.command.brigadier.argument.ArgumentTypes.player
import org.bukkit.*
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector

class MahouShoujoItem : SpecialItem() {
    override val tag = "mahou_shoujo_2"
    override val usage = "\uE501 魔法弾を撃ち、当たった人を盲目にする"
    override val material = Material.CARROT_ON_A_STICK

    override val role = Role.MAGICAL_GIRL
    override val displayName = "マジックブレット"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(1, 0) // 毎日1回・回数無制限

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // 1. 陣営（チーム）によって本物かダミーかを判定 (main_0)
        val isDummy = gamePlayer.role != this.role

        val world = player.world
        val eyeLocation = player.eyeLocation

        // 目線から少し右下・前方への座標計算 (データパックの ^ ^-0.1 ^0.5)
        val direction = eyeLocation.direction.normalize()
        val rightVector = Vector(-direction.z, 0.0, direction.x).normalize() // 右方向の単位ベクトル
        val spawnLocation = eyeLocation.clone()
            .add(direction.multiply(0.5))
            .add(rightVector.multiply(0.1))
            .add(Vector(0.0, -0.1, 0.0))

        // 零距離での壁埋まり判定
        if (spawnLocation.block.type.isSolid) {
            explode(spawnLocation, player, isDummy)
            return true
        }

        // 2. 弾（アイテムエンティティ）の生成 (main_3)
        // 指定された itemModel プロパティを使用してリソースパックを適用
        val bulletItem = ItemStack(material).apply {
            val meta = itemMeta
            meta.itemModel = NamespacedKey.fromString("minecraft:other/blank")
            itemMeta = meta
        }

        val bullet = world.dropItem(spawnLocation, bulletItem).apply {
            pickupDelay = 10000
            isPersistent = false
            setGravity(false)   // NoGravity:true
            owner = player.uniqueId
        }

        // 3. 速度ベクトルの設定 (データパックの最大速度1.6)
        val velocity = direction.multiply(1.6)
        bullet.velocity = velocity

        // 発射音の再生 (main_1 / main_1_dummy)
        // データパック通り、ダミーでも発射音は本人のみではなく周囲の全員(master @a / @s)に聞こえる仕様
        world.playSound(player.location, Sound.ENTITY_PHANTOM_FLAP, 2.0f, 2.0f)
        world.playSound(player.location, Sound.ENTITY_WARDEN_ATTACK_IMPACT, 1.0f, 0.75f)

        // クールダウン反映
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        // 4. 毎ティックの監視タスク (.tick)
        object : BukkitRunnable() {
            var ticksExisted = 0
            val maxTicks = 100 // 約5秒で消滅 (Age:5950)

            override fun run() {
                ticksExisted++

                if (!bullet.isValid || ticksExisted >= maxTicks) {
                    bullet.remove()
                    cancel()
                    return
                }

                val currentLocation = bullet.location

                // A. 飛行中演出パーティクルの展開 (main_2 / main_2_dummy)
                val flightDust = Particle.DustOptions(Color.BLACK, 1.8f)
                if (isDummy) {
                    // ダミー弾: 撃った本人にしか見えない (force @s)
                    player.spawnParticle(Particle.DUST, currentLocation, 2, 0.1, 0.1, 0.1, 0.0, flightDust)
                } else {
                    // 本物の弾: 全員に見える (force @a)
                    world.spawnParticle(Particle.DUST, currentLocation, 2, 0.1, 0.1, 0.1, 0.0, flightDust)
                }

                // B. 空中ヒット判定 (main_2)
                val searchBox = BoundingBox.of(currentLocation, 0.3, 0.3, 0.3)
                val nearbyEntities = world.getNearbyEntities(searchBox) { entity ->
                    entity is Player && entity != player && entity.gameMode != org.bukkit.GameMode.SPECTATOR
                }

                if (nearbyEntities.isNotEmpty()) {
                    explode(currentLocation, player, isDummy)
                    bullet.remove()
                    cancel()
                    return
                }

                // C. 壁や床への衝突判定 (main_4 ブロック衝突のセーフティガード)
                // Spigotの仕様上、NoGravityのItemは壁に当たっても自然にVelocityが0にならないケースがあるため、
                // 次の1ティック進んだ先がソリッドブロック（壁）か、または接地したかで確実に着弾させます
                val nextLocation = currentLocation.clone().add(bullet.velocity)
                if (nextLocation.block.type.isSolid || bullet.isOnGround) {
                    explode(currentLocation, player, isDummy)
                    bullet.remove()
                    cancel()
                    return
                }
            }
        }.runTaskTimer(Jinro.instance, 0L, 1L)

        return true
    }

    /**
     * 着弾・爆発時の処理 (damage.mcfunction / damage_dummy.mcfunction の完全再現)
     */
    private fun explode(location: org.bukkit.Location, shooter: Player, isDummy: Boolean) {
        val world = location.world ?: return
        val dustOptions = Particle.DustOptions(Color.BLACK, 1.8f)

        // --------------------------------------------------
        // 【ダミー弾の場合の着弾処理】(damage_dummy.mcfunction)
        // --------------------------------------------------
        if (isDummy) {
            // 1. 爆心地の黒い煙 (10個) -> シューターのみに見える(force @s)
            shooter.spawnParticle(Particle.DUST, location, 10, 0.3, 0.3, 0.3, 0.0, dustOptions)

            // 周囲にターゲット候補がいるか探す
            var targetFound = false
            world.getNearbyEntities(location, 1.5, 1.5, 1.5).forEach { entity ->
                if (entity is Player && entity != shooter && entity.gameMode != org.bukkit.GameMode.SPECTATOR) {
                    targetFound = true
                    // 被弾したプレイヤーの頭上を包む黒い煙 (40個) -> これもシューターのみに見える(force @s)
                    val headLocation = entity.location.add(0.0, 1.0, 0.0)
                    shooter.spawnParticle(Particle.DUST, headLocation, 40, 0.3, 0.5, 0.3, 1.0, dustOptions)
                }
            }

            // 2. 着弾音 (ウール設置音・低ピッチ) -> シューターにのみ聞こえる(master @s)
            // データパックの「もし1人でも当たっていれば(limit=1)」の挙動に合わせて、弾が埋まっただけなら鳴らさないように分岐
            if (targetFound) {
                shooter.playSound(location, Sound.BLOCK_WOOL_PLACE, 1.0f, 0.65f)
            }
            return
        }

        // --------------------------------------------------
        // 【本物の弾の場合の着弾処理】(damage.mcfunction)
        // --------------------------------------------------
        // 1. 爆心地の黒い煙 (10個) -> 全員に見える(force @a)
        world.spawnParticle(Particle.DUST, location, 10, 0.3, 0.3, 0.3, 0.0, dustOptions)

        var hasPlayedSound = false

        world.getNearbyEntities(location, 1.5, 1.5, 1.5).forEach { entity ->
            if (entity is Player && entity != shooter && entity.gameMode != org.bukkit.GameMode.SPECTATOR) {

                // A. 盲目を3秒間付与 (引数: 効果、効果時間(ticks)、増幅、環境粒子か、渦巻き表示か)
                // 最後の引数を「false」にすることで、データパックの「true（モヤモヤ非表示）」を完全再現
                val blindness = PotionEffect(PotionEffectType.BLINDNESS, 8 * 20, 0, false, false)
                entity.addPotionEffect(blindness)

                Jinro.instance.logManager.addSkillUsage(shooter.name , entity.name ,role, displayName)

                // B. 被弾したプレイヤーを包む黒い煙 (40個) -> 全員に見える(force @a)
                val headLocation = entity.location.add(0.0, 1.0, 0.0)
                world.spawnParticle(Particle.DUST, headLocation, 40, 0.3, 0.5, 0.3, 1.0, dustOptions)

                // C. 着弾音 (全員に聞こえる master @a) ※多段ヒットで爆音にならないよう1回のみ制限(limit=1)
                if (!hasPlayedSound) {
                    world.playSound(entity.location, Sound.BLOCK_WOOL_PLACE, 1.0f, 0.65f)
                    hasPlayedSound = true
                }

            }
        }
    }
}