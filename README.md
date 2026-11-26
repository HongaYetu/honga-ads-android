# Honga Ads — SDK Android (Kotlin)

SDK nativo Android da rede de publishers Honga Yetu: banner, nativo, interstitial e rewarded. Sem dependências além de `kotlinx-coroutines-android`.

Documentação completa: [dev.honga.com/docs/honga-ads](https://dev.honga.com/docs/honga-ads).

## Instalação (JitPack)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        maven("https://jitpack.io")
    }
}

// build.gradle.kts (app)
dependencies {
    implementation("com.github.HongaYetu:honga-ads-android:0.2.0")
}
```

## Uso

```kotlin
// Application.onCreate — use uma chave hy_test_ durante a integração.
HongaAds.initialize(
    context = this,
    publisherId = "hy-pub-xxxxxxxx",
    apiKey = "hy_live_xxxx|secret",
)

// Banner
val banner = HongaAdsBannerView(context)
banner.loadAd("hy-unit-xxxxxxxx")
container.addView(banner)

// Nativo (desde a 0.2.0) — desenhado por peças, para listas e conteúdo
val nativo = HongaAdsNativeView(context)
nativo.forma = HongaAdsNativeView.Forma.LINHA // por omissão DESTAQUE
nativo.loadAd("hy-unit-xxxxxxxx")
lista.addView(nativo)

// Interstitial (ciclo load/show)
InterstitialAd.load("hy-unit-yyyy") { ad ->
    ad?.show(activity) // null = no-fill
}

// Rewarded — onReward só dispara após confirmação server-side.
RewardedAd.load("hy-unit-zzzz") { ad ->
    ad?.show(activity, onReward = { darRecompensa() })
}
```

## Anúncio nativo (desde a 0.2.0)

O `HongaAdsNativeView` desenha o anúncio com as suas **peças** (fotografia sem texto, título, descrição, botão, logótipo e anunciante) e a etiqueta «Patrocinado», em vez de uma imagem pronta.

- Usa as cores do tema da app (`colorBackground`, `textColorPrimary`, `textColorSecondary`, `colorAccent`), no claro e no escuro. Para dizer as tuas: `nativo.cores = CoresNativo(...)`; a letra: `nativo.letra = typeface`; os cantos: `nativo.raioDp`.
- É plano: sem gradientes nem sombras. A fotografia é recortada à caixa e pede-se na largura mais pequena que chegue.
- A cor da marca só entra no botão, e só quando tem contraste (3:1) com a superfície; senão usa-se a `primaria`.
- Um anúncio sem peças sai como imagem pronta, como no banner. No-fill colapsa a view.
- A etiqueta «Patrocinado» é obrigatória e não tem opção para a esconder.
- A impressão e o clique são os do banner.

O banner, o interstitial e o rewarded não mudam: continuam com a imagem ou o vídeo prontos.

## Comportamento

- **Impressões**: registadas após 1s de exibição (banner/interstitial); no rewarded, no fim da visualização mínima (15s), medida e validada pelo servidor.
- **Tokens de uso único**: cada anúncio mostrado consome os tokens — `load()` de novo para o próximo.
- **No-fill / falhas de rede**: nunca bloqueiam a app — o banner colapsa e o `load` devolve `null`.
- **Ambiente test**: com chaves `hy_test_` os criativos vêm marcados como teste e não geram custo nem receita.

## Build

```bash
./gradlew :honga-ads:assembleRelease
```
