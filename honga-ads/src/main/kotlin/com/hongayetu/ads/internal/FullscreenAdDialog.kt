package com.hongayetu.ads.internal

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.hongayetu.ads.HongaAds
import com.hongayetu.ads.RewardResultado
import com.hongayetu.ads.ServeResultado
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dialog fullscreen partilhado por interstitial e rewarded. Interstitial:
 * impressão após 1s, fechar após [skipAfterMs]. Rewarded: contagem
 * decrescente de [minViewSegundos]; no fim envia a impressão (o servidor
 * mede o tempo entre o serve e o redeem) e confirma a recompensa
 * server-side antes de disparar [onReward].
 */
internal class FullscreenAdDialog(
    private val activity: Activity,
    private val resultado: ServeResultado,
    private val rewarded: Boolean,
    private val skipAfterMs: Long,
    private val minViewSegundos: Int,
    private val onReward: ((RewardResultado) -> Unit)?,
    private val onClose: (() -> Unit)?,
) {

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val dialog = Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen)

    private lateinit var botaoFechar: TextView

    private lateinit var contagem: TextView

    fun show() {
        val raiz = FrameLayout(activity).apply { setBackgroundColor(Color.parseColor("#EB000000")) }

        val imagem = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = resultado.anuncio.nome ?: "Anúncio"
            setOnClickListener { abrirDestino() }
        }
        raiz.addView(imagem, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        botaoFechar = TextView(activity).apply {
            text = "×"
            textSize = 26f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            setPadding(36, 8, 36, 16)
            visibility = ViewGroup.GONE
            setOnClickListener { fechar() }
        }
        raiz.addView(botaoFechar, canto())

        contagem = TextView(activity).apply {
            setTextColor(Color.WHITE)
            textSize = 15f
            setBackgroundColor(Color.parseColor("#33FFFFFF"))
            setPadding(28, 12, 28, 12)
            visibility = if (rewarded) ViewGroup.VISIBLE else ViewGroup.GONE
        }
        raiz.addView(contagem, canto())

        if (resultado.anuncio.teste) {
            raiz.addView(
                TextView(activity).apply {
                    text = "Anúncio de teste"
                    textSize = 12f
                    setTextColor(Color.BLACK)
                    setBackgroundColor(Color.parseColor("#FBBF24"))
                    setPadding(20, 8, 20, 8)
                },
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START)
                    .apply { setMargins(40, 96, 0, 0) },
            )
        }

        dialog.setContentView(raiz)
        dialog.setCancelable(false)
        dialog.setOnDismissListener { escopo.cancel() }
        dialog.show()

        escopo.launch {
            Imagens.carregar(resultado.anuncio.assets.first().url)?.let { imagem.setImageBitmap(it) }
        }

        if (rewarded) {
            arrancarRewarded()
        } else {
            arrancarInterstitial()
        }
    }

    private fun arrancarInterstitial() {
        val cliente = HongaAds.exigirInicializacao()

        escopo.launch {
            delay(1000)
            cliente.impression(resultado.impressionToken)
        }

        escopo.launch {
            delay(skipAfterMs)
            botaoFechar.visibility = ViewGroup.VISIBLE
        }
    }

    private fun arrancarRewarded() {
        val cliente = HongaAds.exigirInicializacao()

        escopo.launch {
            var restantes = minViewSegundos

            while (restantes > 0) {
                contagem.text = "${restantes}s"
                delay(1000)
                restantes--
            }

            contagem.visibility = ViewGroup.GONE
            botaoFechar.visibility = ViewGroup.VISIBLE

            // Fim da visualização: a impressão marca o redeem e o servidor
            // valida o tempo decorrido antes de confirmar a recompensa.
            cliente.impression(resultado.impressionToken)
            val confirmacao = cliente.rewardConfirm(resultado.impressionToken)

            if (confirmacao.recompensa) {
                onReward?.invoke(confirmacao)
            }
        }
    }

    private fun abrirDestino() {
        val cliente = HongaAds.exigirInicializacao()

        escopo.launch {
            val destino = cliente.click(resultado.clickToken) ?: return@launch
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(destino)))
            } catch (e: Exception) {
                // sem browser — ignora
            }
        }
    }

    private fun fechar() {
        dialog.dismiss()
        onClose?.invoke()
    }

    private fun canto(): FrameLayout.LayoutParams =
        FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
            .apply { setMargins(0, 96, 40, 0) }
}
