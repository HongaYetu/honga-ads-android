package com.hongayetu.ads

import android.app.Activity
import com.hongayetu.ads.internal.FullscreenAdDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Rewarded (opt-in com recompensa). O callback de recompensa só dispara
 * depois de o servidor confirmar a visualização — nunca atribua a
 * recompensa por outra via.
 *
 * ```kotlin
 * RewardedAd.load("hy-unit-xxxx") { ad ->
 *     ad?.show(activity, onReward = { darRecompensa() })
 * }
 * ```
 */
class RewardedAd private constructor(
    private val resultado: ServeResultado,
) {

    /** Segundos de visualização exigidos. Default 15 — alinhado com o servidor. */
    var minViewSegundos: Int = 15

    private var consumido = false

    fun show(activity: Activity, onReward: (RewardResultado) -> Unit, onClose: (() -> Unit)? = null) {
        if (consumido) {
            return
        }
        consumido = true

        FullscreenAdDialog(
            activity = activity,
            resultado = resultado,
            rewarded = true,
            skipAfterMs = 0,
            minViewSegundos = minViewSegundos,
            onReward = onReward,
            onClose = onClose,
        ).show()
    }

    companion object {

        /** Carrega o próximo rewarded. `null` no callback = no-fill/erro. */
        @JvmStatic
        fun load(unitId: String, callback: (RewardedAd?) -> Unit) {
            val cliente = HongaAds.exigirInicializacao()

            CoroutineScope(Dispatchers.Main).launch {
                val resultado = cliente.serve(unitId)
                callback(resultado?.let { RewardedAd(it) })
            }
        }

        /** Variante suspend para código Kotlin com coroutines. */
        suspend fun load(unitId: String): RewardedAd? {
            val resultado = HongaAds.exigirInicializacao().serve(unitId)

            return resultado?.let { RewardedAd(it) }
        }
    }
}
