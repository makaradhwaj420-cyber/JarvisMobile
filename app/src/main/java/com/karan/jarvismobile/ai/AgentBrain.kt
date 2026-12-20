package com.karan.jarvismobile.ai

import android.content.Context
import com.karan.jarvismobile.PrefsManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class AgentAction(
    val action: String,
    val params: JSONObject,
    val thought: String
)

object AgentBrain {

    private val SYSTEM_PROMPT = """
You are Jarvis, an autonomous Android OS AI Agent controlling the user's phone directly.
You receive:
1. USER_GOAL: What the user wants done.
2. HISTORY: Steps already taken.
3. SCREEN_UI: Current app package and visible UI elements formatted as [BTN/INPUT/TXT] "label" @(x,y).

Respond ONLY with a single valid JSON object (no markdown, no extra text) representing the NEXT SINGLE ACTION:
{
  "thought": "short reason in Hinglish",
  "action": "<action_name>",
  "params": { ... }
}

Available actions:
- "open_app": {"app_name": "YouTube"}
- "make_call": {"target": "Papa ya phone number"}
- "send_sms": {"target": "Name ya number", "message": "text"}
- "flashlight": {"enable": true}
- "set_volume": {"percent": 80}
- "set_alarm": {"hour": 7, "minute": 0, "label": "Wake up"}
- "open_url": {"url": "https://..."}
- "open_settings": {"section": "wifi|bluetooth|sound|display|battery|main"}
- "click_text": {"text": "Search"}
- "tap": {"x": 540, "y": 1200}
- "type_text": {"text": "INDORE EXPLORER", "enter": true}
- "swipe": {"direction": "down|up|left|right"}
- "back": {}
- "home": {}
- "wait": {"ms": 1500}
- "done": {"message": "Kaam poora ho gaya summary in Hinglish"}

Rules:
- Use direct device actions (open_app, make_call, flashlight, set_volume, set_alarm) whenever possible—they are instant.
- For in-app tasks (like YouTube search, subscribe, watch video), first open_app("YouTube"), then inspect SCREEN_UI, click_text or tap the Search button, type_text with enter=true, then tap channel/Subscribe/video.
- If an element is clickable at @(x,y), prefer tap(x,y) or click_text(text).
- When the goal is fully achieved, return action "done".
""".trimIndent()

    fun decideNextAction(
        context: Context,
        userGoal: String,
        history: List<String>,
        screenUi: String
    ): AgentAction {
        val provider = PrefsManager.getProvider(context)
        val apiKey = PrefsManager.getApiKey(context)
        val localUrl = PrefsManager.getLocalUrl(context)

        val userMessage = buildString {
            appendLine("USER_GOAL: $userGoal")
            appendLine("HISTORY:")
            if (history.isEmpty()) appendLine("- None yet") else history.forEach { appendLine("- $it") }
            appendLine("SCREEN_UI:")
            appendLine(screenUi)
        }

        val rawResponse = when (provider) {
            PrefsManager.PROVIDER_GEMINI -> callGemini(apiKey, userMessage)
            PrefsManager.PROVIDER_LOCAL -> callOpenAiCompatible(localUrl, "", "local-model", userMessage)
            else -> callOpenAiCompatible(
                "https://api.groq.com/openai/v1/chat/completions",
                apiKey,
                "openai/gpt-oss-120b",
                userMessage
            )
        }

        return parseActionJson(rawResponse)
    }

    private fun callOpenAiCompatible(
        endpoint: String,
        apiKey: String,
        model: String,
        userMessage: String
    ): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("User-Agent", "JarvisMobile/1.0")
            if (apiKey.isNotEmpty()) {
                setRequestProperty("Authorization", "Bearer $apiKey")
            }
        }

        val body = JSONObject().apply {
            put("model", model)
            put("temperature", 0.1)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                put(JSONObject().put("role", "user").put("content", userMessage))
            })
        }

        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        if (conn.responseCode !in 200..299) {
            throw RuntimeException("API Error (${conn.responseCode}): ${text.take(200)}")
        }

        val json = JSONObject(text)
        return json.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }

    private fun callGemini(apiKey: String, userMessage: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json"); setRequestProperty("User-Agent", "JarvisMobile/1.0")
        }

        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put(
                "parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT))
            ))
            put("contents", JSONArray().put(
                JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", userMessage))
                )
            ))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
            })
        }

        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        if (conn.responseCode !in 200..299) {
            throw RuntimeException("Gemini Error (${conn.responseCode}): ${text.take(200)}")
        }

        val json = JSONObject(text)
        return json.getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
    }

    private fun parseActionJson(raw: String): AgentAction {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start == -1 || end == -1 || end <= start) {
            return AgentAction("done", JSONObject().put("message", "AI response samajh nahi aaya."), "Parse error")
        }
        val clean = raw.substring(start, end + 1)
        val obj = JSONObject(clean)
        return AgentAction(
            action = obj.optString("action", "done"),
            params = obj.optJSONObject("params") ?: JSONObject(),
            thought = obj.optString("thought", "")
        )
    }
}
