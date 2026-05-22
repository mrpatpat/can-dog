package com.mrpatpat.can_dog

data class CanFrame(
    val timestampMillis: Long,
    val id: Int,
    val isExtended: Boolean,
    val isRemote: Boolean,
    val dlc: Int,
    val data: ByteArray,
    val rawLine: String,
) {
    val idText: String
        get() = id.toString(16).uppercase().padStart(if (isExtended) 8 else 3, '0')

    val dataText: String
        get() = data.joinToString(" ") { it.toUByte().toString(16).uppercase().padStart(2, '0') }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as CanFrame

        if (timestampMillis != other.timestampMillis) return false
        if (id != other.id) return false
        if (isExtended != other.isExtended) return false
        if (isRemote != other.isRemote) return false
        if (dlc != other.dlc) return false
        if (!data.contentEquals(other.data)) return false
        if (rawLine != other.rawLine) return false

        return true
    }

    override fun hashCode(): Int {
        var result = timestampMillis.hashCode()
        result = 31 * result + id
        result = 31 * result + isExtended.hashCode()
        result = 31 * result + isRemote.hashCode()
        result = 31 * result + dlc
        result = 31 * result + data.contentHashCode()
        result = 31 * result + rawLine.hashCode()
        return result
    }
}
