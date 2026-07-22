# Honga Ads — SDK Android (Kotlin)

SDK nativo Android da rede de publishers Honga Yetu: banner, interstitial e rewarded. Sem dependências além de `kotlinx-coroutines-android`.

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
    implementation("com.github.HongaYetu:honga-ads-android:0.1.0")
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

// Interstitial (ciclo load/show)
InterstitialAd.load("hy-unit-yyyy") { ad ->
    ad?.show(activity) // null = no-fill
}

// Rewarded — onReward só dispara após confirmação server-side.
RewardedAd.load("hy-unit-zzzz") { ad ->
    ad?.show(activity, onReward = { darRecompensa() })
}
```

## Comportamento

- **Impressões**: registadas após 1s de exibição (banner/interstitial); no rewarded, no fim da visualização mínima (15s), medida e validada pelo servidor.
- **Tokens de uso único**: cada anúncio mostrado consome os tokens — `load()` de novo para o próximo.
- **No-fill / falhas de rede**: nunca bloqueiam a app — o banner colapsa e o `load` devolve `null`.
- **Ambiente test**: com chaves `hy_test_` os criativos vêm marcados como teste e não geram custo nem receita.

## Build

```bash
./gradlew :honga-ads:assembleRelease
```
