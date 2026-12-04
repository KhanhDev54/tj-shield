package app.pwhs.blockads.service

import android.content.Context
import app.pwhs.blockads.utils.LibsuRootShell
import app.pwhs.blockads.utils.RootShell
import timber.log.Timber

/**
 * Manages iptables rules for Root/Proxy mode.
 * Redirects all outbound DNS traffic (port 53 UDP/TCP) to the local
 * Go engine at 127.0.0.1:15353, excluding this app's own UID to prevent
 * infinite redirect loops.
 *
 * Uses a custom chain (BLOCKADS_DNS) for clean setup/teardown.
 *
 * Architecture:
 * - nat table:    REDIRECT port 53 → 15353 (DNS interception)
 * - filter table: DROP port 853 (block DoT to force plain DNS)
 * - settings:     Disable Android Private DNS (forces port 53 fallback)
 */
object IptablesManager {

    private const val CHAIN = "BLOCKADS_DNS"
    private const val CHAIN_FILTER = "BLOCKADS_DOT"
    private const val CHAIN_V6_REJECT = "BLOCKADS_DNS6"
    private const val LOCAL_DNS_PORT = 15353
    private const val PRIVATE_DNS_STATE_FILE = "private_dns_mode_before_root"
    private val PRIVATE_DNS_MODES = setOf("off", "opportunistic", "hostname")

    /** Where the user's Private DNS mode is kept while root mode has it switched off. */
    @Volatile
    private var stateDir: java.io.File? = null

    /** Lets teardown restore the user's Private DNS mode even in a process that never ran setup. */
    fun attach(context: Context) {
        stateDir = context.applicationContext.filesDir
    }

    @Volatile
    internal var shell: RootShell = LibsuRootShell

    /**
     * Ensure the cached libsu main shell actually has root.
     *
     * libsu creates the main shell once and caches it for the process
     * lifetime. If the first shell was created while the su daemon wasn't
     * ready yet (typical right after boot), a non-root `sh` gets cached and
     * every subsequent command silently runs without root — retries can
     * never succeed. Closing the poisoned shell forces libsu to build a
     * fresh one that attempts `su` again.
     */
    fun ensureRootShell(): Boolean {
        val cached = shell.cachedShell()
        if (cached != null && cached.isRoot) return true

        if (cached != null) {
            try {
                cached.close()
            } catch (e: Exception) {
                Timber.w(e, "Failed to close non-root shell")
            }
        }

        val fresh = shell.mainShell()
        Timber.d("Recreated libsu main shell, isRoot=${fresh.isRoot}")
        return fresh.isRoot
    }

    /**
     * Actively request root access. This will trigger the Magisk/KernelSU
     * permission prompt if it hasn't been granted yet.
     */
    fun isRootAvailable(): Boolean {
        // Explicitly trigger 'su' so Magisk/KernelSU shows the permission prompt
        val result = shell.exec("su -c id")
        return result.isSuccess && result.out.any { it.contains("uid=0") }
    }

