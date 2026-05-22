package com.mrpatpat.can_dog

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlcanParserTest {
    @Test
    fun parsesStandardDataFrame() {
        val frame = SlcanParser { 1234L }.parseLine("t123411223344")

        requireNotNull(frame)
        assertEquals(1234L, frame.timestampMillis)
        assertEquals(0x123, frame.id)
        assertFalse(frame.isExtended)
        assertFalse(frame.isRemote)
        assertEquals(4, frame.dlc)
        assertArrayEquals(byteArrayOf(0x11, 0x22, 0x33, 0x44), frame.data)
    }

    @Test
    fun parsesExtendedDataFrame() {
        val frame = SlcanParser { 1L }.parseLine("T18DAF1103010203")

        requireNotNull(frame)
        assertEquals(0x18DAF110, frame.id)
        assertTrue(frame.isExtended)
        assertFalse(frame.isRemote)
        assertEquals(3, frame.dlc)
        assertArrayEquals(byteArrayOf(0x01, 0x02, 0x03), frame.data)
    }

    @Test
    fun parsesRemoteFrames() {
        val standard = SlcanParser { 1L }.parseLine("r3212")
        val extended = SlcanParser { 1L }.parseLine("R18DAF1108")

        requireNotNull(standard)
        requireNotNull(extended)
        assertTrue(standard.isRemote)
        assertTrue(extended.isRemote)
        assertEquals(2, standard.dlc)
        assertEquals(8, extended.dlc)
        assertEquals(0, standard.data.size)
        assertEquals(0, extended.data.size)
    }

    @Test
    fun rejectsMalformedFrames() {
        val parser = SlcanParser { 1L }

        assertNull(parser.parseLine(""))
        assertNull(parser.parseLine("z1230"))
        assertNull(parser.parseLine("t12"))
        assertNull(parser.parseLine("t1239"))
        assertNull(parser.parseLine("t123211"))
        assertNull(parser.parseLine("r123111"))
        assertNull(parser.parseLine("T18DAF11Z0"))
    }

    @Test
    fun parsesFragmentedCrDelimitedInput() {
        val parser = SlcanParser { 42L }

        assertEquals(0, parser.append("t1232".toByteArray()).size)
        val frames = parser.append("AABB\rt4560\r".toByteArray())

        assertEquals(2, frames.size)
        assertEquals(0x123, frames[0].id)
        assertArrayEquals(byteArrayOf(0xAA.toByte(), 0xBB.toByte()), frames[0].data)
        assertEquals(0x456, frames[1].id)
        assertEquals(0, frames[1].dlc)
    }
}
