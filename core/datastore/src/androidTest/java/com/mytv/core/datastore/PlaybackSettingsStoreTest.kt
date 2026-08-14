package com.mytv.core.datastore

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaybackSettingsStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun restoreDefaults() {
        PlaybackSettingsStore(context).save(PlaybackSettings())
    }

    @Test
    fun saveAndReloadPlaybackSettings() {
        val expected = PlaybackSettings(
            defaultSubtitle = "简体中文",
            subtitleEncoding = "GB18030",
            hardwareDecode = false,
            autoNext = false,
            rememberPosition = false,
        )

        PlaybackSettingsStore(context).save(expected)

        assertEquals(expected, PlaybackSettingsStore(context).load())
    }
}
