package app.pwhs.blockads.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameAdSdkDomainsTest {

    @Test
    fun `matches listed domains and their subdomains`() {
        assertTrue(GameAdSdkDomains.matches("applovin.com"))
        assertTrue(GameAdSdkDomains.matches("ms.applovin.com"))
        assertTrue(GameAdSdkDomains.matches("outcome-ssp.supersonicads.com"))
        assertTrue(GameAdSdkDomains.matches("auction.unityads.unity3d.com"))
    }

    @Test
    fun `ignores case and a trailing dot`() {
        assertTrue(GameAdSdkDomains.matches("D.AppLovin.com."))
    }

    @Test
    fun `leaves parents of narrow entries alone`() {
        assertFalse(GameAdSdkDomains.matches("unity3d.com"))
        assertFalse(GameAdSdkDomains.matches("cdp.cloud.unity3d.com"))
        assertFalse(GameAdSdkDomains.matches("graph.facebook.com"))
        assertFalse(GameAdSdkDomains.matches("doubleclick.net"))
    }

    @Test
    fun `does not match lookalike domains`() {
        assertFalse(GameAdSdkDomains.matches("notapplovin.com"))
        assertFalse(GameAdSdkDomains.matches("applovin.com.example"))
        assertFalse(GameAdSdkDomains.matches(""))
        assertFalse(GameAdSdkDomains.matches("com"))
    }

    @Test
    fun `entries are lowercase and unique`() {
        val all = GameAdSdkDomains.bySdk.values.flatten()
        assertTrue(all.all { it == it.lowercase() && it.contains('.') })
        assertTrue(all.size == all.toSet().size)
    }
}
