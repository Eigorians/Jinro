package com.eastcompany.eastsub.jinro.game

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.entity.Player

/**
 * 役職ごとの詳しい説明。役職が配られた・変わったときにチャットで本人に送る。
 *
 * 注意：本人に見えている役職（GamePlayer.jinin）の説明を送ること。
 * ポンコツ・魔法少女（覚醒前）は偽の役職だと気づかないよう、偽の役職の説明が出る。
 */
object RoleGuide {

    private val sidebarFont = Key.key("minecraft:role_sidebar")

    private class Guide(
        /** 一言でどんな役職か */
        val summary: String,
        /** 勝利条件 */
        val win: String,
        /** できること（スキル・特徴） */
        val abilities: List<String>,
        /** 失敗・効果なしになる場合、注意点 */
        val cautions: List<String> = emptyList(),
    )

    private const val WIN_VILLAGER = "人狼陣営が全員いなくなること"
    private const val WIN_JINRO = "村人陣営が全員いなくなること（狂人陣営も一緒に勝ち）"
    private const val NO_TARGET = "4マス以内の相手を見ていないと発動しません（回数は減りません）"

    private fun guideOf(role: Role): Guide = when (role) {
        // ───────── 人狼陣営 ─────────
        Role.JINRO -> Guide(
            summary = "夜に村人を襲う人狼。",
            win = WIN_JINRO,
            abilities = listOf(
                "[[切り裂く]]：右クリックで目の前の相手を殺害する",
                "[[咆哮]]：スニーク＋右クリックで切り替え。夜だけ、前方20マスに衝撃波を撃ち、最初に当たった人を殺害する",
                "役職本をクリックすると、人狼の仲間がわかる（死んだ仲間も含む）",
            ),
            cautions = listOf(
                "{FOX}と、{KISHI}に護衛されている人には効かない（回数は消費する）",
                "[[切り裂く]]と[[咆哮]]はクールダウンを共有している（片方を使うと両方使えなくなる）",
                "[[咆哮]]は昼に使えない。壁に当たると消える",
                NO_TARGET,
            ),
        )
        Role.ASSASSIN -> Guide(
            summary = "[[暗殺]]に成功すると姿を消せる人狼。",
            win = WIN_JINRO,
            abilities = listOf(
                "[[暗殺]]：右クリックで目の前の相手を殺害し、10秒間透明になる",
                "役職本をクリックすると、人狼の仲間がわかる（死んだ仲間も含む）",
            ),
            cautions = listOf(
                "{FOX}と、{KISHI}に護衛されている人には効かず、透明にもならない（回数は消費する）",
                NO_TARGET,
            ),
        )
        Role.SHUFFLER -> Guide(
            summary = "全員の位置を入れ替えられる人狼。",
            win = WIN_JINRO,
            abilities = listOf(
                "[[切り裂く]]：右クリックで目の前の相手を殺害する",
                "[[シャッフル]]：スニーク＋右クリックで切り替え。生きている全員の位置をランダムに入れ替える",
                "役職本をクリックすると、人狼の仲間がわかる（死んだ仲間も含む）",
            ),
            cautions = listOf(
                "[[切り裂く]]は、{FOX}と{KISHI}に護衛されている人には効かない（回数は消費する）",
                "[[切り裂く]]と[[シャッフル]]のクールダウンと回数はそれぞれ別（片方を使ってももう片方は使える）",
                "[[シャッフル]]は自分も入れ替わる。生存者が1人以下だと何も起きない",
                NO_TARGET,
            ),
        )

        // ───────── 狂人陣営 ─────────
        Role.KYOUJIN -> Guide(
            summary = "人狼の勝利を手助けする人間。誰が人狼かは知らない。",
            win = "人狼陣営が勝つこと",
            abilities = listOf("スキルはない。発言や行動で村を混乱させよう"),
            cautions = listOf("[[占い]]・[[霊能]]では「人狼ではない」と出る"),
        )
        Role.KYOUSHIN -> Guide(
            summary = "誰が人狼かを知っている狂人。",
            win = "人狼陣営が勝つこと",
            abilities = listOf("役職本をクリックすると、人狼がわかる（死んだ人狼も含む）（人狼側からはあなたは見えない）"),
            cautions = listOf("[[占い]]・[[霊能]]では「人狼ではない」と出る"),
        )
        Role.TRAPPER -> Guide(
            summary = "落とし穴を仕掛ける狂人。",
            win = "人狼陣営が勝つこと",
            abilities = listOf(
                "[[罠設置]]：地面を右クリックで落とし穴を置く。踏んだ人は5秒間その場から動けず、目も見えなくなる",
            ),
            cautions = listOf(
                "同時に置ける罠は4個まで。設置ごとに秒数のクールダウンがある",
                "上にブロックがある場所・すでに罠がある場所には置けない",
                "[[占い]]・[[霊能]]では「人狼ではない」と出る",
            ),
        )

        // ───────── 村人陣営 ─────────
        Role.MURABITO -> Guide(
            summary = "特別な力を持たない村人。",
            win = WIN_VILLAGER,
            abilities = listOf("スキルはない。話し合いと投票で人狼を見つけよう"),
        )
        Role.URANAI -> Guide(
            summary = "人狼かどうかを占える。",
            win = WIN_VILLAGER,
            abilities = listOf(
                "[[占い]]：右クリックで目の前の相手が「人狼」か「人狼ではない」かがわかる",
                "{FOX}を占うと、{FOX}は呪殺される（結果は「人狼ではない」と出る）",
            ),
            cautions = listOf(
                "{KYOUJIN}・{KYOUSHIN}・{TRAPPER}は「人狼ではない」と出る",
                NO_TARGET,
            ),
        )
        Role.REINOU -> Guide(
            summary = "死んだ人が人狼だったかを調べられる。",
            win = WIN_VILLAGER,
            abilities = listOf("[[霊能]]：お墓を右クリックで、その人が「人狼」だったかがわかる"),
            cautions = listOf(
                "{KYOUJIN}・{KYOUSHIN}・{TRAPPER}は「人狼ではない」と出る",
                "お墓以外を右クリックしても発動しない（回数は減らない）",
            ),
        )
        Role.SHAMAN -> Guide(
            summary = "死んだ人の役職を調べられる。",
            win = WIN_VILLAGER,
            abilities = listOf("[[霊視]]：お墓を右クリックで、その人の役職がわかる"),
            cautions = listOf("お墓以外を右クリックしても発動しない（回数は減らない）"),
        )
        Role.SOUJIYA -> Guide(
            summary = "人狼を始末できるが、外すと自分が死ぬ。",
            win = WIN_VILLAGER,
            abilities = listOf("[[悪の掃除]]：右クリックで目の前の相手が人狼陣営なら殺害する"),
            cautions = listOf(
                "相手が人狼陣営でなければ、あなたが死ぬ（{KYOUJIN}・{KYOUSHIN}・{TRAPPER}・{FOX}も「人狼陣営でない」扱い）",
                "{KISHI}の護衛は関係なく殺害できる",
                NO_TARGET,
            ),
        )
        Role.SAIBAN -> Guide(
            summary = "裁判を開ける。",
            win = WIN_VILLAGER,
            abilities = listOf(
                "あなた（または後任）が生きている間、夜が明けると裁判が開かれ、投票で処刑する人を決める",
                "[[後任指名]]：初日から使える。右クリックで目の前の人を後任にする",
                "あなたが死ぬと、後任はマップの[[緊急裁判の呼び鈴]]を1度だけ鳴らして、好きなタイミングで裁判を開ける",
            ),
            cautions = listOf(
                "[[後任指名]]は1回だけ（後任は1人）",
                "呼び鈴はクエスト中には鳴らせない",
                "裁判が終わると、止まっていた昼・夜の続きに戻る",
                NO_TARGET,
            ),
        )
        Role.KISHI -> Guide(
            summary = "人を襲撃から守る。",
            win = WIN_VILLAGER,
            abilities = listOf("[[護衛]]：右クリックで目の前の人を、人狼の襲撃（[[切り裂く]]・[[暗殺]]・[[咆哮]]）から守る"),
            cautions = listOf(
                "一度護衛した人は、試合が終わるまでずっと守られる",
                "自分自身は守れない",
                "{SOUJIYA}・{GRIM_REAPER}・[[占い]]の呪殺からは守れない",
                NO_TARGET,
            ),
        )
        Role.KYOUYUU -> Guide(
            summary = "もう1人の{KYOUYUU}を知っている村人。",
            win = WIN_VILLAGER,
            abilities = listOf("役職本をクリックすると、{KYOUYUU}の仲間がわかる（死んだ仲間も含む）"),
        )
        Role.PONKOTSU -> Guide(
            summary = "自分を別の役職だと思い込んでいる村人。",
            win = WIN_VILLAGER,
            abilities = listOf("スキルは使えるが、結果はすべて偽物になる"),
            cautions = listOf(
                "本人には{PONKOTSU}だとは知らされない",
                "生き返る前の{MAGICAL_GIRL}も同じように、ほかの役職だと思い込んでいる",
            ),
        )
        Role.PANYA -> Guide(
            summary = "毎朝パンを配る。",
            win = WIN_VILLAGER,
            abilities = listOf("あなたが生きている間、毎朝、生きている全員にパンが1つ配られる"),
            cautions = listOf("あなたが死ぬとパンは配られなくなる（{PANYA}がいることがバレやすい）"),
        )
        Role.OJOSAMA -> Guide(
            summary = "生き残ることが目的の、村人陣営のお嬢様。",
            win = "$WIN_VILLAGER。他の陣営が勝ったときも、自分が生き残っていれば追加で勝利する",
            abilities = listOf(
                "[[お嬢様の一声]]：右クリックで、一度だけクエストを強制的に終了させる",
                "終了させたクエストは、報酬も失敗の罰も起きない（人狼に有利な妨害クエストを止められる）",
            ),
            cautions = listOf(
                "勝敗の判定には数えられない（お嬢様が生きていても、他の村人が全滅すれば人狼陣営の勝利）",
                "クエストが起きていないときは使えない（「今はまだ使えない」と出て、回数は減らない）",
                "使うと全員に「お嬢様の鶴の一声でクエストが完了した。」と知らされる",
            ),
        )
        Role.MEROS -> Guide(
            summary = "走り続けなければならない村人陣営の走れメロス。",
            win = "$WIN_VILLAGER。他の陣営が勝ったときも、自分が生き残っていれば追加で勝利する",
            abilities = listOf(
                "最初の夜から、立ち止まらずに動き続けなければならない",
                "走り続けて一定時間（初期設定では12分）たつと、報酬として一撃で倒せる氷の剣がもらえる",
            ),
            cautions = listOf(
                "一定時間（初期設定では3秒）立ち止まると死ぬ（止まっている間は画面に残り時間が出る）",
                "初日の昼と、裁判・処刑の間は止まっていても大丈夫",
                "勝敗の判定には数えられない（走れメロスが生きていても、他の村人が全滅すれば人狼陣営の勝利）",
            ),
        )
        Role.KAITOU -> Guide(
            summary = "他人の役職を盗む。",
            win = "盗んだ役職の陣営の勝利条件（盗むまでは村人陣営）",
            abilities = listOf(
                "[[役職強奪]]：右クリックで目の前の人の役職と陣営を奪う。相手は{MURABITO}になる",
                "盗んだ後は、その役職のスキルが使えるようになる（最初の夜から）",
            ),
            cautions = listOf(
                "使えるのは2日目の夜まで。3日目の朝になると使えなくなる",
                "使えるのは1回だけ",
                "盗まれた相手には通知されない",
                NO_TARGET,
            ),
        )
        Role.MAGICAL_GIRL -> Guide(
            summary = "殺されて生き返り、狂人陣営として戦う{MAGICAL_GIRL}。",
            win = "人狼陣営が勝つこと（生き返った後は狂人陣営）",
            abilities = listOf(
                "生き返る前は{PONKOTSU}と同じく、自分をほかの役職だと思い込んでいる（そのスキルの結果は偽物）",
                "殺されると一度だけ生き返り、狂人陣営の{MAGICAL_GIRL}になる",
                "[[マジックブレット]]：右クリックで魔法弾を撃ち、当たった人を8秒間盲目にする",
            ),
            cautions = listOf(
                "生き返った今のあなたは本物の{MAGICAL_GIRL}。偽物の心配はない",
                "裁判・処刑で死んだ場合は生き返らない",
                "生き返るのは1回だけ。次に死ぬとそのまま死亡する",
            ),
        )

        // ───────── 第三陣営 ─────────
        Role.FOX -> Guide(
            summary = "人狼に襲われても死なない{FOX}。",
            win = "ゲームが終わった時点で{FOX}が生きていること（人狼・村人の勝利を横取り）",
            abilities = listOf(
                "人狼の襲撃（[[切り裂く]]・[[暗殺]]・[[咆哮]]）では死なない",
                "[[背教者化]]：右クリックで目の前の人を背教者（狐陣営）にする",
            ),
            cautions = listOf(
                "{URANAI}に占われると呪殺される",
                "{SOUJIYA}・{GRIM_REAPER}・処刑では死ぬ",
                "{FOX}が全員死ぬと背教者も後を追って死ぬ",
                NO_TARGET,
            ),
        )
        Role.TERUTERU -> Guide(
            summary = "処刑されたいてるてる坊主。",
            win = "裁判で処刑されること（その瞬間に単独勝利）",
            abilities = listOf("スキルはない。怪しまれて処刑されるように立ち回ろう"),
            cautions = listOf("人狼などに殺されると負け。{SAIBAN}がいないと処刑の機会がない"),
        )
        Role.CUPID -> Guide(
            summary = "2人を恋人にする。",
            win = "恋人が2人とも生きたままゲームが終わること（恋人陣営の勝利）",
            abilities = listOf("[[恋の矢]]：右クリックで1人目、もう一度右クリックで2人目を選ぶと、2人が恋人になる"),
            cautions = listOf(
                "恋人の片方が死ぬと、もう片方も後を追って死ぬ",
                "自分自身や、死んでいる人は選べない。1人目が死んだら選び直し",
                "使えるのは1回だけ",
                NO_TARGET,
            ),
        )
        Role.GRIM_REAPER -> Guide(
            summary = "命と役職を奪う{GRIM_REAPER}。",
            win = "生き残りが死神陣営だけになること",
            abilities = listOf(
                "[[魂の強奪]]：右クリックで目の前の人を殺害し、その役職と陣営を奪う",
                "あなたが死神陣営のまま生きている間は、人狼・村人の決着がついてもゲームが続く",
            ),
            cautions = listOf(
                "奪うと{GRIM_REAPER}ではなくなり、奪った役職の陣営で戦うことになる",
                "{KISHI}の護衛・{FOX}の耐性は関係なく殺害できる",
                "使えるのは1回だけ",
                NO_TARGET,
            ),
        )
    }

