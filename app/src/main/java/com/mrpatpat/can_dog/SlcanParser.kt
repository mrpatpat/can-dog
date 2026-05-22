package com.mrpatpat.can_dog

class SlcanParser(
    private val timestampMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val pending = StringBuilder()

    fun append(bytes: ByteArray): List<CanFrame> {
        val frames = mutableListOf<CanFrame>()
        bytes.forEach { byte ->
            val char = byte.toInt().toChar()
            if (char == '\r' || char == '\n') {
                flushLine()?.let(frames::add)
            } else {
                pending.append(char)
            }
        }
        return frames
    }

    fun parseLine(line: String): CanFrame? {
        if (line.isEmpty()) return null

        val command = line[0]
        val isExtended = command == 'T' || command == 'R'
        val isRemote = command == 'r' || command == 'R'
        val idLength = if (isExtended) 8 else 3
        val minimumLength = 1 + idLength + 1

        if (command !in charArrayOf('t', 'T', 'r', 'R')) return null
        if (line.length < minimumLength) return null

        val id = line.substring(1, 1 + idLength).toIntOrNull(16) ?: return null
        val dlc = line.substring(1 + idLength, minimumLength).toIntOrNull(16) ?: return null
        if (dlc !in 0..8) return null

        val dataText = line.substring(minimumLength)
        if (isRemote) {
            if (dataText.isNotEmpty()) return null
            return CanFrame(timestampMillis(), id, isExtended, isRemote = true, dlc, ByteArray(0), line)
        }

        if (dataText.length != dlc * 2) return null

        val data = ByteArray(dlc)
        for (index in 0 until dlc) {
            data[index] = dataText.substring(index * 2, index * 2 + 2).toIntOrNull(16)?.toByte()
                ?: return null
        }

        return CanFrame(timestampMillis(), id, isExtended, isRemote = false, dlc, data, line)
    }

    private fun flushLine(): CanFrame? {
        val line = pending.toString()
        pending.clear()
        return parseLine(line)
    }
}
