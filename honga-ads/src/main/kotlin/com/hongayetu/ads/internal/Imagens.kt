package com.hongayetu.ads.internal

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

internal object Imagens {

    suspend fun carregar(url: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val ligacao = URL(url).openConnection() as HttpURLConnection
            ligacao.connectTimeout = 8000
            ligacao.readTimeout = 8000
            ligacao.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
    }
}
