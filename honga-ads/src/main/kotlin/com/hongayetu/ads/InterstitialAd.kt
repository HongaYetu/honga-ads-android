package com.hongayetu.ads

import android.app.Activity
import com.hongayetu.ads.internal.FullscreenAdDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Interstitial (ecrã inteiro em pausas naturais da app). Ciclo load/show:
 *
 * ```kotlin
 * InterstitialAd.load("hy-unit-xxxx") { ad ->
 *     ad?.show(activity) // null = no-fill
 * }
 * ```
 *
 * Cada instância é de uso único — os tokens são consumidos no show.
 */
class InterstitialAd private constructor(
    private val resultado: ServeResultado,
) {

    var skipAfterMs: Long = 5000

    private var consumido = false

    fun show(activity: Activity, onClose: (() -> Unit)? = null) {
        if (consumido) {
            return
        }
        consumido = true

        FullscreenAdDialog(
            activity = activity,
            resultado = resultado,
            rewarded = false,
            skipAfterMs = skipAfterMs,
            minViewSegundos = 0,
            onReward = null,
            onClose = onClose,
        ).show()
    }

    companion object {

        /** Carrega o próximo interstitial. `null` no callback = no-fill/erro. */
        @JvmStatic
        fun load(unitId: String, callback: (InterstitialAd?) -> Unit) {
            val cliente = HongaAds.exigirInicializacao()

            CoroutineScope(Dispatchers.Main).launch {
                val resultado = cliente.serve(unitId)
                callback(resultado?.let { InterstitialAd(it) })
            }
        }

        /** Variante suspend para código Kotlin com coroutines. */
        suspend fun load(unitId: String): InterstitialAd? {
            val resultado = HongaAds.exigirInicializacao().serve(unitId)

            return resultado?.let { InterstitialAd(it) }
        }
    }
}