    /**
     * 本物のこの役職でなかった場合（ポンコツ・覚醒前の魔法少女・役職を盗まれた人）に起きること。
     * 本人にはわからないので、どの役職の説明にも「もしそうだったら」として書く。
     */
    private fun ponkotsuNote(role: Role): String? = when (role) {
        Role.JINRO -> "[[切り裂く]]・[[咆哮]]のエフェクトは出るが、誰も死なない"
        Role.ASSASSIN -> "エフェクトは出るが、誰も死なず、透明にもならない"
        Role.SHUFFLER -> "切り裂いても誰も死なず、[[シャッフル]]しても位置は入れ替わらない"
        Role.TRAPPER -> "罠は置けるが偽物で、誰が踏んでも発動しない（自分にしか見えない）"
        Role.KYOUSHIN -> "表示される人狼は偽物（ランダムな人）"
        Role.URANAI -> "結果は必ず「人狼ではない」と出て、{FOX}を占っても呪殺できない"
        Role.REINOU -> "結果は必ず「人狼ではない」と出る"
        Role.SHAMAN -> "でたらめな役職が出る"
        Role.SOUJIYA -> "相手も自分も死なない（何も起きない）"
        Role.SAIBAN -> "裁判は開かれず、後任に指名しても実際には後任にならない"
        Role.KISHI -> "護衛したと表示されるが、実際には守られない"
        Role.KYOUYUU -> "表示される{KYOUYUU}の仲間は偽物"
        Role.PANYA -> "朝になってもパンは配られない"
        Role.KAITOU -> "盗んだと表示され別の役職のアイテムをもらうが、実際の役職・陣営は変わらず、相手もそのまま"
        Role.FOX -> "人狼の襲撃で死ぬ。[[背教者化]]も効かない"
        Role.TERUTERU -> "処刑されても勝利にならない"
        Role.CUPID -> "恋人にしたと表示されるが、実際には恋人にならない"
        Role.GRIM_REAPER -> "エフェクトは出るが、相手は死なず、役職も奪えない"
        Role.OJOSAMA -> "自分にだけ「クエストが完了した」と出るが、クエストは止まらない（回数は減る）。生き残っても追加勝利にはならない"
        Role.MEROS -> "止まっても死なないが、走り続けても報酬はもらえない。生き残っても追加勝利にはならない"
        Role.MURABITO, Role.KYOUJIN, Role.PONKOTSU -> null // スキルがない
        Role.MAGICAL_GIRL -> null // 説明が出るのは生き返った後（本物）だけなので、偽物の心配はない
    }

