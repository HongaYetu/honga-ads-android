package com.hongayetu.ads

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AdAsset(
    val tipo: String,
    val url: String,
    val largura: Int?,
    val altura: Int?,
    val textoTitulo: String?,
    val textoCta: String?,
)

data class Anuncio(
    val id: Long,
    val nome: String?,
    val teste: Boolean,
    val assets: List<AdAsset>,
    /**
     * As peças do anúncio (a chave `nativo` do `/serve`), para o desenhar com
     * componentes da app. `null` nos anúncios sem peças: vale o asset, como sempre.
     */
    val nativo: PecasNativo? = null,
)

data class ServeResultado(
    val anuncio: Anuncio,
    val impressionToken: String,
    val clickToken: String,
)

data class RewardResultado(
    val recompensa: Boolean,
    val motivo: String?,
    val teste: Boolean,
)

/**
 * Cliente HTTP interno (sem dependências além de coroutines). Todos os
 * métodos degradam em silêncio — uma falha de rede nunca rebenta a app
 * do publisher.
 */
internal class AdsClient(
    private val publisherId: String,
    private val apiKey: String,
    private val endpoint: String,
    private val deviceId: String,
) {

    /** Pede um anúncio. Devolve null em no-fill ou erro. */
    suspend fun serve(
        unitUid: String,
        slotWidth: Int? = null,
        slotHeight: Int? = null,
        aceitaNativo: Boolean = false,
    ): ServeResultado? {
        val corpo = JSONObject()
            .put("ad_unit_uid", unitUid)
            .put("device_id", deviceId)
            .apply {
                slotWidth?.let { put("slot_width", it) }
                slotHeight?.let { put("slot_height", it) }
                // Só segue quando é verdade: o banner, o interstitial e o
                // rewarded fazem exactamente o pedido de sempre.
                if (aceitaNativo) put("aceita_nativo", true)
            }

        val resposta = post("/serve", corpo) ?: return null

        if (resposta.optString("estado") != "ok") {
            return null
        }

        val data = resposta.optJSONObject("data") ?: return null
        val anuncioJson = data.optJSONObject("anuncio") ?: return null
        val tokens = data.optJSONObject("tokens") ?: return null

        val assetsJson = anuncioJson.optJSONArray("assets")
        val assets = buildList {
            for (i in 0 until (assetsJson?.length() ?: 0)) {
                val asset = assetsJson!!.optJSONObject(i) ?: continue
                add(
                    AdAsset(
                        tipo = asset.optString("tipo", "imagem"),
                        url = asset.optString("url"),
                        largura = asset.optInt("largura").takeIf { it > 0 },
                        altura = asset.optInt("altura").takeIf { it > 0 },
                        textoTitulo = asset.optString("texto_titulo").takeIf { it.isNotEmpty() },
                        textoCta = asset.optString("texto_cta").takeIf { it.isNotEmpty() },
                    ),
                )
            }
        }

        // Só quem pediu peças as lê. Com `aceita_nativo`, um anúncio por peças
        // pode vir sem assets; sem peças nem assets não há nada para mostrar.
        val nativo = if (aceitaNativo) pecasNativoDe(anuncioJson.optJSONObject("nativo")) else null

        if (assets.isEmpty() && nativo == null) {
            return null
        }

        return ServeResultado(
            anuncio = Anuncio(
                id = anuncioJson.optLong("id"),
                nome = anuncioJson.optString("nome").takeIf { it.isNotEmpty() },
                teste = anuncioJson.optBoolean("teste", false),
                assets = assets,
                nativo = nativo,
            ),
            impressionToken = tokens.optString("impression"),
            clickToken = tokens.optString("click"),
        )
    }

    /** Regista a impressão — chamar apenas quando o anúncio está visível. */
    suspend fun impression(token: String) {
        post("/impression", JSONObject().put("token", token).put("device_id", deviceId))
    }

    /** Regista o clique e devolve o destino do anunciante (ou null). */
    suspend fun click(token: String): String? {
        val resposta = post("/click", JSONObject().put("token", token).put("device_id", deviceId)) ?: return null

        return resposta.optJSONObject("data")?.optString("redirect_url")?.takeIf { it.isNotEmpty() }
    }

    /**
     * Confirmação server-side do rewarded — a recompensa só deve ser
     * atribuída quando `recompensa == true`.
     */
    suspend fun rewardConfirm(token: String): RewardResultado {
        val resposta = post("/reward-confirm", JSONObject().put("token", token).put("device_id", deviceId))
            ?: return RewardResultado(recompensa = false, motivo = "erro_rede", teste = false)

        return RewardResultado(
            recompensa = resposta.optBoolean("recompensa", false),
            motivo = resposta.optString("motivo").takeIf { it.isNotEmpty() },
            teste = resposta.optBoolean("teste", false),
        )
    }

    private suspend fun post(caminho: String, corpo: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val ligacao = URL(endpoint + caminho).openConnection() as HttpURLConnection
            ligacao.requestMethod = "POST"
            ligacao.connectTimeout = 8000
            ligacao.readTimeout = 8000
            ligacao.doOutput = true
            ligacao.setRequestProperty("Authorization", "Bearer $apiKey")
            ligacao.setRequestProperty("Content-Type", "application/json")
            ligacao.setRequestProperty("Accept", "application/json")

            ligacao.outputStream.use { it.write(corpo.toString().toByteArray()) }

            val stream = if (ligacao.responseCode in 200..299) ligacao.inputStream else ligacao.errorStream
            val texto = stream?.bufferedReader()?.use { it.readText() } ?: return@withContext null

            JSONObject(texto)
        } catch (e: Exception) {
            null
        }
    }
}
