package com.joetr.basil.network

import com.joetr.basil.domain.model.ExtractionConfidence
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipeExtractorTest {
    private val sampleRecipeHtml = """
        <!doctype html><html><head>
        <script type="application/ld+json">
        {
          "@context":"https://schema.org",
          "@graph":[
            {
              "@type":"Recipe",
              "name":"Sun-Dried Tomato and Spinach Orzo with Sausage",
              "recipeIngredient":["12 oz chicken sausage","2 cups orzo"],
              "recipeInstructions":[{"@type":"HowToStep","text":"Cook 5 minutes."}]
            }
          ]
        }
        </script>
        </head><body></body></html>
    """.trimIndent()

    private class MemorySessionStore(
        private var session: FirebaseSession?,
    ) : FirebaseSessionStore {
        override suspend fun load(): FirebaseSession? = session
        override suspend fun save(session: FirebaseSession?) {
            this.session = session
        }
    }

    private fun testClient(engine: MockEngine): HttpClient = HttpClient(engine) {
        expectSuccess = true
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    @Test
    fun fallsBackToOnDeviceWithHonestUserAgentWhenCloudReturns520() = runTest {
        val seenOnDeviceUserAgents = mutableListOf<String>()
        val engine = MockEngine { request ->
            if (request.url.host.endsWith("cloudfunctions.net")) {
                respond(
                    content = """{"error":{"message":"Fetch failed with HTTP 520","status":"INVALID_ARGUMENT"}}""",
                    status = HttpStatusCode.BadRequest,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            } else {
                val ua = request.headers[HttpHeaders.UserAgent].orEmpty()
                seenOnDeviceUserAgents += ua
                respond(
                    content = sampleRecipeHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                )
            }
        }
        val firebase = BasilFirebase(
            httpClient = testClient(engine),
            sessionStore = MemorySessionStore(
                FirebaseSession(
                    localId = "uid-1",
                    idToken = "token-1",
                    refreshToken = "refresh-1",
                    expiresAtEpochMs = Long.MAX_VALUE,
                    isAnonymous = true,
                ),
            ),
        )
        val extractor = RecipeExtractor(firebase)
        val recipe = extractor.extract("https://thenaturalnurturer.com/spinach-sun-dried-tomato-orzo-with-sausage/")

        assertEquals(ExtractionConfidence.FULL, recipe.confidence)
        assertEquals("Sun-Dried Tomato and Spinach Orzo with Sausage", recipe.title)
        assertEquals(1, seenOnDeviceUserAgents.size)
        assertEquals(RecipeExtractor.APP_USER_AGENT, seenOnDeviceUserAgents.first())
        assertFalse(seenOnDeviceUserAgents.first().contains("Chrome/122"))
    }

    @Test
    fun retriesOnDeviceWithSafariFallbackWhenPrimaryUserAgentGets403() = runTest {
        val seenOnDeviceUserAgents = mutableListOf<String>()
        val engine = MockEngine { request ->
            val ua = request.headers[HttpHeaders.UserAgent].orEmpty()
            seenOnDeviceUserAgents += ua
            if (ua == RecipeExtractor.APP_USER_AGENT) {
                respond(
                    content = "Forbidden",
                    status = HttpStatusCode.Forbidden,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                )
            } else {
                respond(
                    content = sampleRecipeHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                )
            }
        }
        val firebase = BasilFirebase(
            httpClient = testClient(engine),
            sessionStore = MemorySessionStore(null),
        )
        val extractor = RecipeExtractor(firebase)
        val recipe = extractor.extract("thenaturalnurturer.com/spinach-sun-dried-tomato-orzo-with-sausage/")

        assertEquals(ExtractionConfidence.FULL, recipe.confidence)
        assertEquals(
            listOf(RecipeExtractor.APP_USER_AGENT, RecipeExtractor.FALLBACK_BROWSER_USER_AGENT),
            seenOnDeviceUserAgents,
        )
    }

    @Test
    fun surfacesBotBlockErrorWhenSiteReturnsChallenge() = runTest {
        val engine = MockEngine {
            respond(
                content = """<!DOCTYPE html><html><head><title>Just a moment...</title><script src="https://challenges.cloudflare.com/turnstile"></script></head></html>""",
                status = HttpStatusCode.Forbidden,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
            )
        }
        val firebase = BasilFirebase(
            httpClient = testClient(engine),
            sessionStore = MemorySessionStore(null),
        )
        val extractor = RecipeExtractor(firebase)
        val err = assertFailsWith<IllegalStateException> {
            extractor.extract("https://cookieandkate.com/best-lentil-soup-recipe/")
        }
        assertTrue(err.message.orEmpty().contains("blocked automatic import", ignoreCase = true))
    }
}
