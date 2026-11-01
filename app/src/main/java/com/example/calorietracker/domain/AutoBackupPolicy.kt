package com.example.calorietracker.domain

/** 备份内容中真正由用户产生的数据量；只填写个人资料不算。 */
data class BackupContentSummary(
    val recordsWithValues: Int,
    val items: Int,
    val chatMessages: Int,
    val weeklySummaries: Int,
    val foodTemplates: Int
)

enum class AutoBackupDecision { WRITE, SKIP_EMPTY, SKIP_SUSPENDED }

/**
 * 自动备份会覆盖下载目录中的固定文件。数据库为空或刚被清空时写入，会把用户唯一的旧备份换成空数据，
 * 因此空数据一律不写；清空数据后暂停自动备份，直到恢复成功或用户主动备份。
 */
object AutoBackupPolicy {
    fun recordHasValues(weight: Float?, water: Int, sleepMinutes: Int, medicationTaken: String?): Boolean =
        (weight != null && weight.isFinite() && weight > 0f) || water > 0 || sleepMinutes > 0 ||
            medicationTaken.orEmpty().split(',').any { it.trim() == "1" }

    fun hasUserData(summary: BackupContentSummary): Boolean = with(summary) {
        recordsWithValues > 0 || items > 0 || chatMessages > 0 || weeklySummaries > 0 || foodTemplates > 0
    }

    fun decide(summary: BackupContentSummary, suspended: Boolean, userRequested: Boolean): AutoBackupDecision = when {
        !hasUserData(summary) -> AutoBackupDecision.SKIP_EMPTY
        suspended && !userRequested -> AutoBackupDecision.SKIP_SUSPENDED
        else -> AutoBackupDecision.WRITE
    }
}
