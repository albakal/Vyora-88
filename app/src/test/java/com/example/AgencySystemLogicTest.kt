package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.Agency
import com.example.data.model.AgencyCalculator
import com.example.data.model.AgencyMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AgencySystemLogicTest {

    @Test
    fun `invite code normalization and generation follow valid format`() {
        assertEquals("AG-4K9X2", AgencyCalculator.normalizeInviteCode("  ag-4k 9x2! "))
        val generated = AgencyCalculator.generateInviteCode()
        assertTrue(generated.startsWith("AG"))
        assertEquals(8, generated.length)
        assertTrue(generated.matches(Regex("^[A-Z0-9]{4,24}$")))
    }

    @Test
    fun `commission and usd calculations clamp rates and round accurately`() {
        assertEquals(15L, AgencyCalculator.calculateCommissionPoints(grossGiftPoints = 100L, commissionPercent = 15L))
        assertEquals(0L, AgencyCalculator.calculateCommissionPoints(grossGiftPoints = 0L, commissionPercent = 20L))
        // Clamped at max 50%
        assertEquals(50L, AgencyCalculator.calculateCommissionPoints(grossGiftPoints = 100L, commissionPercent = 90L))
        assertEquals(0.15, AgencyCalculator.calculateUsd(15L, 0.01), 0.0001)
    }

    @Test
    fun `monthly bonus evaluation enforces targets custom overrides and claim idempotency`() {
        val monthKey = "2026-11"
        val settings = AdminSettings(
            agencyBonusEnabled = true,
            agencyMinMonthlyHours = 10L,
            agencyMinActiveHosts = 2L,
            agencyMinMonthlyGiftPoints = 500L,
            agencyDefaultBonusPercent = 10L,
            agencyDefaultFlatBonusPoints = 200L,
            pointValueUsd = 0.01
        )
        val agency = Agency(
            id = "ag_test",
            name = "Star Live",
            status = Agency.STATUS_ACTIVE,
            monthKey = monthKey,
            monthLiveSeconds = 12L * 3600L,
            monthGiftPoints = 1000L,
            useCustomBonusRules = false
        )
        val members = listOf(
            AgencyMember(id = "h1", agencyId = "ag_test", hostUserId = "h1", status = AgencyMember.STATUS_ACTIVE, monthKey = monthKey, monthLiveSeconds = 6L * 3600L),
            AgencyMember(id = "h2", agencyId = "ag_test", hostUserId = "h2", status = AgencyMember.STATUS_ACTIVE, monthKey = monthKey, monthLiveSeconds = 6L * 3600L)
        )

        val eval = AgencyCalculator.evaluateMonthlyBonus(agency, members, settings, monthKey)
        assertTrue(eval.isEligible)
        assertFalse(eval.alreadyClaimed)
        // 10% of 1000 = 100 + 200 flat = 300 pts
        assertEquals(300L, eval.calculatedBonusPoints)
        assertEquals(3.0, eval.calculatedBonusUsd, 0.0001)

        // Custom rules override
        val customAgency = agency.copy(
            useCustomBonusRules = true,
            minActiveHosts = 3L,
            bonusPercent = 5L,
            flatBonusPoints = 500L
        )
        val customEval = AgencyCalculator.evaluateMonthlyBonus(customAgency, members, settings, monthKey)
        assertFalse(customEval.isEligible)
        assertTrue(customEval.activeHostsCount < customEval.requiredActiveHosts)
        assertTrue(customEval.hostsProgress < 1f)

        // Already claimed for monthKey prevents duplicate claim
        val claimedEval = AgencyCalculator.evaluateMonthlyBonus(
            agency.copy(lastBonusMonthKey = monthKey),
            members,
            settings,
            monthKey
        )
        assertTrue(claimedEval.alreadyClaimed)
        assertFalse(claimedEval.isEligible)
    }

    @Test
    fun `duration formatter produces clean hours and minutes`() {
        assertEquals("0ث", AgencyCalculator.formatDurationHoursMinutes(0L, isArabic = true))
        assertEquals("45د 0ث", AgencyCalculator.formatDurationHoursMinutes(45L * 60L, isArabic = true))
        assertEquals("2س 30د", AgencyCalculator.formatDurationHoursMinutes(2L * 3600L + 30L * 60L, isArabic = true))
        assertEquals("0s", AgencyCalculator.formatDurationHoursMinutes(0L, isArabic = false))
        assertEquals("45m 0s", AgencyCalculator.formatDurationHoursMinutes(45L * 60L, isArabic = false))
        assertEquals("2h 30m", AgencyCalculator.formatDurationHoursMinutes(2L * 3600L + 30L * 60L, isArabic = false))
    }

    @Test
    fun `english and arabic agency string resources are present and matched`() {
        fun loadNames(path: String): Set<String> {
            val file = listOf(File(path), File("app/$path")).first { it.exists() }
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            val names = mutableSetOf<String>()
            for (i in 0 until nodes.length) {
                val attr = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue
                if (!attr.isNullOrBlank()) names.add(attr)
            }
            return names
        }
        val en = loadNames("src/main/res/values/strings.xml")
        val ar = loadNames("src/main/res/values-ar/strings.xml")
        val requiredKeys = listOf(
            "mod_spec_agencies",
            "admin_agencies_tab",
            "settings_agencies_btn",
            "agency_dashboard_title",
            "agency_invite_code_label",
            "agency_payout_submit_btn",
            "agency_admin_create_title"
        )
        requiredKeys.forEach { key ->
            assertTrue("Missing EN key: $key", key in en)
            assertTrue("Missing AR key: $key", key in ar)
        }
    }
}
