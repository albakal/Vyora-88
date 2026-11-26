package com.example

import com.example.data.model.AdminSettings
import com.example.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AccountLifecycleAndVerificationTest {

    private fun loadStringsMap(pathCandidates: List<String>): Map<String, String> {
        val file = pathCandidates.map(::File).firstOrNull { it.exists() }
            ?: error("Could not locate strings.xml in $pathCandidates (cwd=${File(".").absolutePath})")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = HashMap<String, String>(nodes.length)
        for (i in 0 until nodes.length) {
            val item = nodes.item(i)
            val nameAttr = item.attributes?.getNamedItem("name")?.nodeValue ?: continue
            map[nameAttr] = item.textContent ?: ""
        }
        return map
    }

    @Test
    fun `user profile visibility respects banned deactivated and pending deletion states`() {
        val activeUser = UserProfile(
            id = "u1",
            userId = "u1",
            username = "active_creator",
            accountStatus = UserProfile.STATUS_ACTIVE,
            isBanned = false
        )
        assertFalse(activeUser.isHiddenFromPlatform())

        val deactivatedUser = activeUser.copy(accountStatus = UserProfile.STATUS_DEACTIVATED)
        assertTrue(deactivatedUser.isHiddenFromPlatform())

        val pendingDeletionUser = activeUser.copy(accountStatus = UserProfile.STATUS_PENDING_DELETION)
        assertTrue(pendingDeletionUser.isHiddenFromPlatform())

        val bannedUser = activeUser.copy(isBanned = true)
        assertTrue(bannedUser.isHiddenFromPlatform())

        assertEquals(7L * 24L * 60L * 60L * 1000L, UserProfile.DELETION_GRACE_PERIOD_MS)
    }

    @Test
    fun `admin settings verification fee defaults to 500 points and converts to egp`() {
        val defaults = AdminSettings()
        assertEquals(500L, defaults.verificationFeePoints)
        assertEquals(250.0, defaults.egpForPoints(defaults.verificationFeePoints), 0.01)

        val custom = AdminSettings(
            pointValueUsd = 0.02,
            usdToEgpRate = 50.0,
            verificationFeePoints = 1000L
        )
        assertEquals(1000L, custom.verificationFeePoints)
        assertEquals(1000.0, custom.egpForPoints(custom.verificationFeePoints), 0.01)
    }

    @Test
    fun `wallet route preserves topUp and verify query flags`() {
        assertEquals("wallet?topUp=false&verify=false", VyoraRoutes.wallet())
        assertEquals("wallet?topUp=true&verify=false", VyoraRoutes.wallet(topUp = true))
        assertEquals("wallet?topUp=false&verify=true", VyoraRoutes.wallet(verify = true))
        assertEquals("wallet?topUp=true&verify=true", VyoraRoutes.wallet(topUp = true, verify = true))
    }

    @Test
    fun `account management and verification localized strings exist in english and arabic`() {
        val en = loadStringsMap(listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml"))
        assertEquals("Account", en["settings_account_btn"])
        assertTrue(en["account_verify_option"].orEmpty().contains("Verify"))
        assertTrue(en["account_deactivate_option"].orEmpty().contains("Deactivate"))
        assertTrue(en["account_delete_option"].orEmpty().contains("Delete"))
        assertTrue(en["account_delete_7day_message"].orEmpty().contains("7 days"))
        assertTrue(en["wallet_verify_pay_btn"].orEmpty().contains("Verify"))
        assertTrue(en["admin_verification_fee_label"].orEmpty().isNotBlank())

        val ar = loadStringsMap(listOf("src/main/res/values-ar/strings.xml", "app/src/main/res/values-ar/strings.xml"))
        assertEquals("الحساب", ar["settings_account_btn"])
        assertTrue(ar["account_verify_option"].orEmpty().contains("توثيق"))
        assertTrue(ar["account_deactivate_option"].orEmpty().contains("تعطيل"))
        assertTrue(ar["account_delete_option"].orEmpty().contains("حذف"))
        assertTrue(ar["account_delete_7day_message"].orEmpty().contains("7 أيام"))
        assertTrue(ar["wallet_verify_pay_btn"].orEmpty().contains("توثيق"))
        assertTrue(ar["admin_verification_fee_label"].orEmpty().contains("توثيق"))
    }
}
