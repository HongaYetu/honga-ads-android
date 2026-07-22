package com.hongayetu.ads

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.util.AttributeSet
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.hongayetu.ads.internal.Imagens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Banner Honga Ads. Uso:
 *
 * ```kotlin
 * val banner = HongaAdsBannerView(context)
 * banner.loadAd("hy-unit-xxxxxxxx")
 * container.addView(banner)
 * ```
 *
 * Em no-fill ou erro a view colapsa (GONE). A impressão é registada após
 * 1 segundo com a view anexada e visível; o clique abre o destino do
 * anunciante no browser.
 */
class HongaAdsBannerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    private var escopo: CoroutineScope? = null

    private var resultado: ServeResultado? = null

    private var impressaoEnviada = false

    fun loadAd(unitId: String) {
        val cliente = HongaAds.exigirInicializacao()

        escopo?.cancel()
        val novoEscopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        escopo = novoEscopo
        impressaoEnviada = false
        removeAllViews()

        novoEscopo.launch {
            val servido = cliente.serve(unitId, slotWidth = width.takeIf { it > 0 }, slotHeight = height.takeIf { it > 0 })

            if (servido == null) {
                visibility = GONE
                return@launch
            }

            val asset = servido.anuncio.assets.first()
            val bitmap = Imagens.carregar(asset.url)

            if (bitmap == null) {
                visibility = GONE
                return@launch
            }

            resultado = servido
            visibility = VISIBLE
            mostrar(bitmap, servido)

            // Impressão após 1s de exibição — a view tem de continuar
            // anexada e visível (aproximação da viewability web 50%/1s).
            delay(1000)
            if (isAttachedToWindow && isShown && !impressaoEnviada) {
                impressaoEnviada = true
                cliente.impression(servido.impressionToken)
            }
        }
    }

    private fun mostrar(bitmap: android.graphics.Bitmap, servido: ServeResultado) {
        val imagem = ImageView(context).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = servido.anuncio.nome ?: "Anúncio"
        }

        addView(imagem, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        if (servido.anuncio.teste) {
            addView(badgeTeste(), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START))
        }

        setOnClickListener {
            val cliente = HongaAds.exigirInicializacao()
            escopo?.launch {
                val destino = cliente.click(servido.clickToken) ?: return@launch
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(destino)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    // sem browser — nada a fazer
                }
            }
        }
    }

    private fun badgeTeste(): TextView = TextView(context).apply {
        text = "Teste"
        textSize = 10f
        setTextColor(Color.BLACK)
        setBackgroundColor(Color.parseColor("#FBBF24"))
        setPadding(12, 4, 12, 4)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        escopo?.cancel()
        escopo = null
    }
}
