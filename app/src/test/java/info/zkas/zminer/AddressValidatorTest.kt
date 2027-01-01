package info.zkas.zminer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressValidatorTest {
    private val zkas = "zkas:qqqqzqsrqszsvpcgpy9qkrqdpc83qygjzv2p29shrqv35xcur50p756e85a0k"
    private val zkasScript =
        "zkas:py82h42m9qjff0knpcmllzq3c7qhurje5auh4tq2ceagf69wjpf23djwwmqr26zhsua8rrglrwdltsh"
    private val feeAddress =
        "zkas:p92lqwlnwc3ney0g29h04822frvcs2nx66c0kpmlqznfxyn8g22pn2x8pgxnxcnkpcnvdwqkj609497"
    private val moneroStd =
        "48edfHu7V9Z84YzzMa6fUueoELZ9ZRXq9VetWzYGzKt52XU5xvqgzYnDK9URnRoJMk1j8nLwEVsaSWJ4fhdUyZijBGUicoD"
    private val moneroSub =
        "888tNkZrPN6JsEgekjMnABU4TBzc2Dt29EPAvkRxbANsAnjyPbb3iQ1YBRk1UXcdRsiKc9dhwMVgN5S9cQUiyoogDavup3H"

    @Test
    fun acceptsZkasAndMoneroPayoutAddresses() {
        assertEquals(AddressValidator.Kind.ZKAS, AddressValidator.validate(zkas)?.kind)
        assertEquals(AddressValidator.Kind.ZKAS, AddressValidator.validate(zkasScript)?.kind)
        assertEquals(AddressValidator.Kind.ZKAS, AddressValidator.validate(feeAddress)?.kind)
        assertEquals(AddressValidator.Kind.MONERO, AddressValidator.validate(moneroStd)?.kind)
        assertEquals(AddressValidator.Kind.MONERO, AddressValidator.validate(moneroSub)?.kind)
        assertTrue(moneroStd.startsWith("4"))
        assertTrue(moneroSub.startsWith("8"))
    }

    @Test
    fun rejectsBadChecksumsAndWrongFormats() {
        assertNull(AddressValidator.validate(""))
        assertNull(AddressValidator.validate("zkas:qqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqqhqrxplya"))
        assertNull(AddressValidator.validate(zkas.dropLast(1) + "q"))
        assertNull(AddressValidator.validate(moneroStd.dropLast(1) + "A"))
        assertNull(AddressValidator.validate("kaspa:qqqqzqsrqszsvpcgpy9qkrqdpc83qygjzv2p29shrqv35xcur50p7"))
        assertNull(AddressValidator.validate("not-an-address"))
        assertFalse(AddressValidator.isValidPayoutAddress(FeeConfig.FEE_ADDRESS_PLACEHOLDER))
        assertFalse(AddressValidator.isValidPayoutAddress(feeAddress.dropLast(1) + "q"))
        assertFalse(AddressValidator.isValidPayoutAddress(zkasScript.dropLast(1) + "q"))
    }

    @Test
    fun feeAddressIsTheOwnerAddressAndPassesValidation() {
        assertEquals(feeAddress, FeeConfig.FEE_ADDRESS)
        assertTrue(FeeConfig.isConfigured())
        assertTrue(AddressValidator.isZkas(FeeConfig.FEE_ADDRESS))
    }

    @Test
    fun rigNameAndStratumUser() {
        assertTrue(AddressValidator.isValidRigName(""))
        assertTrue(AddressValidator.isValidRigName("phone_1"))
        assertFalse(AddressValidator.isValidRigName("bad name"))
        assertFalse(AddressValidator.isValidRigName("x".repeat(33)))
        assertEquals(zkas, AddressValidator.stratumUser(zkas, ""))
        assertEquals("$zkas.phone1", AddressValidator.stratumUser(zkas, "phone1"))
        assertNotNull(AddressValidator.validate("  $zkas  "))
    }
}
