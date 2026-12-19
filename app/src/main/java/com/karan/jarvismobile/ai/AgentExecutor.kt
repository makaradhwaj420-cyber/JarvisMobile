package com.karan.jarvismobile.ai

import android.content.Context
import com.karan.jarvismobile.DeviceTools
import com.karan.jarvismobile.service.JarvisAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class AgentExecutor(
    private val context: Context,
    private val onStatusUpdate: (String) -> Unit,
    private val onSpeak: (String) -> Unit
) {
    @Volatile
    private var isStopped = false

    fun stop() {
        isStopped = true
    }

    suspend fun runGoal(userGoal: String, maxSteps: Int = 15) {
        isStopped = false
        val history = mutableListOf<String>()

        withContext(Dispatchers.Main) {
            onStatusUpdate("Soch raha hoon: $userGoal")
        }

        for (step in 1..maxSteps) {
            if (isStopped) {
                withContext(Dispatchers.Main) {
                    onStatusUpdate("Stopped by user.")
                    onSpeak("Task rok diya gaya hai.")
                }
                return
            }

            val accService = JarvisAccessibilityService.instance
            val screenUi = accService?.dumpScreenTree() ?: "AccessibilityService NOT active"

            val nextAction = try {
                withContext(Dispatchers.IO) {
                    AgentBrain.decideNextAction(context, userGoal, history, screenUi)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onStatusUpdate("Error: ${e.message}")
                    onSpeak("API error aa gaya, settings check karein.")
                }
                return
            }

            if (isStopped) return

            withContext(Dispatchers.Main) {
                onStatusUpdate("Step $step: ${nextAction.thought.ifEmpty { nextAction.action }}")
            }

            val result = withContext(Dispatchers.Main) {
                executeSingleAction(nextAction, accService)
            }

            history.add("Step $step [${nextAction.action}] -> $result")

            if (nextAction.action == "done") {
                val finalMsg = nextAction.params.optString("message", "Kaam poora ho gaya!")
                withContext(Dispatchers.Main) {
                    onStatusUpdate("Done: $finalMsg")
                    onSpeak(finalMsg)
                }
                return
            }

            delay(1400)
        }

        withContext(Dispatchers.Main) {
            onStatusUpdate("Max steps reached.")
            onSpeak("Task limit poori ho gayi.")
        }
    }

    private fun executeSingleAction(
        agentAction: AgentAction,
        acc: JarvisAccessibilityService?
    ): String {
        val p = agentAction.params
        return when (agentAction.action) {
            "open_app" -> DeviceTools.openAppByName(context, p.optString("app_name"))
            "make_call" -> DeviceTools.makePhoneCall(context, p.optString("target"))
            "send_sms" -> DeviceTools.sendSms(context, p.optString("target"), p.optString("message"))
            "flashlight" -> DeviceTools.toggleFlashlight(context, p.optBoolean("enable", true))
            "set_volume" -> DeviceTools.setVolume(context, p.optInt("percent", 70))
            "set_alarm" -> DeviceTools.setAlarm(
                context,
                p.optInt("hour", 7),
                p.optInt("minute", 0),
                p.optString("label", "Jarvis Alarm")
            )
            "open_url" -> DeviceTools.openUrl(context, p.optString("url"))
            "open_settings" -> DeviceTools.openSystemSettings(context, p.optString("section", "main"))
            "click_text" -> {
                if (acc == null) "Accessibility OFF"
                else if (acc.clickByText(p.optString("text"))) "Clicked ${p.optString("text")}"
                else "Element not found: ${p.optString("text")}"
            }
            "tap" -> {
                if (acc == null) "Accessibility OFF"
                else {
                    acc.tapCoordinates(p.optDouble("x", 0.0).toFloat(), p.optDouble("y", 0.0).toFloat())
                    "Tapped (${p.optInt("x")}, ${p.optInt("y")})"
                }
            }
            "type_text" -> {
                if (acc == null) "Accessibility OFF"
                else if (acc.typeText(p.optString("text"), p.optBoolean("enter", true))) "Typed text"
                else "No input field found"
            }
            "swipe" -> {
                if (acc == null) "Accessibility OFF"
                else {
                    acc.swipe(p.optString("direction", "down"))
                    "Swiped ${p.optString("direction", "down")}"
                }
            }
            "back" -> {
                acc?.goBack()
                "Pressed Back"
            }
            "home" -> {
                acc?.goHome()
                "Pressed Home"
            }
            "wait" -> "Waited"
            "done" -> p.optString("message", "Completed")
            else -> "Unknown action: ${agentAction.action}"
        }
    }
}