    /**
     * この役職だと思い込んでいる可能性があるのは誰か（役職設定の「なりすます役職」から判断）。
     * どちらもなりすまさない役職なら null（偽物の注意は出さない）。
     */
    private fun fakeWho(role: Role): String? {
        val roleData = com.eastcompany.eastsub.jinro.Jinro.instance.roleConfigManager.roleData
        val byPonkotsu = role in roleData.ponkotsu.selectableRoles
        val byMagicalGirl = role in roleData.magicalGirl.selectableRoles && role != Role.PONKOTSU
        return when {
            byPonkotsu && byMagicalGirl -> "{PONKOTSU}か、生き返る前の{MAGICAL_GIRL}"
            byPonkotsu -> "{PONKOTSU}"
            byMagicalGirl -> "生き返る前の{MAGICAL_GIRL}"
            else -> null
        }
    }

    /** スキルの使用制限（設定値から） */
    private fun limitText(role: Role): String? {
        val skill = role.specialItem
        if (skill.tag == "noskill") return null
        val v = skill.getAbilityValues()
        val days = if (v.cooldownDays <= 0) "日数の制限なし" else "使うと${v.cooldownDays}日後の夜に回復"
        val uses = if (v.denymaxUsess) "回数無制限" else "最大${v.maxUses}回"
        val start = if (skill.usableFromStart) "初日から使える" else "最初の夜から使える"
        return "$start ／ $days ／ $uses"
    }

