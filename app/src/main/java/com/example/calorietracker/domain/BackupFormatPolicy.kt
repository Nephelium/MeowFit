package com.example.calorietracker.domain

object BackupFormatPolicy {
    const val CURRENT_VERSION = 7
    const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024
    const val MAX_JSON_BYTES = 10L * 1024 * 1024
    const val MAX_IMAGE_BYTES = 20L * 1024 * 1024

    fun validatePayload(jsonBytes: Long, images: List<Long>) {
        require(jsonBytes in 1..MAX_JSON_BYTES) { "备份数据超过 10 MiB，无法生成可恢复的备份" }
        require(images.all { it in 1..MAX_IMAGE_BYTES }) { "备份图片超过 20 MiB 或为空" }
        require(jsonBytes + images.sum() <= MAX_ARCHIVE_BYTES) { "备份解压内容超过 100 MiB" }
    }

    fun validateVersion(version: Int) {
        require(version in 1..CURRENT_VERSION) { "不支持此备份版本：$version" }
    }

    fun isZip(bytes: ByteArray): Boolean = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4b.toByte() && bytes[2] == 3.toByte() && bytes[3] == 4.toByte()

    fun decodeJson(bytes: ByteArray): String {
        require(bytes.size <= MAX_JSON_BYTES) { "备份 JSON 超过 10 MiB" }
        return bytes.toString(Charsets.UTF_8).trim().removePrefix("\uFEFF").trim()
    }
}
