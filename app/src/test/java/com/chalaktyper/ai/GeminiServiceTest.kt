package com.chalaktyper.ai

import com.chalaktyper.data.AppSettings
import com.chalaktyper.data.BuiltinTone
import com.chalaktyper.data.GeminiModelOption
import com.chalaktyper.data.ThinkingLevelOption
import com.chalaktyper.ime.ChatMessageLine
import com.chalaktyper.ime.ChatScreenContext
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiServiceTest {

    private lateinit var server: MockWebServer
    private lateinit var service: GeminiService

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        service = GeminiService(
            baseUrl = server.url("/").toString(),
            retryDelayMs = { 0L }
        )
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `fixGrammar sends Interactions API request and extracts model_output text`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": "int_abc123",
                      "status": "completed",
                      "steps": [
                        {
                          "type": "thought",
                          "summary": [{"type": "text", "text": "Checking grammar"}]
                        },
                        {
                          "type": "model_output",
                          "content": [
                            {
                              "type": "text",
                              "text": "I will send the updated deck tomorrow morning."
                            }
                          ]
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val settings = AppSettings(
            geminiApiKey = "test-api-key",
            selectedModel = GeminiModelOption.GEMINI_4_HYDROGEN,
            thinkingLevel = ThinkingLevelOption.MINIMAL // Automatically upgrades to low for Hydrogen
        )

        val result = service.fixGrammar("i will send the updated deck tommorow morning", settings)
        assertTrue(result is GeminiResult.Success)
        val success = result as GeminiResult.Success
        assertEquals("I will send the updated deck tomorrow morning.", success.data)

        val recorded = server.takeRequest()
        assertEquals("/v1/interactions", recorded.path)
        assertEquals("test-api-key", recorded.getHeader("x-goog-api-key"))
        assertEquals(GeminiService.API_REVISION, recorded.getHeader("Api-Revision"))

        val body = recorded.body.readUtf8()
        assertTrue(body.contains("\"model\":\"gemini-4-hydrogen\""))
        assertTrue(body.contains("\"store\":false"))
        assertTrue(body.contains("\"thinking_level\":\"low\""))
    }

    @Test
    fun `generateSmartReplies parses structured JSON output`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": "int_reply_1",
                      "status": "completed",
                      "steps": [
                        {
                          "type": "model_output",
                          "content": [
                            {
                              "type": "text",
                              "text": "{\"positive\":\"Yes, 4 PM works great!\",\"neutral\":\"Let me check my calendar and get back to you.\",\"negative\":\"Sorry, I can't make 4 PM today.\"}"
                            }
                          ]
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val settings = AppSettings(geminiApiKey = "test-key")
        val result = service.generateSmartReplies("Are you free at 4 PM?", settings)
        assertTrue(result is GeminiResult.Success)
        val replies = (result as GeminiResult.Success).data
        assertEquals("Yes, 4 PM works great!", replies.positive)
        assertEquals("Let me check my calendar and get back to you.", replies.neutral)
        assertEquals("Sorry, I can't make 4 PM today.", replies.negative)

        val recordedBody = server.takeRequest().body.readUtf8()
        assertTrue(recordedBody.contains("\"response_format\""))
        assertTrue(recordedBody.contains("\"mime_type\":\"application/json\""))
    }

    @Test
    fun `missing API key fails immediately without network call`() = runTest {
        val result = service.rewriteTone(
            text = "Hello there",
            tone = BuiltinTone.PROFESSIONAL.toTonePrompt(),
            settings = AppSettings(geminiApiKey = "  ")
        )
        assertTrue(result is GeminiResult.Failure)
        assertEquals(GeminiErrorType.MISSING_API_KEY, (result as GeminiResult.Failure).type)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `401 unauthorized maps to INVALID_API_KEY`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"API key not valid."}}""")
        )

        val result = service.translateText(
            text = "Good morning",
            targetLanguage = "Spanish",
            settings = AppSettings(geminiApiKey = "bad-key")
        )
        assertTrue(result is GeminiResult.Failure)
        val failure = result as GeminiResult.Failure
        assertEquals(GeminiErrorType.INVALID_API_KEY, failure.type)
        assertEquals("API key not valid.", failure.message)
    }

    @Test
    fun `generateSmartRepliesForThread sends chat context from messaging app`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": "int_thread_1",
                      "status": "completed",
                      "steps": [
                        {
                          "type": "model_output",
                          "content": [
                            {
                              "type": "text",
                              "text": "{\"positive\":\"On my way! See you at 1 PM.\",\"neutral\":\"I'll confirm in 10 minutes.\",\"negative\":\"Sorry, can we push it to tomorrow?\"}"
                            }
                          ]
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val chat = ChatScreenContext(
            packageName = "com.whatsapp",
            appDisplayName = "WhatsApp",
            contactName = "Alex",
            messages = listOf(
                ChatMessageLine(ChatMessageLine.SenderRole.THEM, "Can you meet at 1 PM?")
            )
        )

        val result = service.generateSmartRepliesForThread(
            chatContext = chat,
            settings = AppSettings(geminiApiKey = "test-key")
        )
        assertTrue(result is GeminiResult.Success)
        val replies = (result as GeminiResult.Success).data
        assertEquals("On my way! See you at 1 PM.", replies.positive)

        val recordedBody = server.takeRequest().body.readUtf8()
        assertTrue(recordedBody.contains("WhatsApp"))
        assertTrue(recordedBody.contains("Can you meet at 1 PM?"))
    }

    @Test
    fun `503 service unavailable retries and succeeds on recovery`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(503)
                .setBody("""{"error":{"code":"service_unavailable","message":"The model is overloaded."}}""")
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "id": "int_retry_ok",
                      "status": "completed",
                      "steps": [
                        {
                          "type": "model_output",
                          "content": [{"type": "text", "text": "OK"}]
                        }
                      ]
                    }
                    """.trimIndent()
                )
        )

        val result = service.validateApiKey(
            apiKey = "AQ.test-key",
            model = GeminiModelOption.GEMINI_3_8_FLASH,
            thinkingLevel = ThinkingLevelOption.LOW
        )
        assertTrue(result is GeminiResult.Success)
        assertEquals("OK", (result as GeminiResult.Success).data)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `503 error parses string Interactions API error code and preserves Google message`() = runTest {
        repeat(3) {
            server.enqueue(
                MockResponse()
                    .setResponseCode(503)
                    .setBody("""{"error":{"code":"service_unavailable","message":"High demand on gemini-3.8-flash."}}""")
            )
        }

        val result = service.validateApiKey(
            apiKey = "AQ.test-key",
            model = GeminiModelOption.GEMINI_3_8_FLASH,
            thinkingLevel = ThinkingLevelOption.LOW
        )
        assertTrue(result is GeminiResult.Failure)
        val failure = result as GeminiResult.Failure
        assertEquals(503, failure.httpCode)
        assertTrue(failure.message.contains("High demand on gemini-3.8-flash."))
        assertTrue(failure.message.contains("HTTP 503"))
        assertEquals(3, server.requestCount)
    }
}
