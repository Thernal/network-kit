package io.thernal.networkkit.network.impl.data.client

import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.thernal.networkkit.network.api.data.auth.AuthRoutes
import io.thernal.networkkit.network.api.data.auth.Tokens
import io.thernal.networkkit.network.api.data.client.FilePart
import io.thernal.networkkit.network.api.data.client.postMultipart
import io.thernal.networkkit.network.impl.data.auth.AuthInterceptor
import io.thernal.networkkit.network.impl.data.auth.SessionManagerImpl
import io.thernal.networkkit.network.testing.FakeTokenRefresher
import io.thernal.networkkit.network.testing.FakeTokenStore
import io.thernal.networkkit.network.testing.mockApiClient
import io.thernal.networkkit.network.testing.respondJson
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Serializable
private data class Draft(
    val id: String,
)

class MultipartUploadTest {
    @Test
    fun `files are posted as form data parts with the bearer token`() {
        runTest {
            var method: HttpMethod? = null
            var contentType: ContentType? = null
            var authorization: String? = null
            var appHeader: String? = null
            var sent = ""
            val session = SessionManagerImpl(
                store = FakeTokenStore(Tokens(accessToken = "access", refreshToken = "refresh")),
                refresher = FakeTokenRefresher(),
            )
            val client = mockApiClient(interceptors = setOf(AuthInterceptor(session, setOf(AuthRoutes())))) { request ->
                method = request.method
                contentType = request.body.contentType
                authorization = request.headers[HttpHeaders.Authorization]
                appHeader = request.headers["X-App"]
                sent = request.body.toByteArray().decodeToString()
                respondJson("""{"id": "d1"}""", HttpStatusCode.Created)
            }

            val draft: Draft = client.postMultipart(
                path = "/drafts",
                parts = listOf(
                    photo(fileName = "first.jpg", contentType = ContentType.Image.JPEG, content = "one"),
                    photo(fileName = "second.png", contentType = ContentType.Image.PNG, content = "two"),
                ),
            ) { header(key = "X-App", value = "sample") }

            assertEquals(expected = Draft(id = "d1"), actual = draft)
            assertEquals(expected = HttpMethod.Post, actual = method)
            assertTrue(contentType?.match(ContentType.MultiPart.FormData) == true)
            assertEquals(expected = "Bearer access", actual = authorization)
            assertEquals(expected = "sample", actual = appHeader)
            val boundary = assertNotNull(contentType?.parameter("boundary"))
            val parts = sent.split("--$boundary").drop(1).dropLast(1)
            assertEquals(expected = 2, actual = parts.size)
            assertPart(part = parts.first(), fileName = "first.jpg", contentType = "image/jpeg", content = "one")
            assertPart(part = parts.last(), fileName = "second.png", contentType = "image/png", content = "two")
        }
    }

    private fun photo(
        fileName: String,
        contentType: ContentType,
        content: String,
    ): FilePart {
        return FilePart(
            name = "photos",
            fileName = fileName,
            contentType = contentType,
            bytes = content.encodeToByteArray(),
        )
    }

    private fun assertPart(
        part: String,
        fileName: String,
        contentType: String,
        content: String,
    ) {
        val lines = part.trim().split("\r\n")
        val disposition = lines.single { it.startsWith(HttpHeaders.ContentDisposition) }
        assertEquals(
            expected = "${HttpHeaders.ContentDisposition}: form-data; name=\"photos\"; filename=\"$fileName\"",
            actual = disposition,
        )
        assertTrue("${HttpHeaders.ContentType}: $contentType" in lines)
        assertEquals(expected = content, actual = lines.last())
    }
}
