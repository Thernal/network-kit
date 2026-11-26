package io.thernal.networkkit.network.api.data.client

import io.ktor.http.ContentType

/** [name] is the form field the file is sent under, not the file's name; several parts may share one. */
class FilePart(
    val name: String,
    val fileName: String,
    val contentType: ContentType,
    val bytes: ByteArray,
)
