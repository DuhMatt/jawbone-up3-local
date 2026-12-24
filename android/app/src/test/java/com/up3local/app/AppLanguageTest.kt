package com.up3local.app

import com.up3local.app.data.AppLanguage
import com.up3local.app.data.resolveLocale
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test
    fun parsesSavedTagsAndDefaultsToSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("system"))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ZH, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("unknown"))
    }

    @Test
    fun resolvesSystemLanguageAndHonorsOverrides() {
        val cases = mapOf(
            Locale.SIMPLIFIED_CHINESE to Locale.SIMPLIFIED_CHINESE,
            Locale.TRADITIONAL_CHINESE to Locale.SIMPLIFIED_CHINESE,
            Locale.US to Locale.ENGLISH,
            Locale.JAPAN to Locale.ENGLISH,
        )
        for ((system, expected) in cases) {
            assertEquals(expected, resolveLocale(AppLanguage.SYSTEM, system))
            assertEquals(Locale.ENGLISH, resolveLocale(AppLanguage.EN, system))
            assertEquals(Locale.SIMPLIFIED_CHINESE, resolveLocale(AppLanguage.ZH, system))
        }
    }
}