    /** 役職の説明をチャットに送る */
    /**
     * @param partnersLabel 仲間の欄の見出し（例：「人狼の仲間」）。null なら仲間の欄を出さない
     * @param partners      仲間の名前（自分の名前は表示しない）
     */
    fun send(player: Player, role: Role, partnersLabel: String? = null, partners: List<String> = emptyList(), title: String = "あなたの役職: ") {
        val g = guideOf(role)
        val campColor = when (role.camp) {
            Camp.VILLAGER -> NamedTextColor.GREEN
            Camp.JINRO, Camp.KYOJIN -> NamedTextColor.RED
            else -> NamedTextColor.LIGHT_PURPLE
        }

        val msg = Component.text()
            .append(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)).append(Component.newline())
            .append(Component.text(title, NamedTextColor.GRAY))
            .append(icon(role))
            .append(Component.text("  [${role.camp.campName}]", campColor))
            .append(Component.newline())
            .append(rich(g.summary, NamedTextColor.WHITE)).append(Component.newline())
            .append(Component.newline())
            .append(heading("勝利条件")).append(rich(g.win, NamedTextColor.WHITE)).append(Component.newline())
            .append(heading("できること")).append(Component.newline())
        g.abilities.forEach { msg.append(bullet(it, NamedTextColor.WHITE)) }
        limitText(role)?.let { msg.append(bullet(it, NamedTextColor.AQUA)) }
        // 「職業の仕様の詳細」は長いので折りたたむ（カーソルで中身が見え、クリックでチャットに表示）
        cautionsOf(role)?.let { body ->
            msg.append(
                Component.text("▶ 職業の仕様の詳細（クリックで表示）", NamedTextColor.YELLOW)
                    .decoration(TextDecoration.UNDERLINED, true)
                    .clickEvent(ClickEvent.runCommand("/jinroguide ${role.name}"))
                    .hoverEvent(HoverEvent.showText(body))
            ).append(Component.newline())
        }
        if (partnersLabel != null) {
            val others = partners.filter { it != player.name }
            msg.append(heading(partnersLabel))
            if (others.isEmpty()) {
                msg.append(Component.text("いない", NamedTextColor.GRAY))
            } else {
                msg.append(Component.text(others.joinToString("、"), NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
            }
            msg.append(Component.newline())
        }
        msg.append(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY))
        player.sendMessage(msg.build())
    }

