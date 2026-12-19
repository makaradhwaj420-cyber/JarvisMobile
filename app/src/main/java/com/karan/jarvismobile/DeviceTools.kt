package com.karan.jarvismobile

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat

object DeviceTools {

    fun openAppByName(context: Context, appNameQuery: String): String {
        val pm = context.packageManager
        val query = appNameQuery.trim().lowercase()
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(intent, 0)

        // Exact match first, then contains match
        val exact = apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == query
        }
        val partial = exact ?: apps.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(query) ||
                it.activityInfo.packageName.lowercase().contains(query)
        }

        if (partial != null) {
            val launchIntent = pm.getLaunchIntentForPackage(partial.activityInfo.packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return "Opened app: ${partial.loadLabel(pm)}"
            }
        }
        return "App not found: $appNameQuery"
    }

    fun makePhoneCall(context: Context, target: String): String {
        val cleaned = target.trim()
        val phoneNumber = if (cleaned.matches(Regex("^[+0-9\\s-]{7,}$"))) {
            cleaned.replace(Regex("[\\s-]"), "")
        } else {
            findContactPhone(context, cleaned)
        }

        if (phoneNumber.isNullOrEmpty()) {
            return "Contact ya phone number nahi mila: $target"
        }

        val hasCallPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val callIntent = Intent(action, Uri.parse("tel:$phoneNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(callIntent)
        return "Calling $target ($phoneNumber)"
    }

    fun sendSms(context: Context, target: String, message: String): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return "SEND_SMS permission granted nahi hai."
        }

        val cleaned = target.trim()
        val phoneNumber = if (cleaned.matches(Regex("^[+0-9\\s-]{7,}$"))) {
            cleaned.replace(Regex("[\\s-]"), "")
        } else {
            findContactPhone(context, cleaned)
        }

        if (phoneNumber.isNullOrEmpty()) {
            return "SMS ke liye contact nahi mila: $target"
        }

        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager.sendTextMessage(phoneNumber, null, message, null, null)
            "SMS sent to $target ($phoneNumber)"
        } catch (e: Exception) {
            "SMS failed: ${e.message}"
        }
    }

    fun toggleFlashlight(context: Context, enable: Boolean): String {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull() ?: return "No camera flash found"
            cm.setTorchMode(cameraId, enable)
            if (enable) "Flashlight ON kar di gayi" else "Flashlight OFF kar di gayi"
        } catch (e: Exception) {
            "Flashlight error: ${e.message}"
        }
    }

    fun setVolume(context: Context, levelPercent: Int): String {
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val clamped = levelPercent.coerceIn(0, 100)
            val targetVol = (max * clamped) / 100
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
            "Media volume $clamped% par set kar diya"
        } catch (e: Exception) {
            "Volume error: ${e.message}"
        }
    }

    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): String {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, label.ifEmpty { "Jarvis Alarm" })
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Alarm set for %02d:%02d".format(hour, minute)
        } catch (e: Exception) {
            "Alarm error: ${e.message}"
        }
    }

    fun openUrl(context: Context, url: String): String {
        return try {
            val fixedUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fixedUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            "Opened URL: $fixedUrl"
        } catch (e: Exception) {
            "URL open failed: ${e.message}"
        }
    }

    fun openSystemSettings(context: Context, section: String): String {
        val action = when (section.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return "Opened settings: $section"
    }

    private fun findContactPhone(context: Context, nameQuery: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return null

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$nameQuery%")

        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                return cursor.getString(1)?.replace(Regex("[\\s-]"), "")
            }
        }
        return null
    }
}
