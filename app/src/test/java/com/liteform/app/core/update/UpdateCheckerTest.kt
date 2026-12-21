package com.liteform.app.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun newerPatchVersionComparesGreater() {
        assertTrue(compareVersions("1.0.2", "1.0.1") > 0)
        assertTrue(compareVersions("1.0.1", "1.0.2") < 0)
    }

    @Test
    fun equalVersionsCompareZeroRegardlessOfPrefixOrMissingParts() {
        assertEquals(0, compareVersions("v1.0.1", "1.0.1"))
        assertEquals(0, compareVersions("V2.0", "2.0.0"))
        assertEquals(0, compareVersions("1.0.1", "1.0.1"))
    }

    @Test
    fun numericComponentsCompareNumericallyNotLexically() {
        assertTrue(compareVersions("1.10.0", "1.9.9") > 0)
        assertTrue(compareVersions("2.0.0", "1.99.99") > 0)
    }

    @Test
    fun normalizeStripsLeadingVAndSuffix() {
        assertEquals("1.0.2", normalizeVersion("v1.0.2"))
        assertEquals("1.0.2", normalizeVersion(" 1.0.2-beta "))
    }

    private fun asset(name: String) = ReleaseAsset(
        name = name,
        downloadUrl = "https://example.com/$name",
        sizeBytes = 1024
    )

    @Test
    fun pickApkAssetPrefersLiteFormApk() {
        val picked = pickApkAsset(
            listOf(asset("other.apk"), asset("LiteForm-v1.0.2.apk"), asset("notes.zip"))
        )
        assertEquals("LiteForm-v1.0.2.apk", picked?.name)
    }

    @Test
    fun pickApkAssetFallsBackToFirstApkAndIgnoresNonApk() {
        val picked = pickApkAsset(listOf(asset("release.aab"), asset("app-release.apk")))
        assertEquals("app-release.apk", picked?.name)
        assertNull(pickApkAsset(listOf(asset("release.aab"), asset("notes.txt"))))
        assertNull(pickApkAsset(emptyList()))
    }
}
