package com.hongayetu.ads

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.hongayetu.ads.internal.Imagens
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * As cores do cartão nativo. Por omissão saem do tema da app
 * ([CoresNativo.doTema]) — é isso que faz o cartão parecer da app onde entra,
 * no tema claro e no escuro. Uma app com a paleta fora do tema passa as suas.
 */
data class CoresNativo(
    val superficie: Int,
    val contorno: Int,
    val texto: Int,
    val textoSecundario: Int,
    /** A cor do botão quando a marca não tem cor ou não tem contraste. */
    val primaria: Int,
    val sobrePrimaria: Int,
) {
    companion object {
        /** As cores do tema do [context]: fundo, texto e cor de destaque. */
        @JvmStatic
        fun doTema(context: Context): CoresNativo {
            val superficie = corDoTema(context, android.R.attr.colorBackground, Color.WHITE)
            val escuro = textoClaroSobre(superficie and 0xFFFFFF)
            val texto = corDoTema(context, android.R.attr.textColorPrimary, if (escuro) Color.WHITE else Color.BLACK)
            val secundario = corDoTema(context, android.R.attr.textColorSecondary, texto)
            val primaria = corDoTema(context, android.R.attr.colorAccent, texto)

            return CoresNativo(
                superficie = superficie,
                contorno = (secundario and 0x00FFFFFF) or 0x40000000,
                texto = texto,
                textoSecundario = secundario,
                primaria = primaria,
                sobrePrimaria = if (textoClaroSobre(primaria and 0xFFFFFF)) Color.WHITE else Color.BLACK,
            )
        }

        private fun corDoTema(context: Context, atributo: Int, omissao: Int): Int {
            val valores = context.obtainStyledAttributes(intArrayOf(atributo))

            return try {
                valores.getColorStateList(0)?.defaultColor ?: valores.getColor(0, omissao)
            } catch (e: Exception) {
                omissao
            } finally {
                valores.recycle()
            }
        }
    }
}

/**
 * Anúncio nativo Honga Ads: desenhado **por peças** com componentes da app
 * (fotografia sem texto, título, descrição, botão, logótipo e anunciante) e a
 * etiqueta «Patrocinado», em vez de uma imagem pronta. Para os espaços dentro
 * de listas ou de conteúdo.
 *
 * ```kotlin
 * val nativo = HongaAdsNativeView(context)
 * nativo.loadAd("hy-unit-xxxxxxxx")
 * container.addView(nativo)
 * ```
 *
 * O cartão é plano (sem gradientes nem sombras) e usa as cores e a letra do
 * tema da app. A fotografia desenha-se recortada à caixa; sem fotografia fica o
 * logótipo, o título, a descrição e o botão sobre a cor de superfície. A cor da
 * marca só entra no botão, e só quando tem contraste com a superfície.
 *
 * Um anúncio sem peças sai como imagem pronta, como no [HongaAdsBannerView].
 * Em no-fill ou erro a view colapsa (GONE). A impressão e o clique são os do
 * banner.
 */
class HongaAdsNativeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** As duas formas do cartão. */
    enum class Forma {
        /** A fotografia em cima, a toda a largura, e o texto por baixo. */
        DESTAQUE,

        /** Uma linha de lista: a fotografia pequena à esquerda e o texto ao lado. */
        LINHA,
    }

    /** Definir antes de [loadAd]. */
    var forma: Forma = Forma.DESTAQUE

    /** As cores do cartão. `null` (por omissão) usa as do tema da app. Definir antes de [loadAd]. */
    var cores: CoresNativo? = null

    /** A letra da app para os textos do cartão. `null` usa a do tema. Definir antes de [loadAd]. */
    var letra: Typeface? = null

    /** Os cantos do cartão, em dp. */
    var raioDp: Float = 12f

    private var escopo: CoroutineScope? = null

    private var impressaoEnviada = false

    fun loadAd(unitId: String) {
        val cliente = HongaAds.exigirInicializacao()

        escopo?.cancel()
        val novoEscopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        escopo = novoEscopo
        impressaoEnviada = false
        removeAllViews()

        novoEscopo.launch {
            val servido = cliente.serve(
                unitId,
                slotWidth = width.takeIf { it > 0 },
                slotHeight = height.takeIf { it > 0 },
                aceitaNativo = true,
            )

            if (servido == null) {
                visibility = GONE
                return@launch
            }

            val pecas = servido.anuncio.nativo

            if (pecas != null) {
                visibility = VISIBLE
                mostrarPecas(pecas, servido, novoEscopo)
            } else {
                // Sem peças: a imagem pronta, como no banner.
                val bitmap = servido.anuncio.assets.firstOrNull()?.let { Imagens.carregar(it.url) }

                if (bitmap == null) {
                    visibility = GONE
                    return@launch
                }

                visibility = VISIBLE
                addView(
                    ImageView(context).apply {
                        setImageBitmap(bitmap)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        adjustViewBounds = true
                        contentDescription = servido.anuncio.nome ?: "Anúncio"
                    },
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
                )
            }

            if (servido.anuncio.teste) {
                addView(badgeTeste(), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END))
            }

            ligarClique(servido)

            // Impressão após 1s de exibição — a view tem de continuar
            // anexada e visível (aproximação da viewability web 50%/1s).
            delay(1000)
            if (isAttachedToWindow && isShown && !impressaoEnviada) {
                impressaoEnviada = true
                cliente.impression(servido.impressionToken)
            }
        }
    }

    private fun mostrarPecas(pecas: PecasNativo, servido: ServeResultado, escopoDoAnuncio: CoroutineScope) {
        val paleta = cores ?: CoresNativo.doTema(context)
        val emLinha = forma == Forma.LINHA
        val margem = dp(12f)

        val cartao = LinearLayout(context).apply {
            orientation = if (emLinha) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(paleta.superficie)
                setStroke(dp(1f).coerceAtLeast(1), paleta.contorno)
                cornerRadius = dp(raioDp).toFloat()
            }
            clipToOutline = true
            if (emLinha) setPadding(margem, margem, margem, margem)
            contentDescription = listOfNotNull(ETIQUETA_PATROCINADO, pecas.titulo, pecas.anunciante).joinToString(". ")
        }

        pecas.imagem?.let { imagem ->
            val foto = FotoComRacio(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(paleta.contorno)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }

            if (emLinha) {
                val lado = dp(72f)
                foto.arredondar(dp(8f).toFloat())
                cartao.addView(foto, LinearLayout.LayoutParams(lado, lado).apply { marginEnd = margem })
            } else {
                // Uma fotografia mais alta do que 4:3 é recortada: é um cartão de lista.
                val racio = if (imagem.largura != null && imagem.altura != null) imagem.largura.toFloat() / imagem.altura else 1.91f
                foto.racio = racio.coerceIn(4f / 3f, 1.91f)
                cartao.addView(foto, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            }

            // Só depois de medida se sabe a largura da caixa — e com ela a
            // variante mais pequena que chegue.
            foto.post {
                escopoDoAnuncio.launch {
                    val bitmap = Imagens.carregar(imagem.urlPara(foto.width))
                    if (bitmap != null) foto.setImageBitmap(bitmap) else foto.visibility = GONE
                }
            }
        }

        val coluna = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            if (!emLinha) setPadding(margem, margem, margem, margem)
        }

        val cabecalho = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        if (pecas.anunciante != null) {
            pecas.logoUrl?.let { endereco ->
                val logo = ImageView(context).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    visibility = GONE
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    arredondar(dp(9f).toFloat())
                }
                cabecalho.addView(logo, LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginEnd = dp(6f) })
                escopoDoAnuncio.launch {
                    Imagens.carregar(endereco)?.let {
                        logo.setImageBitmap(it)
                        logo.visibility = VISIBLE
                    }
                }
            }
        }

        cabecalho.addView(
            texto(pecas.anunciante.orEmpty(), 12f, paleta.textoSecundario, linhas = 1),
            LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) },
        )
        cabecalho.addView(texto(ETIQUETA_PATROCINADO, 11f, paleta.textoSecundario, linhas = 1))
        coluna.addView(cabecalho, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        coluna.addView(
            texto(pecas.titulo, 15f, paleta.texto, linhas = 2, negrito = true),
            LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6f) },
        )

        pecas.descricao?.let {
            coluna.addView(
                texto(it, 13f, paleta.textoSecundario, linhas = if (emLinha) 1 else 2),
                LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) },
            )
        }

        pecas.cta?.let { cta ->
            val marca = rgbDeHex(pecas.corMarca)
            val usaMarca = marca != null && marcaTemContraste(marca, paleta.superficie and 0xFFFFFF)
            val fundo = if (usaMarca) (0xFF000000.toInt() or marca!!) else paleta.primaria
            val sobre = when {
                !usaMarca -> paleta.sobrePrimaria
                textoClaroSobre(marca!!) -> Color.WHITE
                else -> Color.BLACK
            }

            val botao = texto(cta.texto, 13f, sobre, linhas = 1, negrito = true).apply {
                background = GradientDrawable().apply {
                    setColor(fundo)
                    cornerRadius = dp(8f).toFloat()
                }
                setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
            }
            coluna.addView(
                botao,
                LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8f) },
            )
        }

        cartao.addView(
            coluna,
            if (emLinha) LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f) else LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
        )

        addView(cartao, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun texto(conteudo: String, tamanhoSp: Float, cor: Int, linhas: Int, negrito: Boolean = false): TextView =
        TextView(context).apply {
            text = conteudo
            setTextSize(TypedValue.COMPLEX_UNIT_SP, tamanhoSp)
            setTextColor(cor)
            maxLines = linhas
            ellipsize = TextUtils.TruncateAt.END
            val base = letra ?: typeface
            typeface = if (negrito) Typeface.create(base, Typeface.BOLD) else base
        }

    private fun ligarClique(servido: ServeResultado) {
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

    private fun dp(valor: Float): Int = (valor * resources.displayMetrics.density).roundToInt()

    private fun View.arredondar(raioPx: Float) {
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, raioPx)
            }
        }
        clipToOutline = true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        escopo?.cancel()
        escopo = null
    }

    /** Uma imagem com a altura tirada da largura — a caixa existe antes de a fotografia chegar. */
    private class FotoComRacio(context: Context) : ImageView(context) {
        var racio: Float = 0f

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (racio <= 0f) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }

            val largura = MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(largura, (largura / racio).roundToInt())
        }
    }

    companion object {
        /** A etiqueta obrigatória de um anúncio desenhado por peças. */
        const val ETIQUETA_PATROCINADO: String = "Patrocinado"
    }
}
