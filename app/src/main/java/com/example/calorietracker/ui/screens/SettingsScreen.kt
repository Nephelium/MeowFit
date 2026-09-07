package com.example.calorietracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CutCornerShape as RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.calorietracker.data.UserProfileEntity
import com.example.calorietracker.BuildConfig
import com.example.calorietracker.domain.CalendarMetricId

import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Update
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource

import com.example.calorietracker.data.update.UpdateStatus
import com.example.calorietracker.util.LauncherIcon
import androidx.compose.foundation.Image
import com.example.calorietracker.ui.components.PixelJournalBanner
import com.example.calorietracker.ui.components.PixelSectionLabel
import androidx.compose.ui.text.font.FontWeight
import com.example.calorietracker.ui.theme.AppFontMode

@Composable
fun SettingsScreen(
    userProfile: UserProfileEntity?,
    availableExercises: List<String>,
    updateStatus: UpdateStatus = UpdateStatus.Idle,
    onEditProfile: () -> Unit,
    onBackupSettings: () -> Unit,
    onAiSettings: () -> Unit,
    onSystemPromptSettings: () -> Unit,
    onUpdateSleepGoal: (Float) -> Unit,
    onUpdateExcludedExercises: (String) -> Unit,
    onUpdateShowMacros: (Boolean) -> Unit,
    onUpdateTodayThemeIndex: (Int) -> Unit,
    onUpdateWeekStartDay: (Int) -> Unit,
    onUpdateMedicationEnabled: (Boolean) -> Unit = {},
    onUpdateMedications: (String, String) -> Unit = { _, _ -> },
    onCheckUpdate: (String) -> Unit = {},
    onDismissUpdateDialog: () -> Unit = {},
    selectedLauncherIcon: LauncherIcon = LauncherIcon.default,
    onLauncherIconSelected: (LauncherIcon) -> Unit = {},
    fontMode: AppFontMode = AppFontMode.MEOW_FIT,
    onFontModeChange: (AppFontMode) -> Unit = {},
    visibleCalendarMetricIds: Set<CalendarMetricId> = CalendarMetricId.entries.toSet(),
    onVisibleCalendarMetricsChange: (Set<CalendarMetricId>) -> Unit = {}
) {
    val currentVersion = BuildConfig.VERSION_NAME
    val isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme()
    val selectedThemeIndex = userProfile?.selectedTodayThemeIndex ?: 0
    val selectedTheme = remember(selectedThemeIndex) { getTodayVisualTheme(selectedThemeIndex) }
    val backgroundSeed = remember(selectedThemeIndex) { (selectedThemeIndex + 1) * 1031 }
    val cardColor = remember(selectedTheme, isDarkTheme) { themedDashboardCardColor(selectedTheme, isDarkTheme) }
    val onCardColor = com.example.calorietracker.ui.theme.onCardColor(cardColor, isDarkTheme)
    val accentColor = remember(selectedTheme, isDarkTheme) { themedAccentColor(selectedTheme, isDarkTheme) }
    val sectionTitleColor = if (isDarkTheme) Color.White else Color.Black

    var showSleepDialog by remember { mutableStateOf(false) }
    var showExcludedDialog by remember { mutableStateOf(false) }
    var showTodayThemeDialog by remember { mutableStateOf(false) }
    var showWeekStartDialog by remember { mutableStateOf(false) }
    var showMedicationDialog by remember { mutableStateOf(false) }
    var showAppIconDialog by remember { mutableStateOf(false) }
    var showFontDialog by remember { mutableStateOf(false) }
    var showCalendarMetricsDialog by remember { mutableStateOf(false) }

    // Auto-show dialog if status changes to something relevant
    if (updateStatus !is UpdateStatus.Idle) {
        CheckUpdateDialog(
            status = updateStatus,
            onDismiss = onDismissUpdateDialog,
            onCheck = { onCheckUpdate(currentVersion) },
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor,
            currentVersion = currentVersion
        )
    }

    if (showSleepDialog && userProfile != null) {
        SleepGoalDialog(
            currentGoal = userProfile.sleepGoal,
            onDismiss = { showSleepDialog = false },
            onConfirm = { 
                onUpdateSleepGoal(it)
                showSleepDialog = false
            },
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor
        )
    }

    if (showExcludedDialog && userProfile != null) {
        ExcludedExercisesDialog(
            currentExcluded = userProfile.excludedExercises,
            availableExercises = availableExercises,
            onDismiss = { showExcludedDialog = false },
            onConfirm = { 
                onUpdateExcludedExercises(it)
                showExcludedDialog = false
            },
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor
        )
    }

    if (showTodayThemeDialog) {
        TodayThemeDialog(
            currentIndex = userProfile?.selectedTodayThemeIndex ?: 0,
            onDismiss = { showTodayThemeDialog = false },
            onConfirm = {
                onUpdateTodayThemeIndex(it)
                showTodayThemeDialog = false
            },
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor
        )
    }

    if (showMedicationDialog && userProfile != null) {
        MedicationDialog(
            currentMedications = userProfile.medications,
            currentMedicationTimes = userProfile.medicationTimes,
            onDismiss = { showMedicationDialog = false },
            onConfirm = { meds, times ->
                onUpdateMedications(meds, times)
                showMedicationDialog = false
            },
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor
        )
    }

    if (showWeekStartDialog) {
        WeekStartDayDialog(
            currentWeekStartDay = userProfile?.weekStartDay ?: java.util.Calendar.SUNDAY,
            onDismiss = { showWeekStartDialog = false },
            onConfirm = {
                onUpdateWeekStartDay(it)
                showWeekStartDialog = false
            },
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor
        )
    }

    if (showAppIconDialog) {
        AppIconDialog(
            selectedIcon = selectedLauncherIcon,
            onDismiss = { showAppIconDialog = false },
            onSelect = onLauncherIconSelected,
            containerColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor
        )
    }

    if (showFontDialog) {
        FontModeDialog(
            currentMode = fontMode,
            cardColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor,
            onDismiss = { showFontDialog = false },
            onSelect = {
                onFontModeChange(it)
                showFontDialog = false
            }
        )
    }

    if (showCalendarMetricsDialog) {
        CalendarMetricVisibilityDialog(
            currentVisibleMetricIds = visibleCalendarMetricIds,
            cardColor = cardColor,
            textColor = onCardColor,
            accentColor = accentColor,
            onDismiss = { showCalendarMetricsDialog = false },
            onConfirm = {
                onVisibleCalendarMetricsChange(it)
                showCalendarMetricsDialog = false
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TodayBackground(
            theme = selectedTheme,
            seed = backgroundSeed,
            isDarkTheme = isDarkTheme,
            modifier = Modifier
                .matchParentSize()
                .blur(if (isDarkTheme) 35.dp else 18.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .verticalScroll(rememberScrollState())
                .padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
        Text(
            "设置", 
            style = MaterialTheme.typography.headlineMedium, 
            color = onCardColor,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp)
        )

        PixelJournalBanner(
            title = "猫猫手账小屋",
            subtitle = "把设置整理好，记录会更顺手喵",
            accentColor = accentColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("账户与资料", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SettingsItem(
            icon = Icons.Default.Person,
            title = "个人信息",
            subtitle = if (userProfile != null) "${userProfile.name} · 目标: ${userProfile.targetWeight}kg" else "点击完善资料",
            onClick = onEditProfile,
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            icon = Icons.Default.Bedtime,
            title = "每日睡眠目标",
            subtitle = if (userProfile != null) "${userProfile.sleepGoal} 小时" else "未设置",
            onClick = { showSleepDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )
        
        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("服药管理", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SwitchSettingsItem(
            icon = Icons.Default.Face,
            title = "启用服药提醒",
            subtitle = "在首页和日历中跟踪每日服药情况",
            checked = userProfile?.medicationEnabled ?: false,
            onCheckedChange = onUpdateMedicationEnabled,
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        if (userProfile?.medicationEnabled == true) {
            Spacer(modifier = Modifier.height(8.dp))
            SettingsItem(
                icon = Icons.Default.Edit,
                title = "管理药品",
                subtitle = if (userProfile.medications.isNotBlank()) 
                    "当前药品: ${userProfile.medications}" 
                else "点击添加需要服用的药品",
                onClick = { showMedicationDialog = true },
                cardColor = cardColor,
                iconTint = accentColor,
                textColor = onCardColor
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("目标设置", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SettingsItem(
            icon = Icons.Default.Close, // Using Close as Block/Ban icon
            title = "排除运动项目",
            subtitle = if (userProfile != null && userProfile.excludedExercises.isNotEmpty()) 
                "已排除: ${userProfile.excludedExercises}" 
            else "点击选择不计入统计的运动",
            onClick = { showExcludedDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("显示设置", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SwitchSettingsItem(
            icon = Icons.Default.Restaurant,
            title = "显示营养成分",
            subtitle = "在首页和添加记录时显示三大营养素",
            checked = userProfile?.showMacros ?: false,
            onCheckedChange = { onUpdateShowMacros(it) },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            icon = Icons.Default.DateRange,
            title = "日历显示项目",
            subtitle = if (visibleCalendarMetricIds.size == CalendarMetricId.entries.size) {
                "全部 7 项"
            } else {
                HeatmapMetric.entries
                    .filter { it.id in visibleCalendarMetricIds }
                    .joinToString("、") { it.label }
            },
            onClick = { showCalendarMetricsDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            icon = Icons.Default.Edit,
            title = "主页背景风格",
            subtitle = todayVisualThemePool[(userProfile?.selectedTodayThemeIndex ?: 0).coerceIn(0, todayVisualThemePool.lastIndex)].name,
            onClick = { showTodayThemeDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            icon = Icons.Default.Edit,
            title = "字体风格",
            subtitle = if (fontMode == AppFontMode.MEOW_FIT) "猫猫手账字体" else "手机系统字体",
            onClick = { showFontDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            icon = Icons.Default.DateRange,
            title = "每周起始日",
            subtitle = if ((userProfile?.weekStartDay ?: java.util.Calendar.SUNDAY) == java.util.Calendar.MONDAY) "周一" else "周日",
            onClick = { showWeekStartDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(8.dp))

        SettingsItem(
            icon = Icons.Default.Face,
            title = "更改 APP 图标",
            subtitle = "当前：${selectedLauncherIcon.displayName}",
            onClick = { showAppIconDialog = true },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("AI 助手", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SettingsItem(
            icon = Icons.Default.Face,
            title = "API 设置",
            subtitle = "配置 LLM 模型与密钥",
            onClick = onAiSettings,
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        SettingsItem(
            icon = Icons.Default.Edit,
            title = "系统提示词设置",
            subtitle = "修改 AI 对话与识图提示词",
            onClick = onSystemPromptSettings,
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("数据管理", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SettingsItem(
            icon = Icons.Default.Backup,
            title = "备份与恢复",
            subtitle = "本地自动备份与手动导出",
            onClick = onBackupSettings,
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )

        Spacer(modifier = Modifier.height(12.dp))

        PixelSectionLabel("关于", accentColor = accentColor, textColor = sectionTitleColor)
        Spacer(modifier = Modifier.height(6.dp))

        SettingsItem(
            icon = Icons.Default.Update,
            title = "检查更新",
            subtitle = "当前版本: $currentVersion",
            onClick = { onCheckUpdate(currentVersion) },
            cardColor = cardColor,
            iconTint = accentColor,
            textColor = onCardColor
        )
    }
    }
}

@Composable
fun CheckUpdateDialog(
    status: UpdateStatus,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color,
    currentVersion: String
) {
    val context = LocalContext.current
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("检查更新") },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text("当前版本: $currentVersion")
                MarkdownText(
                    text = "**近期更新**\n\n" +
                        "### 1.5.1\n" +
                        "- 状态栏边缘到边缘，背景图案延伸至状态栏\n" +
                        "- 滑动时状态栏渐显毛玻璃模糊效果\n" +
                        "- 新增「纯净素白」主页背景主题\n" +
                        "- 手动输入页面行高优化，备选项间距收紧\n" +
                        "- AI上下文长度新增「无限制」选项\n" +
                        "- 启动时自动联网检查更新，同版本只弹一次\n" +
                        "- 分析页面新增年份/月份/周导航与精简模式\n" +
                        "- 各页面顶部元素高度对齐\n" +
                        "### 1.5.0\n" +
                        "- 集成《中国食物成分表》1657条官方营养数据，支持智能搜索\n" +
                        "- 双源备选项：历史记录（紫色标签）+ 官方数据（绿色标签）\n" +
                        "- 官方数据默认100g，输入实际克数自动按比例折算\n" +
                        "- 新增饮食分析页面，周度营养可视化\n" +
                        "- 改进统计图表绘制方式\n" +
                        "### 1.4.1\n" +
                        "- 新增记录图片上传与预览\n" +
                        "- 优化餐次分组、首页分享升级为精美长图\n" +
                        "- 备份升级为含图片资源的zip方案\n" +
                        "### 1.4.0\n" +
                        "- 日历与分享体验优化，界面与主题表现改进",
                    baseColor = textColor.copy(alpha = 0.9f),
                    baseFontSize = 14f
                )
                
                when (status) {
                    is UpdateStatus.Idle -> {
                         LaunchedEffect(Unit) {
                             onCheck()
                         }
                         Row(verticalAlignment = Alignment.CenterVertically) {
                             CircularProgressIndicator(
                                 modifier = Modifier.size(24.dp),
                                 color = accentColor
                             )
                             Spacer(modifier = Modifier.width(16.dp))
                             Text("正在连接服务器...")
                         }
                    }
                    is UpdateStatus.Checking -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                             CircularProgressIndicator(
                                 modifier = Modifier.size(24.dp),
                                 color = accentColor
                             )
                             Spacer(modifier = Modifier.width(16.dp))
                             Text("正在检查更新...")
                         }
                    }
                    is UpdateStatus.UpdateAvailable -> {
                        Text(
                            "发现新版本: ${status.release.tagName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = accentColor
                        )
                        if (status.release.body.orEmpty().isNotBlank()) {
                            MarkdownText(
                                text = status.release.body.orEmpty(),
                                baseColor = textColor.copy(alpha = 0.9f),
                                baseFontSize = 14f,
                                modifier = Modifier
                                    .heightIn(max = 300.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(status.release.htmlUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.White
                            )
                        ) {
                            Text("去 GitHub 下载")
                        }
                    }
                    is UpdateStatus.NoUpdate -> {
                        Text("当前已是最新版本。", color = accentColor)
                    }
                    is UpdateStatus.Error -> {
                        Text(
                            "检查失败: ${status.message}",
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = onCheck,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color.White
                            )
                        ) {
                            Text("重试")
                        }
                    }
                }
                
                if (status !is UpdateStatus.UpdateAvailable) {
                    Divider()
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://zhuanlan.zhihu.com/p/2015441841684766800")) 
                            context.startActivity(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = accentColor
                        )
                    ) {
                        Text("下载慢？跳转文章查看")
                    }
                    
                    Text(
                        "注意: 作者手动上传至百度网盘的时间可能会有一定的延迟，请耐心等待。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = accentColor)
            ) {
                Text("关闭")
            }
        }
    )
}

@Composable
private fun FontModeDialog(
    currentMode: AppFontMode,
    cardColor: Color,
    textColor: Color,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSelect: (AppFontMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        title = { Text("选择字体") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple(AppFontMode.MEOW_FIT, "猫猫手账字体", "清晰无衬线正文 + 像素数字标签"),
                    Triple(AppFontMode.SYSTEM, "手机系统字体", "跟随当前手机的默认字体")
                ).forEach { (mode, title, subtitle) ->
                    val selected = currentMode == mode
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(mode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) accentColor.copy(alpha = 0.16f) else textColor.copy(alpha = 0.05f),
                        border = BorderStroke(1.dp, if (selected) accentColor else textColor.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelect(mode) },
                                colors = RadioButtonDefaults.colors(selectedColor = accentColor)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = textColor.copy(alpha = 0.7f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = accentColor) }
        }
    )
}

@Composable
private fun CalendarMetricVisibilityDialog(
    currentVisibleMetricIds: Set<CalendarMetricId>,
    cardColor: Color,
    textColor: Color,
    accentColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (Set<CalendarMetricId>) -> Unit
) {
    var selectedMetricIds by remember(currentVisibleMetricIds) {
        mutableStateOf(currentVisibleMetricIds.ifEmpty { setOf(CalendarMetricId.NET) })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        title = { Text("日历显示项目") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    "减少项目可以保留中文标签；空间不足时会自动改用 emoji。至少保留一项。",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.72f),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                HeatmapMetric.entries.forEach { metric ->
                    val checked = metric.id in selectedMetricIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedMetricIds = if (checked) {
                                    if (selectedMetricIds.size > 1) selectedMetricIds - metric.id
                                    else selectedMetricIds
                                } else {
                                    selectedMetricIds + metric.id
                                }
                            }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(metric.compactLabel, modifier = Modifier.width(34.dp))
                        Text(metric.label, modifier = Modifier.weight(1f), color = textColor)
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { nextChecked ->
                                selectedMetricIds = if (nextChecked) {
                                    selectedMetricIds + metric.id
                                } else if (selectedMetricIds.size > 1) {
                                    selectedMetricIds - metric.id
                                } else {
                                    selectedMetricIds
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = accentColor)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMetricIds) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = accentColor)) {
                Text("取消")
            }
        }
    )
}

@Composable
fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    cardColor: Color = MaterialTheme.colorScheme.surface,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, iconTint.copy(alpha = 0.14f))
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(iconTint.copy(alpha = 0.13f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = textColor, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = textColor.copy(alpha = 0.72f), maxLines = 2)
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = textColor.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun TodayThemeDialog(
    currentIndex: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color
) {
    var selected by remember(currentIndex) { mutableIntStateOf(currentIndex.coerceIn(0, todayVisualThemePool.lastIndex)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择主页背景风格") },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "选择一个你喜欢的主页背景风格",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.82f)
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(todayVisualThemePool) { index, theme ->
                        val isSelected = selected == index
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selected = index },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) accentColor.copy(alpha = 0.18f) else textColor.copy(alpha = 0.06f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.width(56.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(11.dp)
                                            .background(Color(theme.lightBgColor), RoundedCornerShape(6.dp))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(11.dp)
                                            .background(Color(theme.lightTopGradientColor), RoundedCornerShape(6.dp))
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = theme.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = textColor
                                    )
                                    Text(
                                        text = theme.patternEmoji.take(3).joinToString("  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = textColor.copy(alpha = 0.82f)
                                    )
                                }
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selected = index },
                                    colors = RadioButtonDefaults.colors(selectedColor = accentColor)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) {
                Text("应用", color = accentColor)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = textColor.copy(alpha = 0.82f))
            }
        }
    )
}

@Composable
fun ExcludedExercisesDialog(
    currentExcluded: String,
    availableExercises: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color
) {
    // Parse current excluded list
    val currentSet = remember(currentExcluded) {
        if (currentExcluded.isBlank()) emptySet() 
        else currentExcluded.split(",").map { it.trim() }.toSet()
    }
    
    // Track selected items
    val selectedItems = remember { mutableStateListOf<String>().apply { addAll(currentSet) } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择排除的运动项目") },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column(modifier = Modifier.heightIn(max = 400.dp)) {
                Text(
                    "被选中的项目将不计入日历运动消耗和运动统计，但仍会参与热量缺口计算。",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.82f),
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                
                if (availableExercises.isEmpty()) {
                    Text("暂无运动记录可选", style = MaterialTheme.typography.bodyMedium, color = Color.Gray)
                } else {
                    LazyColumn {
                        items(availableExercises) { exercise ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (selectedItems.contains(exercise)) {
                                            selectedItems.remove(exercise)
                                        } else {
                                            selectedItems.add(exercise)
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selectedItems.contains(exercise),
                                    onCheckedChange = { checked ->
                                        if (checked) selectedItems.add(exercise) else selectedItems.remove(exercise)
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = accentColor
                                    )
                                )
                                Text(
                                    text = exercise,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textColor,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(selectedItems.joinToString(","))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = textColor.copy(alpha = 0.82f))
            }
        }
    )
}

@Composable
fun SleepGoalDialog(
    currentGoal: Float,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color
) {
    var goalStr by remember { mutableStateOf(currentGoal.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置每日睡眠目标") },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column {
                OutlinedTextField(
                    value = goalStr,
                    onValueChange = { 
                        goalStr = it
                        error = null
                    },
                    label = { Text("目标时长 (小时)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                    )
                }
                Text(
                    "建议设置在 7-9 小时之间 (范围: 5-10)",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.82f),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val goal = goalStr.toFloatOrNull()
                    if (goal != null && goal > 5 && goal < 10) {
                        onConfirm(goal)
                    } else {
                        error = "请输入大于5且小于10的数值"
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = textColor.copy(alpha = 0.82f))
            }
        }
    )
}

@Composable
fun WeekStartDayDialog(
    currentWeekStartDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color
) {
    var selectedDay by remember(currentWeekStartDay) {
        mutableIntStateOf(if (currentWeekStartDay == java.util.Calendar.MONDAY) java.util.Calendar.MONDAY else java.util.Calendar.SUNDAY)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置每周起始日") },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    java.util.Calendar.SUNDAY to "周日",
                    java.util.Calendar.MONDAY to "周一"
                ).forEach { (value, label) ->
                    Surface(
                        onClick = { selectedDay = value },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selectedDay == value) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selectedDay == value) accentColor.copy(alpha = 0.7f) else textColor.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = if (selectedDay == value) accentColor else textColor.copy(alpha = 0.92f)
                            )
                            RadioButton(
                                selected = selectedDay == value,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = accentColor,
                                    unselectedColor = textColor.copy(alpha = 0.48f)
                                )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDay) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = textColor.copy(alpha = 0.82f))
            }
        }
    )
}


@Composable
fun MedicationDialog(
    currentMedications: String,
    currentMedicationTimes: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color
) {
    val currentList = remember(currentMedications) {
        if (currentMedications.isBlank()) mutableListOf<String>()
        else currentMedications.split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
    }
    val currentTimesList = remember(currentMedicationTimes) {
        if (currentMedicationTimes.isBlank()) mutableListOf<String>()
        else currentMedicationTimes.split(",").map { it.trim() }.toMutableList()
    }
    val medications = remember { mutableStateListOf<String>().apply { addAll(currentList) } }
    val medicationTimes = remember { mutableStateListOf<String>().apply { addAll(currentTimesList) } }
    var newMedName by remember { mutableStateOf("") }
    var newMedTime by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("管理药品", color = textColor) },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column(modifier = Modifier.heightIn(max = 400.dp)) {
                Text(
                    "添加你每天需要服用的药品，可在首页打卡。",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.82f),
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Add new medication
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = newMedName,
                        onValueChange = { newMedName = it; error = null },
                        label = { Text("药品名称", maxLines = 1) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = textColor.copy(alpha = 0.4f),
                            focusedTextColor = textColor,
                            unfocusedTextColor = textColor,
                            cursorColor = accentColor
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = {
                            val cal = java.util.Calendar.getInstance()
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    newMedTime = String.format("%02d:%02d", hour, minute)
                                },
                                cal.get(java.util.Calendar.HOUR_OF_DAY),
                                cal.get(java.util.Calendar.MINUTE),
                                true
                            ).show()
                        },
                        modifier = Modifier.width(100.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = if (newMedTime.isBlank()) "时间" else newMedTime,
                            color = if (newMedTime.isBlank()) textColor.copy(alpha = 0.6f) else accentColor,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val name = newMedName.trim()
                            if (name.isBlank()) {
                                error = "请输入药品名称"
                            } else if (medications.contains(name)) {
                                error = "该药品已存在"
                            } else {
                                medications.add(name)
                                medicationTimes.add(newMedTime.trim())
                                newMedName = ""
                                newMedTime = ""
                                error = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("添加")
                    }
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 16.dp, top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // List existing medications
                if (medications.isEmpty()) {
                    Text(
                        "还没有添加药品",
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor.copy(alpha = 0.5f)
                    )
                } else {
                    medications.forEachIndexed { index, med ->
                        val time = medicationTimes.getOrElse(index) { "" }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = textColor.copy(alpha = 0.06f)
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = med,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textColor
                                    )
                                    if (time.isNotBlank()) {
                                        Text(
                                            text = time,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = textColor.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        medications.removeAt(index)
                                        if (index < medicationTimes.size) medicationTimes.removeAt(index)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "删除",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(medications.joinToString(","), medicationTimes.joinToString(","))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color.White
                )
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = textColor.copy(alpha = 0.82f))
            }
        }
    )
}

@Composable
fun AppIconDialog(
    selectedIcon: LauncherIcon,
    onDismiss: () -> Unit,
    onSelect: (LauncherIcon) -> Unit,
    containerColor: Color,
    textColor: Color,
    accentColor: Color
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("挑一枚喜欢的图标", color = textColor, fontWeight = FontWeight.SemiBold) },
        containerColor = containerColor,
        titleContentColor = textColor,
        textContentColor = textColor,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "五种风格，陪你记录每一天。轻点即可更换桌面图标，桌面刷新可能需要几秒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor.copy(alpha = 0.82f)
                )

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 410.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        count = LauncherIcon.entries.size,
                        key = { LauncherIcon.entries[it].id }
                    ) { index ->
                        val icon = LauncherIcon.entries[index]
                        val selected = icon == selectedIcon
                        Surface(
                            onClick = { onSelect(icon) },
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                            color = if (selected) accentColor.copy(alpha = 0.12f) else Color.Transparent,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) accentColor else textColor.copy(alpha = 0.16f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .size(82.dp)
                                            .background(
                                                color = colorResource(icon.backgroundColorRes),
                                                shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Image(
                                            painter = painterResource(icon.foregroundRes),
                                            contentDescription = icon.displayName,
                                            modifier = Modifier.fillMaxSize().padding(9.dp)
                                        )
                                    }
                                    if (selected) {
                                        Surface(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(24.dp),
                                            shape = androidx.compose.foundation.shape.CircleShape,
                                            color = accentColor
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "当前图标",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(4.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = icon.displayName,
                                    color = textColor,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(icon.styleDescription, color = textColor.copy(alpha = 0.60f), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = accentColor)
            ) {
                Text("关闭")
            }
        }
    )
}
