package io.github.diegofranciscog.chasqui.card

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Segundos desde 1970. El estándar los define como número JSON y hay emisores que mandan decimales. */
internal typealias EpochSeconds = @Serializable(EpochSecondsSerializer::class) Long

internal object EpochSecondsSerializer : KSerializer<Long> {
    override val descriptor = PrimitiveSerialDescriptor("EpochSeconds", PrimitiveKind.DOUBLE)

    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeLong(value)

    override fun deserialize(decoder: Decoder): Long = decoder.decodeDouble().toLong()
}
