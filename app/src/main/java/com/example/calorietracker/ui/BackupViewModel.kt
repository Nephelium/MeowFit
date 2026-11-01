package com.example.calorietracker.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.calorietracker.data.AppDatabase
import com.example.calorietracker.data.backup.AutoBackupResult
import com.example.calorietracker.data.backup.BackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getDatabase(application)
    private val backupManager = BackupManager(application, db)

    private val _status = MutableStateFlow<String>("就绪")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _lastAutoBackupTime = MutableStateFlow(formatTime(backupManager.getAutoBackupTime()))
    val lastAutoBackupTime: StateFlow<String> = _lastAutoBackupTime.asStateFlow()

    init {
        checkAutoBackup()
    }

    /** 启动时及获得存储权限后调用：今天还没成功写入本机备份时执行一次自动备份。 */
    fun checkAutoBackup() {
        val lastTime = backupManager.getAutoBackupTime()
        _lastAutoBackupTime.value = formatTime(lastTime)
        
        // Simple daily check: if last backup was not today, perform backup
        val today = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val lastBackupDay = if (lastTime > 0) SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(lastTime)) else ""
        
        if (today != lastBackupDay) {
            performAutoBackup()
        }
    }

    private fun formatTime(time: Long): String {
        return if (time > 0) {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(time))
        } else {
            "无"
        }
    }

    fun performAutoBackup() {
        viewModelScope.launch {
            try {
                val result = backupManager.performAutoBackup()
                _lastAutoBackupTime.value = formatTime(backupManager.getAutoBackupTime())
                when (result) {
                    AutoBackupResult.LOCAL_ONLY -> _status.value = "自动备份未能写入下载目录，下次启动会重试"
                    AutoBackupResult.SKIPPED_SUSPENDED -> _status.value = "数据已清空，自动备份已暂停：恢复备份或手动备份后恢复"
                    AutoBackupResult.FAILED -> _status.value = "自动备份失败: ${backupManager.lastError ?: "未知错误"}"
                    AutoBackupResult.EXPORTED, AutoBackupResult.SKIPPED_EMPTY -> Unit
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _status.value = "自动备份失败: ${e.localizedMessage ?: "未知错误"}"
            }
        }
    }

    fun performManualBackup(uri: Uri) {
        viewModelScope.launch {
            _isLoading.value = true
            _status.value = "正在备份..."
            try {
                val success = backupManager.performManualBackup(uri)
                _status.value = if (success) "备份成功" else "备份失败：${backupManager.lastError ?: "无法写入目标文件"}"
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _status.value = "错误: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun performQuickBackup() {
        viewModelScope.launch {
            _isLoading.value = true
            _status.value = "正在备份到下载目录..."
            try {
                // Re-use auto backup logic which includes export; a user tap also lifts the post-clear suspension.
                _status.value = when (backupManager.performAutoBackup(userRequested = true)) {
                    AutoBackupResult.EXPORTED -> "备份成功: Download/MeowFit/MeowFit_AutoBackup.zip"
                    AutoBackupResult.LOCAL_ONLY -> "已保存本机备份，但未能写入下载目录：${backupManager.lastError ?: "请检查存储权限"}"
                    AutoBackupResult.SKIPPED_EMPTY -> "当前没有可备份的记录，已保留原有备份"
                    AutoBackupResult.SKIPPED_SUSPENDED, AutoBackupResult.FAILED ->
                        "备份失败：${backupManager.lastError ?: "无法写入目标文件"}"
                }
                // Update last auto backup time since we ran it
                _lastAutoBackupTime.value = formatTime(backupManager.getAutoBackupTime())
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _status.value = "错误: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            _isLoading.value = true
            _status.value = "正在恢复..."
            try {
                val success = backupManager.restoreFromUri(uri)
                _status.value = if (success) "恢复成功" else "恢复失败：${backupManager.lastError ?: "无法读取备份文件"}"
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _status.value = "错误: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun clearAllDataAndCache() {
        viewModelScope.launch {
            _isLoading.value = true
            _status.value = "正在清空数据与缓存..."
            try {
                val cacheCleared = backupManager.clearAllDataAndCache()
                _lastAutoBackupTime.value = formatTime(backupManager.getAutoBackupTime())
                _status.value = if (cacheCleared) {
                    "已清空所有数据与缓存，请从备份恢复"
                } else {
                    "数据已清空，部分缓存清理失败"
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _status.value = "错误: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}

class BackupViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BackupViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BackupViewModel(application) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
