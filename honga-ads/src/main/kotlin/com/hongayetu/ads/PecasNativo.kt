package com.hongayetu.ads

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * As peças de um anúncio — a chave `nativo` do `/serve`.
 *
 * O servidor manda a fotografia **sem texto**, o título, a descrição, o botão,
 * o logótipo e a cor da marca, e a app desenha o anúncio com os seus próprios
 * componentes, com a etiqueta «Patrocinado».
 *
 * Só o [titulo] é garantido. Um campo em falta dá um cartão mais pobre, nunca
 * um erro.
 */
data class PecasNativo(
    val titulo: String,
    val descricao: String?,
    val cta: CtaNativo?,
    val imagem: ImagemNativo?,
    val logoUrl: String?,
    val anunciante: String?,
    /** `#RRGGBB`. Só entra no botão ou num filete, e só quando tem contraste. */
    val corMarca: String?,
)

/**
 * O botão. O [texto] já vem em português e é o que se mostra; o [codigo] é de
 * uma lista fechada (`saber_mais`, `comprar`, …) e serve, quando muito, para
 * escolher um ícone — nunca para traduzir.
 */
data class CtaNativo(
    val codigo: String?,
    val texto: String,
)

data class VarianteImagemNativo(
    val largura: Int,
    val url: String,
)

/** A fotografia sem texto por cima. As [variantes] vêm por ordem crescente de largura. */
data class ImagemNativo(
    val url: String,
    val largura: Int?,
    val altura: Int?,
    val variantes: List<VarianteImagemNativo>,
) {
    /**
     * O endereço a pedir para uma caixa com [larguraPx] píxeis de largura: a
     * variante mais pequena que chegue. Nenhuma chega → a maior que houver.
     */
    fun urlPara(larguraPx: Int): String {
        val candidatas = buildList {
            addAll(variantes)
            if (largura != null) add(VarianteImagemNativo(largura, url))
        }.sortedBy { it.largura }

        if (candidatas.isEmpty() || larguraPx <= 0) return url

        return candidatas.firstOrNull { it.largura >= larguraPx }?.url ?: candidatas.last().url
    }
}

private fun JSONObject.texto(chave: String): String? {
    if (isNull(chave)) return null
    val valor = opt(chave) as? String ?: return null

    return valor.trim().takeIf { it.isNotEmpty() }
}

private fun JSONObject.endereco(chave: String): String? =
    texto(chave)?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

/**
 * Lê a chave `nativo`. Devolve `null` — «desenha como hoje» — quando a chave
 * não veio, veio a `null` ou não traz título. Cada peça lê-se à parte: uma
 * `imagem` com forma inesperada perde a fotografia, não o título e o botão.
 */
internal fun pecasNativoDe(json: JSONObject?): PecasNativo? {
    if (json == null) return null
    val titulo = json.texto("titulo") ?: return null

    val cta = json.optJSONObject("cta")?.let { c ->
        // Um botão sem texto não se desenha: o código não se traduz no cliente.
        c.texto("texto")?.let { CtaNativo(c.texto("codigo"), it) }
    }

    val imagem = json.optJSONObject("imagem")?.let { i ->
        val variantes = buildList {
            val lista = i.optJSONArray("variantes")
            for (n in 0 until (lista?.length() ?: 0)) {
                val v = lista!!.optJSONObject(n) ?: continue
                val url = v.endereco("url") ?: continue
                val largura = v.optInt("largura").takeIf { it > 0 } ?: continue
                add(VarianteImagemNativo(largura, url))
            }
        }.sortedBy { it.largura }

        val url = i.endereco("url") ?: variantes.lastOrNull()?.url ?: return@let null

        ImagemNativo(
            url = url,
            largura = i.optInt("largura").takeIf { it > 0 },
            altura = i.optInt("altura").takeIf { it > 0 },
            variantes = variantes,
        )
    }

    return PecasNativo(
        titulo = titulo,
        descricao = json.texto("descricao"),
        cta = cta,
        imagem = imagem,
        logoUrl = json.endereco("logo_url"),
        anunciante = json.texto("anunciante"),
        corMarca = json.texto("cor_marca")?.takeIf { rgbDeHex(it) != null },
    )
}

/** `#RGB` ou `#RRGGBB` (com ou sem cardinal) → `0xRRGGBB`. `null` se não for uma cor. */
internal fun rgbDeHex(hex: String?): Int? {
    val limpo = hex?.trim()?.removePrefix("#") ?: return null
    val seis = when (limpo.length) {
        3 -> limpo.map { "$it$it" }.joinToString("")
        6 -> limpo
        else -> return null
    }

    return seis.toIntOrNull(16)
}

/** Luminância relativa (WCAG 2) de uma cor `0xRRGGBB`. */
internal fun luminanciaDe(rgb: Int): Double {
    fun canal(v: Int): Double {
        val c = v / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    return 0.2126 * canal((rgb shr 16) and 0xFF) + 0.7152 * canal((rgb shr 8) and 0xFF) + 0.0722 * canal(rgb and 0xFF)
}

/** Rácio de contraste (WCAG 2) entre duas cores `0xRRGGBB` — de 1 a 21. */
internal fun contrasteEntre(a: Int, b: Int): Double {
    val la = luminanciaDe(a)
    val lb = luminanciaDe(b)

    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/**
 * O mínimo para a cor da marca servir de botão sobre a superfície da app: 3:1,
 * o que as WCAG pedem a um componente de interface. Abaixo disso usa-se a cor
 * primária da app.
 */
internal fun marcaTemContraste(marcaRgb: Int, superficieRgb: Int): Boolean =
    contrasteEntre(marcaRgb, superficieRgb) >= 3.0

/** Texto por cima de um fundo `0xRRGGBB`: branco ou preto, o que se ler melhor. */
internal fun textoClaroSobre(fundoRgb: Int): Boolean =
    contrasteEntre(0xFFFFFF, fundoRgb) >= contrasteEntre(0x000000, fundoRgb)
