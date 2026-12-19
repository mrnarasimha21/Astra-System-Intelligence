package com.astra.local.a12

import org.junit.Assert.*
import org.junit.Test

class RegistryTest {
    @Test fun onlySupportedZones() {
        assertEquals("example.com",registrationZone("docs.www.example.com"))
        assertEquals("domain.net",registrationZone("domain.net"))
        assertNull(registrationZone("example.co.in"))
        assertNull(registrationZone("a/b.com"))
    }
    @Test fun explicitRegistrationEvent() {
        val record="""{"ldhName":"EXAMPLE.COM","events":[{"eventAction":"last changed","eventDate":"2022-01-01T00:00:00Z"},{"eventAction":"registration","eventDate":"2000-01-01T00:00:00Z"}]}"""
        assertEquals(946684800000L,registrationDate(record,"example.com"))
        assertTrue(runCatching { registrationDate(record,"other.com") }.isFailure)
        assertNull(registrationDate(record.replace("registration","expiration"),"example.com"))
    }
}
