package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.LiveGiftCatalog
import com.example.data.model.LiveStream
import com.example.data.model.VideoPost
import com.example.media.CloudAudioRepository
import com.example.media.FaceFilterCategory
import com.example.media.FaceFilterPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudAudioAndLiveFeaturesTest {

    @Test
    fun `cloud audio search json and metadata mp3 parser extract direct streams`() {
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "free_chill_beat_2026",
                    "title": "Sunset Chill Beat",
                    "creator": "Open Commons Audio",
                    "downloads": 1250
                  },
                  {
                    "identifier": "",
                    "title": "Missing ID"
                  }
                ]
              }
            }
        """.trimIndent()
        val parsedItems = CloudAudioRepository.parseArchiveSearchJson(searchJson)
        assertEquals(1, parsedItems.size)
        assertEquals("free_chill_beat_2026", parsedItems[0].identifier)
        assertEquals("Sunset Chill Beat", parsedItems[0].title)
        assertEquals("Open Commons Audio", parsedItems[0].creator)
        assertEquals(1250L, parsedItems[0].downloads)

        val metadataJson = """
            {
              "files": [
                { "name": "track_cover.png", "format": "PNG", "length": "", "size": "1024" },
                { "name": "sunset_chill_64kb.mp3", "format": "64Kbps MP3", "length": "01:45", "size": "840000" },
                { "name": "sunset_chill_vbr.mp3", "format": "VBR MP3", "length": "124.4", "size": "1650000" }
              ]
            }
        """.trimIndent()
        val resolved = CloudAudioRepository.parseArchiveBestMp3("free_chill_beat_2026", metadataJson)
        assertEquals(
            "https://archive.org/download/free_chill_beat_2026/sunset_chill_64kb.mp3",
            resolved?.downloadUrl
        )
        assertEquals("sunset_chill_64kb.mp3", resolved?.fileName)
        assertEquals(105L, resolved?.durationSec)
        assertEquals(105L, CloudAudioRepository.parseDurationSeconds("01:45"))
        assertEquals(3665L, CloudAudioRepository.parseDurationSeconds("01:01:05"))
    }

    @Test
    fun `face filter presets cover beauty and funny categories with bilingual labels`() {
        val beauty = FaceFilterPreset.entries.filter { it.category == FaceFilterCategory.BEAUTY }
        val funny = FaceFilterPreset.entries.filter { it.category == FaceFilterCategory.FUNNY }
        assertTrue(beauty.size >= 4)
        assertTrue(funny.size >= 6)
        FaceFilterPreset.entries.forEach { preset ->
            assertTrue(preset.localizedLabel(isArabic = true).isNotBlank())
            assertTrue(preset.localizedLabel(isArabic = false).isNotBlank())
            assertTrue(preset.badgeEmoji.isNotBlank())
        }
    }

    @Test
    fun `live gift catalog matches atomic firestore rule allowed prices and live models`() {
        val expectedAllowedPoints = setOf(5L, 10L, 25L, 50L, 100L, 250L, 500L)
        assertEquals(expectedAllowedPoints, LiveGiftCatalog.items.map { it.pointsCost }.toSet())
        LiveGiftCatalog.items.forEach { item ->
            assertTrue(item.localizedName(isArabic = true).isNotBlank())
            assertTrue(item.localizedName(isArabic = false).isNotBlank())
            assertTrue(item.emoji.isNotBlank())
        }

        val defaultPost = VideoPost(id = "v1")
        assertFalse(defaultPost.isLiveReplay)
        val replayPost = VideoPost(id = "v2", isLiveReplay = true)
        assertTrue(replayPost.isLiveReplay)

        val stream = LiveStream(id = "s1", giftsCount = 3L, giftsPointsTotal = 175L)
        assertEquals(3L, stream.giftsCount)
        assertEquals(175L, stream.giftsPointsTotal)
    }

    @Test
    fun `arabic and english new live gift filter and cloud audio strings exist`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val arRes = base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag("ar")) }
        ).resources
        val enRes = base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag("en")) }
        ).resources

        assertTrue(arRes.getString(R.string.audio_cloud_free_badge).contains("100%"))
        assertTrue(enRes.getString(R.string.audio_cloud_free_badge).contains("100%"))
        assertEquals("فلاتر الوجه", arRes.getString(R.string.filters_title))
        assertEquals("Face Filters", enRes.getString(R.string.filters_title))
        assertEquals("إرسال هدية للمذيع", arRes.getString(R.string.live_gift_sheet_title))
        assertEquals("Send Live Gift", enRes.getString(R.string.live_gift_sheet_title))
        assertEquals("بث محفوظ", arRes.getString(R.string.live_replay_badge))
        assertEquals("LIVE Replay", enRes.getString(R.string.live_replay_badge))
    }
}
