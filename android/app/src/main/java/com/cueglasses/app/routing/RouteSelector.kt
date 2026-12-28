package com.cueglasses.app.routing

enum class RouteTarget {
    HOME_LOCAL,
    CLOUD_RELAY,
}

data class RouteDecision(
    val target: RouteTarget,
    val baseUrl: String,
    val label: String,
    val reason: String,
)

object RouteSelector {
    fun normalizeSsid(raw: String?): String? {
        val value = raw?.trim()?.trim('"').orEmpty()
        if (value.isBlank() || value.equals("<unknown ssid>", ignoreCase = true)) return null
        return value
    }

    fun choose(
        autoRouteLocal: Boolean,
        homeSsid: String,
        currentSsid: String?,
        localUrl: String,
        cloudUrl: String,
        localReachable: Boolean?,
    ): RouteDecision {
        val cloud = cloudUrl.trim().trimEnd('/')
        val local = localUrl.trim().trimEnd('/')
        val home = homeSsid.trim().trim('"')
        val current = normalizeSsid(currentSsid)
        val onHomeWifi = home.isNotBlank() && current != null && current.equals(home, ignoreCase = true)

        if (autoRouteLocal && onHomeWifi && local.isNotBlank()) {
            if (localReachable == false) {
                return RouteDecision(
                    target = RouteTarget.CLOUD_RELAY,
                    baseUrl = cloud,
                    label = "Cloud Relay",
                    reason = "Home Wi-Fi matched, but the local mini-PC was unreachable. Fell back to Vercel.",
                )
            }
            return RouteDecision(
                target = RouteTarget.HOME_LOCAL,
                baseUrl = local,
                label = "Home Local",
                reason = "On home Wi-Fi; routing to the local mini-PC.",
            )
        }

        return RouteDecision(
            target = RouteTarget.CLOUD_RELAY,
            baseUrl = cloud,
            label = "Cloud Relay",
            reason = when {
                !autoRouteLocal -> "Auto-route is off; using the Vercel relay."
                home.isBlank() || local.isBlank() -> "Home local routing is not fully configured."
                current == null -> "Current Wi-Fi SSID is unavailable; using the Vercel relay."
                else -> "Away from home Wi-Fi; using the Vercel relay."
            },
        )
    }
}
