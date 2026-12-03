package com.click.browser.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecureDnsProvidersTest {

    @Test
    fun unknownProvidersNormalizeToOff() {
        assertEquals(SecureDnsProviders.OFF, SecureDnsProviders.normalize(null))
        assertEquals(SecureDnsProviders.OFF, SecureDnsProviders.normalize("bogus"))
        assertEquals(SecureDnsProviders.CLOUDFLARE, SecureDnsProviders.normalize(" Cloudflare "))
        assertEquals(SecureDnsProviders.GOOGLE, SecureDnsProviders.normalize("GOOGLE"))
    }

    @Test
    fun builtInProvidersResolveToTheirDohEndpoints() {
        assertEquals(
            "https://cloudflare-dns.com/dns-query",
            SecureDnsProviders.resolverUri(SecureDnsState(SecureDnsProviders.CLOUDFLARE))
        )
        assertEquals(
            "https://dns.google/dns-query",
            SecureDnsProviders.resolverUri(SecureDnsState(SecureDnsProviders.GOOGLE))
        )
        assertEquals(
            "https://dns.nextdns.io/dns-query",
            SecureDnsProviders.resolverUri(SecureDnsState(SecureDnsProviders.NEXTDNS))
        )
        assertNull(SecureDnsProviders.resolverUri(SecureDnsState(SecureDnsProviders.OFF)))
    }

    @Test
    fun customResolverMustBeAUsableHttpsEndpoint() {
        assertEquals(
            "https://dns.example.com/dns-query",
            SecureDnsProviders.resolverUri(
                SecureDnsState(SecureDnsProviders.CUSTOM, "  https://dns.example.com/dns-query ")
            )
        )
        // Plain http, a bare host, an empty value and a host without a dot
        // are all unusable — Secure DNS stays off rather than breaking
        // name resolution.
        assertNull(
            SecureDnsProviders.resolverUri(
                SecureDnsState(SecureDnsProviders.CUSTOM, "http://dns.example.com/dns-query")
            )
        )
        assertNull(
            SecureDnsProviders.resolverUri(
                SecureDnsState(SecureDnsProviders.CUSTOM, "dns.example.com")
            )
        )
        assertNull(SecureDnsProviders.resolverUri(SecureDnsState(SecureDnsProviders.CUSTOM, "")))
        assertNull(
            SecureDnsProviders.resolverUri(
                SecureDnsState(SecureDnsProviders.CUSTOM, "https://localhost/dns-query")
            )
        )
    }

    @Test
    fun trrModeIsFirstOnlyWhenAResolverIsConfigured() {
        assertEquals(2, SecureDnsProviders.trrMode(SecureDnsState(SecureDnsProviders.GOOGLE)))
        assertEquals(0, SecureDnsProviders.trrMode(SecureDnsState(SecureDnsProviders.OFF)))
        assertEquals(
            0,
            SecureDnsProviders.trrMode(SecureDnsState(SecureDnsProviders.CUSTOM, "not a url"))
        )
    }

    @Test
    fun usableResolverUriValidation() {
        assertTrue(SecureDnsProviders.isUsableResolverUri("https://dns.google/dns-query"))
        assertTrue(SecureDnsProviders.isUsableResolverUri("https://dns.example.com:8443/dns-query"))
        assertFalse(SecureDnsProviders.isUsableResolverUri("https://exa mple.com/dns-query"))
        assertFalse(SecureDnsProviders.isUsableResolverUri("https:///dns-query"))
    }

    @Test
    fun ipv6LiteralResolverIsUsable() {
        // An IPv6 literal has no dot in its host; the hostname dot rule
        // must not reject it (Kilo suggestion on PR #282).
        assertTrue(
            SecureDnsProviders.isUsableResolverUri("https://[2001:4860:4860::8888]/dns-query")
        )
        assertEquals(
            "https://[2001:4860:4860::8888]/dns-query",
            SecureDnsProviders.resolverUri(
                SecureDnsState(
                    SecureDnsProviders.CUSTOM,
                    "https://[2001:4860:4860::8888]/dns-query"
                )
            )
        )
    }
}
