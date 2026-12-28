package com.cueglasses.app.routing

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteSelectorTest {
    @Test
    fun routesToLocalWhenOnHomeWifi() {
        val decision = RouteSelector.choose(
            autoRouteLocal = true,
            homeSsid = "TillmanHome",
            currentSsid = "\"TillmanHome\"",
            localUrl = "http://192.168.1.20:8787",
            cloudUrl = "https://cue-glasses.vercel.app",
            localReachable = true,
        )
        assertEquals(RouteTarget.HOME_LOCAL, decision.target)
        assertEquals("Home Local", decision.label)
    }

    @Test
    fun fallsBackToCloudWhenLocalUnreachable() {
        val decision = RouteSelector.choose(
            autoRouteLocal = true,
            homeSsid = "TillmanHome",
            currentSsid = "TillmanHome",
            localUrl = "http://192.168.1.20:8787",
            cloudUrl = "https://cue-glasses.vercel.app",
            localReachable = false,
        )
        assertEquals(RouteTarget.CLOUD_RELAY, decision.target)
        assertEquals("https://cue-glasses.vercel.app", decision.baseUrl)
    }

    @Test
    fun usesCloudWhenAway() {
        val decision = RouteSelector.choose(
            autoRouteLocal = true,
            homeSsid = "TillmanHome",
            currentSsid = "CoffeeShop",
            localUrl = "http://192.168.1.20:8787",
            cloudUrl = "https://cue-glasses.vercel.app",
            localReachable = null,
        )
        assertEquals(RouteTarget.CLOUD_RELAY, decision.target)
    }

    @Test
    fun usesCloudWhenAutoRouteDisabled() {
        val decision = RouteSelector.choose(
            autoRouteLocal = false,
            homeSsid = "TillmanHome",
            currentSsid = "TillmanHome",
            localUrl = "http://192.168.1.20:8787",
            cloudUrl = "https://cue-glasses.vercel.app",
            localReachable = true,
        )
        assertEquals(RouteTarget.CLOUD_RELAY, decision.target)
    }
}
