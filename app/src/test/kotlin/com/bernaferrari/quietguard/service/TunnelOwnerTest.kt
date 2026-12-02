package com.bernaferrari.quietguard.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelOwnerTest {
    private class FakeFd(val id: Int) {
        var closed = false
    }

    private fun owner(closed: MutableList<Int>) =
        TunnelOwner<FakeFd> { fd ->
            assertFalse("fd ${fd.id} closed twice", fd.closed)
            fd.closed = true
            closed += fd.id
        }

    @Test
    fun initialEstablishFailureDoesNotCreateOrCloseRoute() {
        val closed = mutableListOf<Int>()
        val owner = owner(closed)

        val error =
            runCatching {
                    owner.replace { throw IllegalStateException("establish failed") }
                }
                .exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertNull(owner.current)
        assertTrue(closed.isEmpty())
    }

    @Test
    fun replacementKeepsOldOpenUntilNewEstablishedThenClosesItOnce() {
        val closed = mutableListOf<Int>()
        val owner = owner(closed)
        val first = owner.replace { FakeFd(1) }
        var oldOpenDuringEstablish = false

        val second =
            owner.replace {
                oldOpenDuringEstablish = !first.closed && owner.current === first
                FakeFd(2)
            }

        assertTrue(oldOpenDuringEstablish)
        assertSame(second, owner.current)
        assertTrue(first.closed)
        assertFalse(second.closed)
        assertEquals(listOf(1), closed)
    }

    @Test
    fun failedReplacementRetainsOldTunnelOpen() {
        val closed = mutableListOf<Int>()
        val owner = owner(closed)
        val first = owner.replace { FakeFd(1) }

        runCatching {
            owner.replace { throw IllegalStateException("new establish failed") }
        }

        assertSame(first, owner.current)
        assertFalse(first.closed)
        assertTrue(closed.isEmpty())
    }

    @Test
    fun activationFailureCanRetainEstablishedReplacementAsGuard() {
        val closed = mutableListOf<Int>()
        val owner = owner(closed)
        val first = owner.replace { FakeFd(1) }

        var replacement: FakeFd? = null
        runCatching {
            replacement = owner.replace { FakeFd(2) }
            throw IllegalStateException("activation failed")
        }

        assertSame(replacement, owner.current)
        assertTrue(first.closed)
        assertFalse(replacement!!.closed)
    }

    @Test
    fun releaseIsIdempotentAndClosesExactlyOnce() {
        val closed = mutableListOf<Int>()
        val owner = owner(closed)
        val fd = owner.replace { FakeFd(1) }

        owner.release()
        owner.release()

        assertNull(owner.current)
        assertTrue(fd.closed)
        assertEquals(listOf(1), closed)
    }
}
