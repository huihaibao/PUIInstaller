package com.panl.installer.core

import android.content.Context
import android.os.Build
import java.io.File
import java.util.Locale

/**
 * 分片（split）与本机兼容性判断。
 *
 * 拆分包里的分片名是有约定的：`split_config.arm64_v8a.apk`、`split_config.xxhdpi.apk`、
 * `split_config.zh.apk`、`split_feature_x.apk`。据此把分片分成
 * ABI / 密度 / 语言 / 功能 四类，再和 `Build.SUPPORTED_ABIS`、屏幕密度、
 * 系统语言比对，得出「这台上装了有用没用」。
 *
 * 只用于**勾选建议**：不兼容的仍然可以手动勾（有人就爱把 x86 分片一起装上去别的机器）。
 */
object SplitCompat {

    enum class Kind { ABI, DENSITY, LANGUAGE, FEATURE, UNKNOWN }

    data class Split(
        val file: File,
        val kind: Kind,
        /** 归一化后的标记：arm64-v8a / xxhdpi / zh / feature 名 */
        val token: String,
        /** 这台设备用得上 */
        val compatible: Boolean
    )

    private val ABI = setOf(
        "armeabi", "armeabi-v7a", "arm64-v8a", "x86", "x86_64", "mips", "mips64", "riscv64"
    )

    private val DENSITY = setOf(
        "ldpi", "mdpi", "tvdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi", "nodpi", "anydpi"
    )

    /** 屏幕密度 → 分片里的桶名 */
    private fun densityBucket(dpi: Int): String = when {
        dpi <= 140 -> "ldpi"
        dpi <= 200 -> "mdpi"
        dpi <= 280 -> "hdpi"
        dpi <= 350 -> "xhdpi"
        dpi <= 480 -> "xxhdpi"
        else -> "xxxhdpi"
    }

    /** 分片名 → 标记：`split_config.arm64_v8a.apk` → `arm64-v8a` */
    private fun tokenOf(name: String): String {
        var t = name.removeSuffix(".apk")
        t = t.substringAfter("config.", t)
        t = t.removePrefix("split_")
        // ABI 在分片名里用下划线，Build.SUPPORTED_ABIS 用短横线
        return t.replace('_', '-').lowercase(Locale.US)
    }

    fun analyze(context: Context, splits: List<File>): List<Split> {
        val supportedAbis = Build.SUPPORTED_ABIS.map { it.lowercase(Locale.US) }
        val deviceDensity = densityBucket(
            context.resources.displayMetrics.densityDpi
        )
        val languages = runCatching {
            val list = android.os.LocaleList.getDefault()
            (0 until list.size()).map { list[it].language.lowercase(Locale.US) }
        }.getOrDefault(listOf(Locale.getDefault().language.lowercase(Locale.US)))

        return splits.map { file ->
            val token = tokenOf(file.name)
            val isFeature = file.name.startsWith("split_") && !file.name.contains("config.")
            val kind = when {
                token in ABI -> Kind.ABI
                token in DENSITY -> Kind.DENSITY
                isFeature -> Kind.FEATURE
                // zh / en / pt-BR 这类语言标记
                token.length <= 5 && token.all { it.isLetter() || it == '-' } -> Kind.LANGUAGE
                else -> Kind.UNKNOWN
            }
            val compatible = when (kind) {
                Kind.ABI -> token in supportedAbis
                // 只留最贴近本机的那一档：其它密度分片装上去也不会被用到
                Kind.DENSITY -> token == deviceDensity
                Kind.LANGUAGE -> token.substringBefore('-') in languages
                // 功能分片和认不出来的，默认算兼容，不要擅自替用户排除
                Kind.FEATURE, Kind.UNKNOWN -> true
            }
            Split(file, kind, token, compatible)
        }
    }

    /** 本机摘要，给对话框顶部那行小字用：arm64-v8a · 420dpi · zh-CN */
    fun deviceSummary(context: Context): String {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?"
        val dpi = context.resources.displayMetrics.densityDpi
        val lang = runCatching {
            val l = android.os.LocaleList.getDefault()[0]
            l.toLanguageTag()
        }.getOrDefault(Locale.getDefault().toString())
        return "$abi · ${dpi}dpi · $lang"
    }

    /** 分片类型的中文/英文名，列表里做前缀用 */
    fun kindLabel(kind: Kind): String = when (kind) {
        Kind.ABI -> "ABI"
        Kind.DENSITY -> "DPI"
        Kind.LANGUAGE -> "LANG"
        Kind.FEATURE -> "FEATURE"
        Kind.UNKNOWN -> "OTHER"
    }
}
