package com.example.calorietracker.domain

import org.junit.Assert.*
import org.junit.Test

class BackupFormatPolicyTest {
    @Test fun jsonSizeIsCheckedBeforeCompressedSize() {
        assertFalse(runCatching { BackupFormatPolicy.validatePayload(11L * 1024 * 1024, emptyList()) }.isSuccess)
    }
    @Test fun totalUncompressedLimitAlsoAppliesToExports() {
        assertFalse(runCatching { BackupFormatPolicy.validatePayload(1024, List(6) { 20L * 1024 * 1024 }) }.isSuccess)
        BackupFormatPolicy.validatePayload(1024, listOf(1000, 2000))
    }
    @Test fun recognizesZipAndLegacyJsonWithBom() {
        assertTrue(BackupFormatPolicy.isZip(byteArrayOf(0x50, 0x4b, 3, 4)))
        assertFalse(BackupFormatPolicy.isZip("\uFEFF {\"version\":1}".toByteArray()))
        assertEquals("{}", BackupFormatPolicy.decodeJson("\uFEFF {}".toByteArray()))
    }
    @Test fun rejectsNewerFormatsWithoutPartialRestore() {
        assertFalse(runCatching { BackupFormatPolicy.validateVersion(99) }.isSuccess)
        BackupFormatPolicy.validateVersion(1)
        BackupFormatPolicy.validateVersion(7)
    }
}
