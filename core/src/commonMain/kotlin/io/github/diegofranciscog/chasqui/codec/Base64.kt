package io.github.diegofranciscog.chasqui.codec

import kotlin.io.encoding.Base64

private val UrlBase64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

internal fun ByteArray.toBase64Url(): String = UrlBase64.encode(this)

/** Lanza [IllegalArgumentException] si el texto no es base64url. */
internal fun String.fromBase64Url(): ByteArray = UrlBase64.decode(this)
