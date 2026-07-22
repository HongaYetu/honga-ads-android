package com.hongayetu.ads

import android.content.Context
import java.util.UUID

/**
 * Ponto de entrada do SDK Honga Ads. Inicializar uma vez (Application):
 *
 * ```kotlin
 * HongaAds.initialize(
 *     context = this,
 *     publisherId = "hy-pub-xxxxxxxx",
 *     apiKey = "hy_test_xxxx|secret", // hy_live_ em produção
 * )
 * ```
 */
object HongaAds {

    internal lateinit var cliente: AdsClient
        private set

    internal var inicializado = false
        private set

    @JvmStatic
    @JvmOverloads
    fun initialize(
        context: Context,
        publisherId: String,
        apiKey: String,
        endpoint: String = "https://anuncios.hongayetu.com/api/v2/ads",
    ) {
        val app = context.applicationContext
        cliente = AdsClient(
            publisherId = publisherId,
            apiKey = apiKey,
            endpoint = endpoint.trimEnd('/'),
            deviceId = deviceIdPersistente(app),
        )
        inicializado = true
    }

    private fun deviceIdPersistente(context: Context): String {
        val prefs = context.getSharedPreferences("honga_ads", Context.MODE_PRIVATE)
        val existente = prefs.getString("device_id", null)

        if (existente != null) {
            return existente
        }

        val novo = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", novo).apply()

        return novo
    }

    internal fun exigirInicializacao(): AdsClient {
        check(inicializado) { "[HongaAds] Chame HongaAds.initialize() antes de carregar anúncios." }

        return cliente
    }
}
