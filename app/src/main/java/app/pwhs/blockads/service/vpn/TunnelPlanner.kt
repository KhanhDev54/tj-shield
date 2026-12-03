package app.pwhs.blockads.service.vpn

import android.os.Build
import app.pwhs.blockads.BuildConfig
import app.pwhs.blockads.data.datastore.AppPreferences
import app.pwhs.blockads.data.entities.WireGuardConfig
import app.pwhs.blockads.utils.SubnetDecomposer
import timber.log.Timber

/** Pure computation of the tunnel shape; endpoint DNS resolution is injected so tests stay offline. */
object TunnelPlanner {

    private val APP_NAME = if (BuildConfig.IS_STORE) "ZephyrNG" else "BlockAds"
    private val SESSION_DIRECT = APP_NAME
    private val SESSION_WIREGUARD = "$APP_NAME WireGuard"
    private const val MTU_DIRECT = 1350
    private const val MTU_WIREGUARD = 1280
    private val LAN_EXCLUDES = listOf(
        Cidr("10.0.0.0", 8),
        Cidr("172.16.0.0", 12),
        Cidr("192.168.0.0", 16),
        Cidr("169.254.0.0", 16),
    )

    fun plan(
        input: TunnelPlanInput,
        resolveEndpoints: (WireGuardConfig) -> WireGuardConfig = { it },
    ): TunnelPlan {
        val isWireGuardMode = input.routingMode == AppPreferences.ROUTING_MODE_WIREGUARD
        var resolvedWgConfigJson = ""
        // WireGuard mode fails closed: a direct tunnel would send traffic the user expects
        // to go through WireGuard straight out of the device.
        val wgConfig: WireGuardConfig? = if (isWireGuardMode) {
            val json = requireNotNull(input.wgConfigJson) { "WireGuard mode has no saved config" }
            val resolved = try {
                resolveEndpoints(WireGuardConfig.fromJson(json))
            } catch (e: Exception) {
                Timber.e(e, "Failed to parse WireGuard config")
                throw IllegalArgumentException("WireGuard config is unusable", e)
            }
            resolvedWgConfigJson = resolved.toJson()
            resolved
        } else null

        val base = if (wgConfig != null) wireGuardPlan(wgConfig, input) else directPlan(input)
        return base.copy(
            disallowedApps = listOf(input.ownPackage) + input.whitelistedApps,
            // A non-bypassable tunnel refuses an app's explicit bind to an
            // underlying network, which is what breaks wireless Android Auto.
            allowBypass = wgConfig == null || input.allowAppBypass,
            resolvedWgConfigJson = resolvedWgConfigJson,
            fellBackToDirect = isWireGuardMode && wgConfig == null,
        )
    }

    private fun wireGuardPlan(config: WireGuardConfig, input: TunnelPlanInput): TunnelPlan {
        val addresses = config.interfaceConfig.address.map(::parseInterfaceAddress) + Cidr("100.64.100.2", 32)

        val excludes = if (input.excludeLan && input.sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            LAN_EXCLUDES.map { TunnelRoute(it, excluded = true) }
        } else emptyList()
        val routes = ipv4Routes(input.excludeLan) +
            TunnelRoute(Cidr("::", 0)) +
            excludes +
            TunnelRoute(Cidr("100.64.100.1", 32))

        return TunnelPlan(
            session = SESSION_WIREGUARD,
            mtu = MTU_WIREGUARD,
            addresses = addresses,
            routes = routes,
            dnsServers = listOf("100.64.100.1"),
            disallowedApps = emptyList(),
            allowBypass = false,
            resolvedWgConfigJson = "",
            isWireGuard = true,
            fellBackToDirect = false,
        )
    }

    private val IPV4 = Regex("""^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$""")
    private val IPV6 = Regex("""^[0-9A-Fa-f:.]+$""")

    /** Rejects a bad Address up front; the builder would only fail it at establish time and be retried. */
    internal fun parseInterfaceAddress(addr: String): Cidr {
        val parts = addr.trim().split("/")
        require(parts.size <= 2) { "Malformed interface address: $addr" }
        val ip = parts[0]
        val isV6 = ip.contains(":")
        require(if (isV6) IPV6.matches(ip) && ip.count { it == ':' } >= 2 else IPV4.matches(ip)) {
            "Malformed interface address: $addr"
        }
        val max = if (isV6) 128 else 32
        val prefix = parts.getOrNull(1)?.let {
            it.toIntOrNull()?.takeIf { p -> p in 0..max } ?: throw IllegalArgumentException("Malformed interface address: $addr")
        } ?: max
        return Cidr(ip, prefix)
    }

    private fun directPlan(input: TunnelPlanInput): TunnelPlan = TunnelPlan(
        session = SESSION_DIRECT,
        mtu = MTU_DIRECT,
        addresses = listOf(Cidr("100.64.100.2", 32), Cidr("fd00::2", 128)),
        routes = listOf(
            TunnelRoute(Cidr("100.64.100.1", 32)),
            TunnelRoute(Cidr("fd00::1", 128)),
        ) + ipv4Routes(input.excludeLan),
        dnsServers = listOf("100.64.100.1", "fd00::1"),
        disallowedApps = emptyList(),
        allowBypass = true,
        resolvedWgConfigJson = "",
        isWireGuard = false,
        fellBackToDirect = false,
    )

    private fun ipv4Routes(excludeLan: Boolean): List<TunnelRoute> =
        if (excludeLan) {
            SubnetDecomposer.lanBypassRoutes.map { TunnelRoute(Cidr(it.ipString, it.prefix)) }
        } else {
            listOf(TunnelRoute(Cidr("0.0.0.0", 0)))
        }
}
