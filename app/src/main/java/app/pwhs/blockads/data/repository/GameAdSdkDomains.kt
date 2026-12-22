package app.pwhs.blockads.data.repository

/**
 * Domains of the ad SDKs that mobile games use. In Game Mode they are blocked
 * for the chosen games even when no enabled filter list has them, and a
 * temporary unblock lets them through again so a rewarded ad can load.
 *
 * Every entry blocks the domain and its subdomains. Entries stay narrow where
 * the parent domain also serves things a game needs (Unity, Facebook login).
 */
object GameAdSdkDomains {

    /** SDK name to the domains it loads ads from. */
    val bySdk: Map<String, List<String>> = linkedMapOf(
        "Google AdMob" to listOf(
            "googleads.g.doubleclick.net",
            "pagead2.googlesyndication.com",
            "admob.com",
        ),
        "AppLovin" to listOf("applovin.com", "applvn.com"),
        "Unity Ads" to listOf(
            "unityads.unity3d.com",
            "iads.unity3d.com",
            "mediation.unity3d.com",
        ),
        "ironSource" to listOf("supersonicads.com", "ironsrc.mobi"),
        "Liftoff (Vungle)" to listOf("vungle.com", "liftoff.io"),
        "Chartboost" to listOf("chartboost.com"),
        "Digital Turbine (AdColony, Fyber)" to listOf(
            "adcolony.com",
            "fyber.com",
            "inner-active.mobi",
        ),
        "Mintegral" to listOf(
            "mintegral.com",
            "mintegral.net",
            "rayjump.com",
            "mtgglobals.com",
        ),
        "Pangle" to listOf(
            "pangle.io",
            "pangolin-sdk-toutiao.com",
            "pglstatp-toutiao.com",
        ),
        "Meta Audience Network" to listOf("an.facebook.com"),
        "InMobi" to listOf("ads.inmobi.com", "appgw.inmobi.com"),
        "Tapjoy" to listOf("tapjoy.com", "tapjoyads.com"),
        "Others" to listOf(
            "smaato.net",
            "startappservice.com",
            "presage.io",
            "ogury.io",
            "hyprmx.com",
            "bidmachine.io",
            "mobilefuse.com",
            "yandexadexchange.net",
        ),
    )

    private val domains: Set<String> = bySdk.values.flatten().toHashSet()

    /** True when [domain] or one of its parents is a game ad SDK domain. */
    fun matches(domain: String): Boolean {
        var d = domain.trim().trimEnd('.').lowercase()
        while (d.isNotEmpty()) {
            if (d in domains) return true
            val dot = d.indexOf('.')
            if (dot < 0) return false
            d = d.substring(dot + 1)
        }
        return false
    }
}