    /**
     * Apply iptables rules to redirect DNS traffic.
     *
     * @param context App context (used to get UID)
     * @param blockDoT If true, blocks DoT (port 853) to force DNS fallback to port 53
     * @param whitelistUids UIDs of whitelisted apps whose DNS must bypass the
     *        redirect entirely — the Root-mode equivalent of VPN mode's
     *        addDisallowedApplication (#150)
     * @return true if at least IPv4 rules succeeded
     */
    fun setupRules(
        context: Context,
        blockDoT: Boolean = true,
        whitelistUids: Collection<Int> = emptyList()
    ): Boolean {
        attach(context)
        val uid = context.applicationInfo.uid
        Timber.d("Setting up iptables rules for UID=$uid, blockDoT=$blockDoT, whitelistUids=$whitelistUids")

        // Always teardown first (idempotent). It also restores a Private DNS mode left
        // saved by a session that never tore down, so the value read next is the user's.
        teardownRules()
        savePrivateDnsMode(shell.exec("settings get global private_dns_mode").out.firstOrNull()?.trim())

        // ══════════════════════════════════════════════════════════════
        // Step 0: Disable Android Private DNS so system uses port 53
        // This is CRITICAL — without this, Android 9+ uses DoT (853)
        // and our port 53 redirect never sees traffic.
        // ══════════════════════════════════════════════════════════════
        shell.exec("settings put global private_dns_mode off")
        Timber.d("Disabled Android Private DNS (forced plain DNS mode)")

        // ══════════════════════════════════════════════════════════════
        // Step 1: nat table — REDIRECT port 53 → local engine
        //
        // NOTE: We run each iptables command individually so that a single
        // failure (e.g. chain already exists) doesn't abort the entire setup.
        // ══════════════════════════════════════════════════════════════
        val ipv4Commands = buildIpv4Commands(uid, blockDoT, whitelistUids)

        var ipv4Success = true
        for (cmd in ipv4Commands) {
            val result = shell.exec(cmd)
            if (!result.isSuccess) {
                Timber.e("IPv4 iptables cmd FAILED: [$cmd] err=${result.err} out=${result.out}")
                ipv4Success = false
                // Don't break — continue applying remaining rules so partial state is maximised
            }
        }

        if (ipv4Success) {
            Timber.d("IPv4 iptables setup SUCCESS")
        } else {
            Timber.e("IPv4 iptables setup had failures (see individual logs above)")
        }

        // ══════════════════════════════════════════════════════════════
        // IPv6 — try independently, many Android kernels lack ip6tables nat
        // ══════════════════════════════════════════════════════════════
        val ipv6Commands = buildIpv6Commands(uid, blockDoT, whitelistUids)

        var ipv6RedirectOk = true
        for (cmd in ipv6Commands) {
            val result = shell.exec(cmd)
            if (!result.isSuccess) {
                Timber.w("IPv6 ip6tables cmd FAILED: [$cmd] err=${result.err}")
                if (" -t nat " in cmd) ipv6RedirectOk = false
            }
        }

        // Without the IPv6 redirect, DNS over IPv6 would skip the filter entirely. Reject it
        // instead so resolvers fall back to IPv4, which is redirected.
        var ipv6Covered = ipv6RedirectOk
        if (!ipv6RedirectOk) {
            ipv6Covered = buildIpv6DnsRejectCommands(uid, whitelistUids).all { cmd ->
                shell.exec(cmd).isSuccess.also { ok ->
                    if (!ok) Timber.e("IPv6 DNS reject cmd FAILED: [$cmd]")
                }
            }
            if (ipv6Covered) {
                Timber.w("ip6tables nat unavailable; IPv6 DNS is rejected so lookups fall back to IPv4")
            } else {
                Timber.e("IPv6 DNS can be neither redirected nor blocked; refusing to start")
            }
        }

        // Verify rules are actually in place
        val verified = isActive()
        if (verified) {
            Timber.d("iptables rules verified active")
        } else {
            Timber.e("iptables rules NOT active after setup — root may have been denied")
        }

        return ipv4Success && ipv6Covered && verified
    }

    /**
     * Remove all BlockAds iptables rules and restore Private DNS.
     * Safe to call multiple times. Uses 2>/dev/null to suppress errors.
     */
    fun teardownRules(): Boolean {
        val savedMode = readSavedPrivateDnsMode()
        val commands = teardownCommands(restorePrivateDnsMode = savedMode)
        shell.exec(*commands.toTypedArray())
        if (savedMode != null) clearSavedPrivateDnsMode()
        Timber.d("iptables teardown done, Private DNS restored to ${savedMode ?: "(unchanged)"}")
        return true
    }

    private fun stateFile(): java.io.File? = stateDir?.let { java.io.File(it, PRIVATE_DNS_STATE_FILE) }

    private fun savePrivateDnsMode(current: String?) {
        // Android treats an unset mode as opportunistic.
        val mode = current?.takeIf { it in PRIVATE_DNS_MODES } ?: "opportunistic"
        runCatching { stateFile()?.writeText(mode) }
            .onFailure { Timber.w(it, "Could not save the Private DNS mode") }
    }

    private fun readSavedPrivateDnsMode(): String? =
        runCatching { stateFile()?.takeIf { it.exists() }?.readText()?.trim() }
            .getOrNull()?.takeIf { it in PRIVATE_DNS_MODES }

    private fun clearSavedPrivateDnsMode() {
        runCatching { stateFile()?.delete() }
    }

    internal fun buildIpv6DnsRejectCommands(uid: Int, whitelistUids: Collection<Int>): List<String> = buildList {
        add("ip6tables -t filter -N $CHAIN_V6_REJECT 2>/dev/null || true")
        add("ip6tables -t filter -A $CHAIN_V6_REJECT -m owner --uid-owner $uid -j RETURN")
        for (wUid in whitelistUids) {
            add("ip6tables -t filter -A $CHAIN_V6_REJECT -m owner --uid-owner $wUid -j RETURN")
        }
        add("ip6tables -t filter -A $CHAIN_V6_REJECT -p udp --dport 53 -j REJECT")
        add("ip6tables -t filter -A $CHAIN_V6_REJECT -p tcp --dport 53 -j REJECT")
        add("ip6tables -t filter -A OUTPUT -j $CHAIN_V6_REJECT")
    }

