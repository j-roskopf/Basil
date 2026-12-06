package com.joetr.basil.network

import com.joetr.basil.domain.model.ExtractedRecipe
import com.joetr.basil.domain.model.ExtractionConfidence
import com.joetr.basil.domain.parser.HtmlRecipeParser
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@SingleIn(AppScope::class)
@Inject
public class RecipeExtractor(
    private val firebase: BasilFirebase,
) {
    public suspend fun extract(url: String): ExtractedRecipe {
        val normalizedUrl = normalizeRecipeUrl(url)
        if (normalizedUrl.isBlank()) {
            error("Enter a recipe URL to import.")
        }

        var remote: ExtractedRecipe? = null
        var remoteBlocked = false
        var remoteErrorMessage: String? = null

        val token = if (firebase.isConfigured) {
            runCatching { firebase.currentIdToken() }.getOrNull()
        } else {
            null
        }

        if (token != null) {
            val remoteOutcome = runCatching { firebase.functions.extractRecipe(token, normalizedUrl) }
            remote = remoteOutcome.getOrNull()
            if (remote != null && hasRecipeBody(remote) && !isChallengeStub(remote)) {
                return remote
            }
            if (remote != null && isChallengeStub(remote)) {
                remoteBlocked = true
            }
            remoteOutcome.exceptionOrNull()?.let { err ->
                val message = extractCallableErrorMessage(err)
                remoteErrorMessage = message
                if (message != null && isBotBlockMessage(message)) {
                    remoteBlocked = true
                }
            }
        }

        // Cloud fetch can be bot-blocked or unavailable; retry directly from the device IP.
        val localOutcome = extractOnDevice(normalizedUrl)
        if (localOutcome.recipe != null && hasRecipeBody(localOutcome.recipe)) {
            return localOutcome.recipe
        }

        if (localOutcome.blocked || remoteBlocked) {
            error("This site blocked automatic import.")
        }
        if (remote != null) return remote
        if (localOutcome.recipe != null) return localOutcome.recipe
        if (remoteErrorMessage?.contains("Rate limit", ignoreCase = true) == true) {
            error(remoteErrorMessage)
        }
        error("Couldn't extract a recipe from that page.")
    }

    private data class OnDeviceOutcome(
        val recipe: ExtractedRecipe? = null,
        val blocked: Boolean = false,
    )

    private suspend fun extractOnDevice(url: String): OnDeviceOutcome {
        var blocked = false
        for (userAgent in ON_DEVICE_USER_AGENTS) {
            val outcome = runCatching {
                firebase.httpClient.get(url) {
                    header(HttpHeaders.UserAgent, userAgent)
                    header(HttpHeaders.Accept, "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    header(HttpHeaders.AcceptLanguage, "en-US,en;q=0.9")
                }.bodyAsText()
            }
            val html = outcome.getOrNull()
            if (html != null) {
                if (HtmlRecipeParser.looksLikeBotChallenge(html)) {
                    blocked = true
                    continue
                }
                return OnDeviceOutcome(recipe = HtmlRecipeParser.parse(html, url), blocked = false)
            }
            val err = outcome.exceptionOrNull()
            if (err is ResponseException) {
                val status = err.response.status.value
                val body = runCatching { err.response.bodyAsText() }.getOrDefault("")
                if (status == 403 || HtmlRecipeParser.looksLikeBotChallenge(body)) {
                    blocked = true
                }
                if (status in RETRYABLE_FETCH_STATUSES) {
                    continue
                }
            }
            break
        }
        return OnDeviceOutcome(recipe = null, blocked = blocked)
    }

    private suspend fun extractCallableErrorMessage(error: Throwable): String? {
        if (error is ResponseException) {
            val body = runCatching { error.response.bodyAsText() }.getOrNull()
            if (!body.isNullOrBlank()) {
                val parsed = runCatching { remoteRecipeJson.parseToJsonElement(body) }.getOrNull()
                val errorObj = (parsed as? JsonObject)?.get("error") as? JsonObject
                val message = (errorObj?.get("message") as? JsonPrimitive)?.contentOrNull
                if (!message.isNullOrBlank()) return message
            }
        }
        return error.message
    }

    private fun isBotBlockMessage(message: String): Boolean =
        message.contains("blocked automatic import", ignoreCase = true)

    private fun hasRecipeBody(recipe: ExtractedRecipe): Boolean =
        recipe.ingredients.isNotEmpty() || recipe.steps.isNotEmpty()

    private fun isChallengeStub(recipe: ExtractedRecipe): Boolean {
        val raw = recipe.rawText.orEmpty()
        return recipe.confidence == ExtractionConfidence.NONE &&
            (
                HtmlRecipeParser.looksLikeBotChallenge(raw) ||
                    raw.contains("Enable JavaScript and cookies", ignoreCase = true) ||
                    recipe.title.equals("Simple Page", ignoreCase = true)
                )
    }

    internal companion object {
        internal const val APP_USER_AGENT: String = "Basil/1.0 (+https://basil.joetr.com)"
        internal const val FALLBACK_BROWSER_USER_AGENT: String =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/18.4 Safari/605.1.15"

        private val ON_DEVICE_USER_AGENTS = listOf(APP_USER_AGENT, FALLBACK_BROWSER_USER_AGENT)
        private val RETRYABLE_FETCH_STATUSES = setOf(403, 406, 429, 503, 520, 521, 522, 525)
        private val SCHEME_REGEX = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*:""")
        private val BARE_HOST_REGEX = Regex("""^[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}(?:[/:?#]|$)""")

        internal fun normalizeRecipeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return trimmed
            if (!SCHEME_REGEX.containsMatchIn(trimmed) && BARE_HOST_REGEX.containsMatchIn(trimmed)) {
                return "https://$trimmed"
            }
            return trimmed
        }
    }
}
