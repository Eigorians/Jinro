package com.eastcompany.eastsub.jinro.game

import org.bukkit.boss.BarColor

enum class JinroPhase(val phaseName: String, val barColor: BarColor) {
    FIRST_DAY("昼時間", BarColor.WHITE),
    DAY("昼時間", BarColor.WHITE),
    COURT("裁判時間", BarColor.WHITE),
    NIGHT("夜時間", BarColor.WHITE),
    EXECUTION("処刑時間", BarColor.WHITE)
}