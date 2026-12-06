package com.example.watchscanner.notification

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

class TelegramNotifier(private val client: OkHttpClient) {

    suspend fun sendMessage(botToken: String, chatId: String, text: String): Boolean =
        withContext(Dispatchers.IO) {
            val token = botToken.trim()
            val chat = chatId.trim()
            if (token.isBlank() || chat.isBlank()) return@withContext false

            val url = "https://api.telegram.org/bot$token/sendMessage"
            val body = FormBody.Builder()
                .add("chat_id", chat)
                .add("text", text)
                .add("parse_mode", "Markdown")
                .add("disable_web_page_preview", "false")
                .build()

            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            runCatching {
                client.newCall(request).execute().use { res ->
                    res.isSuccessful
                }
            }.getOrDefault(false)
        }
}
