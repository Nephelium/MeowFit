package com.example.calorietracker.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.calorietracker.R

enum class LauncherIcon(
    val id: String,
    val displayName: String,
    @DrawableRes val foregroundRes: Int,
    @ColorRes val backgroundColorRes: Int,
    @DrawableRes val launcherRes: Int,
    val aliasName: String,
    val enabledByDefault: Boolean = false
) {
    CAT_JOURNAL(
        id = "cat_journal",
        displayName = "猫猫手账",
        foregroundRes = R.drawable.icon_cat_journal_foreground,
        backgroundColorRes = R.color.icon_cat_journal_background,
        launcherRes = R.mipmap.ic_launcher_cat_journal,
        aliasName = ".launcher.CatJournal",
        enabledByDefault = true
    ),
    RETRO_ANIME(
        id = "retro_anime",
        displayName = "元气漫画",
        foregroundRes = R.drawable.icon_retro_anime_foreground,
        backgroundColorRes = R.color.icon_retro_anime_background,
        launcherRes = R.mipmap.ic_launcher_retro_anime,
        aliasName = ".launcher.RetroAnime"
    ),
    MINIMAL_FITNESS(
        id = "minimal_fitness",
        displayName = "极简健身",
        foregroundRes = R.drawable.icon_minimal_fitness_foreground,
        backgroundColorRes = R.color.icon_minimal_fitness_background,
        launcherRes = R.mipmap.ic_launcher_minimal_fitness,
        aliasName = ".launcher.MinimalFitness"
    ),
    SOFT_CUTE(
        id = "soft_cute",
        displayName = "软糖猫猫",
        foregroundRes = R.drawable.icon_soft_cute_foreground,
        backgroundColorRes = R.color.icon_soft_cute_background,
        launcherRes = R.mipmap.ic_launcher_soft_cute,
        aliasName = ".launcher.SoftCute"
    ),
    PIXEL_SPORT(
        id = "pixel_sport",
        displayName = "像素运动",
        foregroundRes = R.drawable.icon_pixel_sport_foreground,
        backgroundColorRes = R.color.icon_pixel_sport_background,
        launcherRes = R.mipmap.ic_launcher_pixel_sport,
        aliasName = ".launcher.PixelSport"
    );

    val styleDescription: String get() = when (this) {
        CAT_JOURNAL -> "奶油手账 · 温暖日常"
        RETRO_ANIME -> "复古漫画 · 元气出发"
        MINIMAL_FITNESS -> "极简线条 · 轻盈自律"
        SOFT_CUTE -> "柔软黏土 · 松弛陪伴"
        PIXEL_SPORT -> "像素游戏 · 每日升级"
    }

    companion object {
        val default: LauncherIcon = CAT_JOURNAL

        fun fromId(id: String?): LauncherIcon? = entries.firstOrNull { it.id == id }
    }
}

object LauncherIconManager {
    private const val PREFS_NAME = "launcher_icon_preferences"
    private const val KEY_SELECTED_ICON = "selected_icon"

    fun currentIcon(context: Context): LauncherIcon {
        val enabledIcons = LauncherIcon.entries.filter { isEffectivelyEnabled(context, it) }
        val stored = LauncherIcon.fromId(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_ICON, null)
        )
        val selected = when {
            enabledIcons.size == 1 -> enabledIcons.single()
            stored != null && stored in enabledIcons -> stored
            else -> LauncherIcon.default
        }
        if (stored != selected) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SELECTED_ICON, selected.id)
                .apply()
        }
        return selected
    }

    @Synchronized
    fun selectIcon(context: Context, icon: LauncherIcon): Result<Unit> {
        val packageManager = context.packageManager
        val components = LauncherIcon.entries.associateWith { componentName(context, it) }
        val previousStates = components.mapValues { (_, component) ->
            packageManager.getComponentEnabledSetting(component)
        }

        return try {
            packageManager.setComponentEnabledSetting(
                components.getValue(icon),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            LauncherIcon.entries.filterNot { it == icon }.forEach { other ->
                packageManager.setComponentEnabledSetting(
                    components.getValue(other),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            check(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_SELECTED_ICON, icon.id)
                    .commit()
            ) { "无法保存图标选择" }
            IconManager.deleteCustomIcon(context)
            Result.success(Unit)
        } catch (error: Exception) {
            previousStates.forEach { (launcherIcon, state) ->
                runCatching {
                    packageManager.setComponentEnabledSetting(
                        components.getValue(launcherIcon),
                        state,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            Result.failure(error)
        }
    }

    fun loadSelectedIconBitmap(context: Context, size: Int): Bitmap? {
        val icon = currentIcon(context)
        return ContextCompat.getDrawable(context, icon.launcherRes)
            ?.toBitmap(size, size, Bitmap.Config.ARGB_8888)
    }

    private fun isEffectivelyEnabled(context: Context, icon: LauncherIcon): Boolean {
        return when (
            context.packageManager.getComponentEnabledSetting(componentName(context, icon))
        ) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> icon.enabledByDefault
        }
    }

    private fun componentName(context: Context, icon: LauncherIcon): ComponentName =
        ComponentName(context.packageName, context.packageName + icon.aliasName)
}
