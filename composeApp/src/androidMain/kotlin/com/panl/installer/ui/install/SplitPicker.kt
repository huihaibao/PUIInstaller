package com.panl.installer.ui.install

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.panl.installer.core.ApkInfo
import com.panl.installer.i18n.tr
import com.panl.pui.PuiButton
import com.panl.pui.PuiButtonStyle
import com.panl.pui.PuiIcon
import com.panl.pui.PuiIconView

/**
 * 拆分包（.apks / .apkm / .xapk）的组件选择。
 *
 * 为什么需要：这类包里除了 base 还有一堆 split——按 ABI 的、按屏幕密度的、按语言的，
 * 还有各种功能模块。全装进去既占空间又没必要（比如只想要简体中文，日语法语包纯属浪费），
 * 有时候还会因为不匹配的分片导致安装失败。所以装之前让用户自己勾。
 *
 * base.apk 是必须的，不给取消（没有它系统根本不认这个包）。
 */
@Composable
fun SplitPickerHost(controller: InstallController) {
    if (!controller.splitPickerOpen) return
    val info = controller.splitPickerTarget ?: return
    SplitPickerDialog(
        info = info,
        onDismiss = { controller.closeSplitPicker() },
        onConfirm = { selected -> controller.applySplitSelection(selected) }
    )
}

/** 「已选 M/N」这一行：放在安装确认页和批量列表项里，点开就是组件选择。 */
@Composable
fun SplitSummaryRow(
    info: ApkInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (info.splits.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val total = info.splits.size + 1
    val picked = info.splits.count { it.absolutePath in info.selectedSplits } + 1
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PuiIconView(PuiIcon.Grid, Modifier.size(16.dp), tint = scheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(
            tr("安装组件", "Components"),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(8.dp))
        Text(
            tr("$picked / $total", "$picked / $total"),
            style = MaterialTheme.typography.bodySmall,
            color = if (picked == total) scheme.onSurfaceVariant else scheme.primary
        )
        Spacer(Modifier.weight(1f))
        PuiIconView(PuiIcon.ChevronRight, Modifier.size(16.dp), tint = scheme.onSurfaceVariant)
    }
}

@Composable
private fun SplitPickerDialog(
    info: ApkInfo,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    val all = remember(info) { info.splits.map { it.absolutePath } }
    // 按本机 ABI / 密度 / 语言判断哪些分片用得上（见 core/SplitCompat）
    val analyzed = remember(info) { com.panl.installer.core.SplitCompat.analyze(context, info.splits) }
    val deviceSummary = remember { com.panl.installer.core.SplitCompat.deviceSummary(context) }
    // 默认只勾「本机兼容」的那几个；不兼容的仍然列出来，手动能勾
    var selected by remember(info) {
        mutableStateOf(
            info.selectedSplits.ifEmpty {
                analyzed.filter { it.compatible }.map { it.file.absolutePath }.toSet()
            }
        )
    }
    var onlyCompatible by remember(info) { androidx.compose.runtime.mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            // 让弹窗窗口铺到状态栏/导航条底下：否则压暗层只盖住内容区，
            // 顶部状态栏和底部导航条还是亮的（用户截图里圈出来的两处）
            decorFitsSystemWindows = false
        )
    ) {
        DialogBlurBehind()
        // 压暗层和卡片放同一个 Box 里居中：Dialog 关掉平台默认宽度后内容是从左上角开始排的，
        // 之前直接平铺就会贴到屏幕顶部（用户看到的「位置不对」）
        Box(
            Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(20.dp)
        ) {
            Text(
                tr("选择要安装的组件", "Choose components"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                tr(
                    "base.apk 必装；默认勾选与这台设备匹配的分片",
                    "base.apk is required; splits matching this device are pre-selected"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                tr("本机：$deviceSummary", "This device: $deviceSummary"),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.primary
            )
            Spacer(Modifier.height(8.dp))

            // 只看兼容项：分片多的包（几百个语言包）开了它才好找
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    tr("只显示本机兼容", "Compatible only"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface
                )
                Spacer(Modifier.weight(1f))
                com.panl.pui.PuiSwitch(
                    checked = onlyCompatible,
                    onChange = { onlyCompatible = it },
                    modifier = Modifier.height(26.dp)
                )
            }
            Spacer(Modifier.height(8.dp))

            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // base.apk 固定勾上、点不动
                SplitRow(
                    name = "base.apk",
                    checked = true,
                    enabled = false,
                    onClick = {}
                )
                analyzed
                    .filter { !onlyCompatible || it.compatible }
                    .forEach { split ->
                        val key = split.file.absolutePath
                        SplitRow(
                            name = split.file.name,
                            tag = "${com.panl.installer.core.SplitCompat.kindLabel(split.kind)} · ${split.token}",
                            compatible = split.compatible,
                            checked = key in selected,
                            enabled = true,
                            onClick = {
                                selected = if (key in selected) selected - key else selected + key
                            }
                        )
                    }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PuiButton(
                    text = tr("全选", "All"),
                    onClick = { selected = all.toSet() },
                    style = PuiButtonStyle.Text
                )
                PuiButton(
                    text = tr("反选", "Invert"),
                    onClick = {
                        selected = all.filterNot { it in selected }.toSet()
                    },
                    style = PuiButtonStyle.Text
                )
                Spacer(Modifier.weight(1f))
                PuiButton(
                    text = tr("取消", "Cancel"),
                    onClick = onDismiss,
                    style = PuiButtonStyle.Ghost
                )
                Spacer(Modifier.width(8.dp))
                // 一个都不选也允许：等于只装 base（有些包的分片本来就可选）
                PuiButton(text = tr("确定", "OK"), onClick = { onConfirm(selected) })
            }
        }
        }
    }
}

@Composable
private fun SplitRow(
    name: String,
    checked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String? = null,
    compatible: Boolean = true
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) scheme.primary else scheme.surfaceContainerLowest)
                .border(
                    width = 1.dp,
                    color = if (checked) scheme.primary else scheme.outlineVariant,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                PuiIconView(PuiIcon.Check, Modifier.size(14.dp), tint = scheme.onPrimary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    !enabled -> scheme.onSurfaceVariant
                    compatible -> scheme.onSurface
                    // 不兼容的压暗一点，但还能点
                    else -> scheme.onSurface.copy(alpha = 0.55f)
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (tag != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (compatible) tag else tr("$tag · 本机用不到", "$tag · not for this device"),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (compatible) scheme.onSurfaceVariant
                    else scheme.error.copy(alpha = 0.7f)
                )
            }
        }
    }
}
