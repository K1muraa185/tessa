package com.ruslan.tessa

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Розбирає відповідь Тесси на службові маркери, виконує дії
 * і повертає «чистий» текст для озвучення (без маркерів).
 */
object ActionExecutor {

    fun process(c: Context, raw: String): String {
        val spoken = StringBuilder()
        for (line in raw.split("\n")) {
            val t = line.trim()
            when {
                t.startsWith("⏰") -> handleReminder(c, t.removePrefix("⏰").trim())
                t.startsWith("📝") -> addNote(c, t.removePrefix("📝").trim())
                t.startsWith("📞") -> call(c, t.removePrefix("📞").trim())
                t.startsWith("✉️") -> message(c, t.removePrefix("✉️").trim())
                t.startsWith("🖼️") -> openUrl(c, t.removePrefix("🖼️").trim())
                else -> spoken.append(line).append("\n")
            }
        }
        return spoken.toString().trim()
    }

    // ------- Нагадування -------
    private fun handleReminder(c: Context, payload: String) {
        val parts = payload.split("|").map { it.trim() }
        when {
            parts.size >= 3 -> {
                schedule(c, parts[0], parts[2], 1001)
                if (parts[1].isNotBlank()) schedule(c, parts[1], "Скоро дедлайн: " + parts[2], 1002)
            }
            parts.size == 2 -> schedule(c, parts[0], parts[1], 1001)
        }
    }

    private fun schedule(c: Context, whenStr: String, text: String, codeBase: Int) {
        val time = parseDate(whenStr) ?: return
        if (time <= System.currentTimeMillis()) return
        val i = Intent(c, ReminderReceiver::class.java).putExtra("text", text)
        val code = codeBase + (time % 100000).toInt()
        val pi = PendingIntent.getBroadcast(
            c, code, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        }
    }

    private fun parseDate(s: String): Long? {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return try {
            fmt.isLenient = false
            fmt.parse(s)?.time
        } catch (e: Exception) {
            null
        }
    }

    // ------- Нотатки -------
    private fun addNote(c: Context, text: String) {
        if (text.isBlank()) return
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            File(c.filesDir, "tessa_notes.txt").appendText("[$stamp] $text\n\n")
        } catch (e: Exception) {
            // ігноруємо
        }
    }

    // ------- Дзвінок -------
    private fun call(c: Context, name: String) {
        val number = findNumber(c, name) ?: return
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val i = Intent(Intent.ACTION_CALL, Uri.parse("tel:" + number))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            c.startActivity(i)
        } catch (e: Exception) {
        }
    }

    // ------- Повідомлення: sms / telegram / viber -------
    private fun message(c: Context, payload: String) {
        val parts = payload.split("|").map { it.trim() }
        if (parts.size < 3) return
        val channel = parts[0].lowercase(Locale.getDefault())
        val name = parts[1]
        val text = parts[2]
        when (channel) {
            "sms" -> {
                val number = findNumber(c, name) ?: return
                if (ContextCompat.checkSelfPermission(c, Manifest.permission.SEND_SMS)
                    != PackageManager.PERMISSION_GRANTED
                ) return
                try {
                    val sms = if (Build.VERSION.SDK_INT >= 31)
                        c.getSystemService(SmsManager::class.java)
                    else
                        @Suppress("DEPRECATION") SmsManager.getDefault()
                    sms.sendTextMessage(number, null, text, null, null)
                } catch (e: Exception) {
                }
            }
            "telegram" -> openApp(c, "tg://msg?text=" + Uri.encode(text))
            "viber" -> openApp(c, "viber://forward?text=" + Uri.encode(text))
        }
    }

    private fun openApp(c: Context, uri: String) {
        try {
            c.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
        }
    }

    // ------- Показати посилання/медіа -------
    private fun openUrl(c: Context, url: String) {
        if (url.isBlank()) return
        try {
            c.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
        }
    }

    // ------- Пошук контакту за іменем -------
    private fun findNumber(c: Context, name: String): String? {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return null
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val sel = ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?"
        val args = arrayOf("%$name%")
        c.contentResolver.query(uri, cols, sel, args, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }
}
