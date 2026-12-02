package com.eastcompany.eastsub.jinro.manager.utils

/**
 * 資源の宝箱（元のデータパックの Animated Java モデル treasure_chest と同じ見た目・開くアニメーション）。
 * 下の箱（down）とふた（up）の2つの ItemDisplay で作る。行列はデータパックの各フレームの値そのまま（行ごとの並び）。
 */
object TreasureChest {
    private val FRAMES_UP = listOf(
        floatArrayOf(-1f, 0f, 1.2246467991473532e-16f, 3.061616997868383e-17f, 0f, 1f, 0f, 0.34375f, -1.2246467991473532e-16f, 0f, -1f, -0.25f, 0f, 0f, 0f, 1f),
        floatArrayOf(-0.9952465443578563f, -0.08715570228593363f, 0.043453417619231306f, -0.015624999999999969f, -0.09615936491390031f, 0.9500877604444539f, -0.29679390828148305f, 0.34375f, -0.015417278719053407f, -0.2995615646452123f, -0.9539523973994779f, -0.25f, 0f, 0f, 0f, 1f),
        floatArrayOf(-0.9974437307223604f, 0.056490600838525876f, -0.043758611261804886f, 0.015625000000000028f, 0.07120246847563584f, 0.7341675947652796f, -0.6752245191634707f, 0.390625f, -0.006017684408101025f, -0.6766141846085305f, -0.7363131349235175f, -0.234375f, 0f, 0f, 0f, 1f),
        floatArrayOf(-0.9990554166337203f, 0.04345428050673594f, -6.822351882694367e-7f, 0.01562500000000003f, 0.03467514619742749f, 0.7972052703670301f, -0.6027116981901192f, 0.34375f, -0.026189859316356895f, -0.6021424104019514f, -0.7979590270586061f, -0.265625f, 0f, 0f, 0f, 1f),
        floatArrayOf(-1f, 8.27359385291814e-17f, 9.029043306084037e-17f, 3.2529680602351567e-17f, 0f, 0.7372773368101242f, -0.6755902076156601f, 0.359375f, -1.2246467991473532e-16f, -0.6755902076156601f, -0.7372773368101242f, -0.265625f, 0f, 0f, 0f, 1f)
    )
    private val FRAMES_DOWN = listOf(
        floatArrayOf(-1f, 0f, 1.2246467991473532e-16f, 0f, 0f, 1f, 0f, 0.1875f, -1.2246467991473532e-16f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        floatArrayOf(-0.9961946980917455f, -0.08682408883346518f, 0.007596123493896094f, 0f, -0.08715574274765818f, 0.9924038765061041f, -0.0868240888334652f, 0.1875f, -1.2199866483456202e-16f, -0.0871557427476582f, -0.9961946980917455f, 0f, 0f, 0f, 0f, 1f),
        floatArrayOf(-0.9961371088163969f, 0.0857424311275473f, 0.018949826997825735f, 0f, 0.08649745985522724f, 0.9953036445684992f, 0.04346083923782386f, 0.1875f, -0.015134393859783978f, 0.044932066645108015f, -0.9988753973892321f, 0f, 0f, 0f, 0f, 1f),
        floatArrayOf(-0.999004933951811f, 0.044237663024787086f, 0.005671958219440643f, 0f, 0.04312452816616187f, 0.9905553206551608f, -0.1301554139949523f, 0.1875f, -0.011376159737961059f, -0.12978130023950638f, -0.9914773810318416f, 0f, 0f, 0f, 0f, 1f),
        floatArrayOf(-1f, 0f, 1.2246467991473532e-16f, 0f, 0f, 1f, 0f, 0.1875f, -1.2246467991473532e-16f, 0f, -1f, 0f, 0f, 0f, 0f, 1f)
    )
    /** 開き始めてから消えるまでの tick（データパックのアニメーションと同じ 10tick） */
    private const val REMOVE_AT = 10

    private fun matrix(rowMajor: FloatArray) = org.joml.Matrix4f().setTransposed(rowMajor)

    /** 宝箱を出す。戻り値は（下の箱, ふた） */
    fun spawn(loc: org.bukkit.Location, yaw: Float, tag: (org.bukkit.entity.Entity) -> Unit): Pair<java.util.UUID, java.util.UUID>? {
        val world = loc.world ?: return null
        val base = loc.block.location.add(0.5, 0.0, 0.5).apply { this.yaw = yaw; pitch = 0f }
        fun part(model: String, frame: FloatArray) = world.spawn(base, org.bukkit.entity.ItemDisplay::class.java) { d ->
            d.setItemStack(org.bukkit.inventory.ItemStack(org.bukkit.Material.WHITE_DYE).apply {
                editMeta { it.itemModel = org.bukkit.NamespacedKey.fromString(model) }
            })
            d.itemDisplayTransform = org.bukkit.entity.ItemDisplay.ItemDisplayTransform.HEAD
            d.setTransformationMatrix(matrix(frame))
            d.interpolationDuration = 1
            d.brightness = org.bukkit.entity.Display.Brightness(15, 15)
            tag(d)
        }
        val down = part("minecraft:quest/treasure_chest_down", FRAMES_DOWN[0])
        val up = part("minecraft:quest/treasure_chest_up", FRAMES_UP[0])
        return down.uniqueId to up.uniqueId
    }

    /** 開くアニメーション（データパックと同じ：4tickかけてふたが開き、10tick目で煙とともに消える） */
    fun open(world: org.bukkit.World, downId: java.util.UUID?, upId: java.util.UUID?) {
        val down = downId?.let { world.getEntity(it) as? org.bukkit.entity.ItemDisplay }
        val up = upId?.let { world.getEntity(it) as? org.bukkit.entity.ItemDisplay }
        val plugin = com.eastcompany.eastsub.jinro.Jinro.instance
        for (tick in 1..REMOVE_AT) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, Runnable {
                if (tick < FRAMES_UP.size) {
                    listOfNotNull(down to FRAMES_DOWN[tick], up to FRAMES_UP[tick]).forEach { (d, f) ->
                        if (d != null && d.isValid) {
                            d.interpolationDelay = 0
                            d.interpolationDuration = 1
                            d.setTransformationMatrix(matrix(f))
                        }
                    }
                }
                if (tick == REMOVE_AT) {
                    (down ?: up)?.let { e -> e.world.spawnParticle(org.bukkit.Particle.CLOUD, e.location.add(0.0, 0.5, 0.0), 5, 0.5, 0.5, 0.5, 0.0) }
                    down?.remove()
                    up?.remove()
                }
            }, tick.toLong())
        }
    }
}