    internal fun buildIpv4Commands(uid: Int, blockDoT: Boolean, whitelistUids: Collection<Int>): List<String> = buildList {
        // Create chain (may fail if leftover — that's OK)
        add("iptables -t nat -N $CHAIN 2>/dev/null || true")
        // Skip our own app's traffic (prevents infinite loop)
        add("iptables -t nat -A $CHAIN -m owner --uid-owner $uid -j RETURN")
        // Skip whitelisted apps — their DNS goes straight upstream
        for (wUid in whitelistUids) {
            add("iptables -t nat -A $CHAIN -m owner --uid-owner $wUid -j RETURN")
        }
        // Redirect UDP DNS → local engine
        add("iptables -t nat -A $CHAIN -p udp --dport 53 -j REDIRECT --to-ports $LOCAL_DNS_PORT")
        // Redirect TCP DNS → local engine
        add("iptables -t nat -A $CHAIN -p tcp --dport 53 -j REDIRECT --to-ports $LOCAL_DNS_PORT")
        // Hook into OUTPUT chain
        add("iptables -t nat -A OUTPUT -j $CHAIN")

        if (blockDoT) {
            // filter table — DROP port 853 (DoT)
            add("iptables -t filter -N $CHAIN_FILTER 2>/dev/null || true")
            add("iptables -t filter -A $CHAIN_FILTER -m owner --uid-owner $uid -j RETURN")
            for (wUid in whitelistUids) {
                add("iptables -t filter -A $CHAIN_FILTER -m owner --uid-owner $wUid -j RETURN")
            }
            add("iptables -t filter -A $CHAIN_FILTER -p tcp --dport 853 -j REJECT")
            add("iptables -t filter -A OUTPUT -j $CHAIN_FILTER")
        }
    }

    internal fun buildIpv6Commands(uid: Int, blockDoT: Boolean, whitelistUids: Collection<Int>): List<String> = buildList {
        add("ip6tables -t nat -N $CHAIN 2>/dev/null || true")
        add("ip6tables -t nat -A $CHAIN -m owner --uid-owner $uid -j RETURN")
        for (wUid in whitelistUids) {
            add("ip6tables -t nat -A $CHAIN -m owner --uid-owner $wUid -j RETURN")
        }
        add("ip6tables -t nat -A $CHAIN -p udp --dport 53 -j REDIRECT --to-ports $LOCAL_DNS_PORT")
        add("ip6tables -t nat -A $CHAIN -p tcp --dport 53 -j REDIRECT --to-ports $LOCAL_DNS_PORT")
        add("ip6tables -t nat -A OUTPUT -j $CHAIN")

        if (blockDoT) {
            add("ip6tables -t filter -N $CHAIN_FILTER 2>/dev/null || true")
            add("ip6tables -t filter -A $CHAIN_FILTER -m owner --uid-owner $uid -j RETURN")
            for (wUid in whitelistUids) {
                add("ip6tables -t filter -A $CHAIN_FILTER -m owner --uid-owner $wUid -j RETURN")
            }
            add("ip6tables -t filter -A $CHAIN_FILTER -p tcp --dport 853 -j REJECT")
            add("ip6tables -t filter -A OUTPUT -j $CHAIN_FILTER")
        }
    }

    /**
     * @param restorePrivateDnsMode the user's mode saved at setup; null leaves the setting
     *        alone rather than forcing a mode the user never chose.
     */
    internal fun teardownCommands(restorePrivateDnsMode: String? = null): List<String> = listOf(
        // IPv4 nat chain
        "iptables -t nat -D OUTPUT -j $CHAIN 2>/dev/null",
        "iptables -t nat -F $CHAIN 2>/dev/null",
        "iptables -t nat -X $CHAIN 2>/dev/null",
        // IPv4 filter chain (DoT blocking)
        "iptables -t filter -D OUTPUT -j $CHAIN_FILTER 2>/dev/null",
        "iptables -t filter -F $CHAIN_FILTER 2>/dev/null",
        "iptables -t filter -X $CHAIN_FILTER 2>/dev/null",
        // IPv6 nat chain
        "ip6tables -t nat -D OUTPUT -j $CHAIN 2>/dev/null",
        "ip6tables -t nat -F $CHAIN 2>/dev/null",
        "ip6tables -t nat -X $CHAIN 2>/dev/null",
        // IPv6 filter chain (DoT blocking)
        "ip6tables -t filter -D OUTPUT -j $CHAIN_FILTER 2>/dev/null",
        "ip6tables -t filter -F $CHAIN_FILTER 2>/dev/null",
        "ip6tables -t filter -X $CHAIN_FILTER 2>/dev/null",
        // IPv6 DNS reject chain (used when ip6tables nat is unavailable)
        "ip6tables -t filter -D OUTPUT -j $CHAIN_V6_REJECT 2>/dev/null",
        "ip6tables -t filter -F $CHAIN_V6_REJECT 2>/dev/null",
        "ip6tables -t filter -X $CHAIN_V6_REJECT 2>/dev/null",
    ) + listOfNotNull(
        // Put back the Private DNS mode the user had before root mode switched it off
        restorePrivateDnsMode?.let { "settings put global private_dns_mode $it" },
    )

    /**
     * Check if our iptables rules are currently active.
     */
    fun isActive(): Boolean {
        val result = shell.exec("iptables -t nat -L OUTPUT -n 2>/dev/null | grep $CHAIN")
        return result.out.any { it.contains(CHAIN) }
    }
}