    /**
     * 試合開始時の短い知らせ。役職名と一言だけ出し、詳しい説明はクリックで開く
     * （毎回長い説明が流れると邪魔なため）
     */
    fun sendShort(player: Player, role: Role, title: String = "あなたの役職: ") {
        val g = guideOf(role)
        val campColor = when (role.camp) {
            Camp.VILLAGER -> NamedTextColor.GREEN
            Camp.JINRO, Camp.KYOJIN -> NamedTextColor.RED
            else -> NamedTextColor.LIGHT_PURPLE
        }
        val msg = Component.text()
            .append(Component.text(title, NamedTextColor.GRAY))
            .append(icon(role))
            .append(Component.text("  [${role.camp.campName}]", campColor))
            .append(Component.newline())
            .append(rich(g.summary, NamedTextColor.WHITE))
            .append(Component.text("  "))
            .append(Component.text("▶ クリックで説明を見る", NamedTextColor.AQUA)
                .decoration(TextDecoration.UNDERLINED, true)
                .hoverEvent(HoverEvent.showText(Component.text("勝利条件・できること・職業の仕様の詳細を表示します")))
                .clickEvent(ClickEvent.runCommand("/jinroguide ${role.name} full")))
            .build()
        player.sendMessage(msg)
    }

    /** 仲間の欄だけを出す（役職の説明の少し後に出す） */
    fun sendPartners(player: Player, partnersLabel: String, partners: List<String>) {
        val others = partners.filter { it != player.name }
        val msg = Component.text()
            .append(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY)).append(Component.newline())
            .append(heading(partnersLabel))
        if (others.isEmpty()) {
            msg.append(Component.text("いない", NamedTextColor.GRAY))
        } else {
            msg.append(Component.text(others.joinToString("、"), NamedTextColor.RED).decoration(TextDecoration.BOLD, true))
        }
        msg.append(Component.newline()).append(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY))
        player.sendMessage(msg.build())
        player.playSound(player.location, org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1.2f)
    }

    /** 「職業の仕様の詳細」の中身。なければ null */
    private fun cautionsOf(role: Role): Component? {
        val g = guideOf(role)
        // 本人が気づかないまま偽物になっていることがある（ポンコツ・生き返る前の魔法少女のほか、
        // 怪盗・死神に役職を盗まれて村人にされた人も、元の役職のつもりのままスキルが偽物になる）
        val fakeNote = ponkotsuNote(role)
        if (g.cautions.isEmpty() && fakeNote == null) return null
        val body = Component.text()
        g.cautions.forEach { body.append(bullet(it, NamedTextColor.YELLOW)) }
        if (fakeNote != null) {
            body.append(bullet("あなたが本物の{${role.name}}でなかった場合：$fakeNote", NamedTextColor.LIGHT_PURPLE))
        }
        return body.build()
    }

    /** クリックされたときに「職業の仕様の詳細」をチャットに出す（/jinroguide） */
    fun sendCautions(player: Player, role: Role) {
        val body = cautionsOf(role)
        if (body == null) {
            player.sendMessage(Component.text().append(icon(role)).append(Component.text(" に職業の仕様の詳細はありません。", NamedTextColor.GRAY)).build())
            return
        }
        player.sendMessage(
            Component.text()
                .append(icon(role)).append(Component.text(" ")).append(heading("職業の仕様の詳細")).append(Component.newline())
                .append(body)
                .build()
        )
    }

    private fun heading(text: String): Component =
        Component.text("■ $text ", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true)

    private fun bullet(text: String, color: NamedTextColor): Component =
        Component.text().append(Component.text("  ・", color)).append(rich(text, color)).append(Component.newline()).build()

    /** 役職アイコン（画像に役職名が書いてある）。文字色で色が付かないよう白にする */
    private fun icon(role: Role): Component =
        Component.text(role.character, NamedTextColor.WHITE).font(sidebarFont)

    /** {ROLE}（役職アイコン）と [[スキル名]]（スキルの色）の目印 */
    private val token = Regex("""\{([A-Z_]+)\}|\[\[(.+?)]]""")

    /**
     * 文中の目印を置き換える
     *   {PONKOTSU} → 役職アイコン
     *   [[切り裂く]] → スキル名の色（アイテム名・アクションバーと同じ色）
     */
    private fun rich(text: String, color: NamedTextColor): Component {
        val out = Component.text()
        var last = 0
        for (m in token.findAll(text)) {
            if (m.range.first > last) out.append(Component.text(text.substring(last, m.range.first), color))
            val roleName = m.groups[1]?.value
            val skillName = m.groups[2]?.value
            out.append(
                when {
                    roleName != null -> runCatching { Role.valueOf(roleName) }.getOrNull()?.let { icon(it) }
                        ?: Component.text(m.value, color)
                    skillName != null -> Component.text(skillName, com.eastcompany.eastsub.jinro.constant.JinroColors.SKILL)
                    else -> Component.text(m.value, color)
                }
            )
            last = m.range.last + 1
        }
        if (last < text.length) out.append(Component.text(text.substring(last), color))
        return out.build()
    }
}
