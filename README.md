# stamina-android — SDK d'attribution STAMINA pour Android (Kotlin)

Une ligne à intégrer (ou zéro), zéro dépendance réseau imposée, rien à brancher : install attribué
(Install Referrer Play Store, liens de tracking via matching), GAID, sessions, revenu par source
d'acquisition. Même comportement que les SDK STAMINA iOS, React Native et Flutter (spécification et suite de conformité communes).

## Installation

```kotlin
// settings.gradle.kts — JitPack (tant que Maven Central n'est pas publié)
dependencyResolutionManagement { repositories { maven("https://jitpack.io") } }

// app/build.gradle.kts
implementation("com.github.BeNiiX:stamina-android:v1.0.0")   // Maven Central à venir : io.getstamina:stamina-android:1.0.0
```

minSdk 24. Dépendances : `installreferrer`, `play-services-ads-identifier`, `kotlinx-coroutines`,
`androidx.startup`. Permissions `INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID` fusionnées automatiquement.

## Usage

**Zéro ligne de code** — dans `AndroidManifest.xml` :

```xml
<application>
    <meta-data android:name="io.getstamina.API_KEY" android:value="stam_android_live_…" />
</application>
```

**Ou une ligne** — dans `Application.onCreate()` (permet de passer un `deviceUserId`) :

```kotlin
Stamina.configure(this, "stam_android_live_…")
```

Puis :

```kotlin
Stamina.sendEvent("login")
Stamina.sendEvent("purchase", params = mapOf("revenue" to 9.99, "currency" to "EUR"))
Stamina.sendEvent("custom", subtype = "level_complete", params = mapOf("level" to 5))
Stamina.trackOnboardingStep("choose_goal", step = 2)   // nom STABLE en snake_case
val attribution = Stamina.attribution()                  // suspend
```

### RevenueCat (obligatoire pour le revenu)

Le SDK n'importe pas RevenueCat : passez-lui un pont de 4 méthodes autour de `Purchases.sharedInstance`,
**après** `Purchases.configure`, et à chaque `logIn` / `logOut` de l'app :

```kotlin
object RevenueCatBridge : StaminaPurchasesBridge {
    override suspend fun isAnonymous() = Purchases.sharedInstance.isAnonymous
    override suspend fun appUserID() = Purchases.sharedInstance.appUserID
    override suspend fun logIn(appUserID: String) { Purchases.sharedInstance.awaitLogIn(appUserID) }
    override suspend fun setAttributes(attributes: Map<String, String>) { Purchases.sharedInstance.setAttributes(attributes) }
}

Stamina.linkRevenueCat(RevenueCatBridge)   // suspend
```

### GAID : rien à faire

Le GAID part avec l'install si le suivi n'est pas limité ; s'il n'était pas disponible à ce moment-là,
le SDK le relit au retour au premier plan et le rattache à l'install, une seule fois.

### Environnement : garder les builds de test hors des chiffres

Le SDK envoie l'environnement du build avec l'install, chaque lot d'événements et chaque `identify` ; le
dashboard ne compte que `production`. Sans rien régler, il est détecté : `simulator` (émulateur), `debug`
(build débogable), sinon `production`.

**Une piste de test du Play Store (interne, fermée, ouverte) est un build release signé par Google : rien ne
la distingue de la production sur l'appareil.** Pour la sortir des chiffres, comme un build de recette,
déclarez l'environnement, de préférence dans le build :

```kotlin
// app/build.gradle.kts — par buildType…
android {
    defaultConfig { manifestPlaceholders["staminaEnvironment"] = "production" }
    buildTypes {
        getByName("debug") { manifestPlaceholders["staminaEnvironment"] = "debug" }
        create("staging") { manifestPlaceholders["staminaEnvironment"] = "staging" }
    }
    // … ou par flavor (ex. la variante envoyée sur la piste de test interne)
    productFlavors {
        create("internal") { manifestPlaceholders["staminaEnvironment"] = "internal" }
        create("store") { manifestPlaceholders["staminaEnvironment"] = "production" }
    }
}
```

```xml
<application>
    <meta-data android:name="io.getstamina.environment" android:value="${staminaEnvironment}" />
</application>
```

Ou dans le code, qui l'emporte sur le manifeste :

```kotlin
Stamina.configure(this, StaminaConfig(apiKey = "stam_android_live_…", environment = BuildConfig.FLAVOR))
```

Valeur : un jeton `[a-z0-9_-]`, 32 caractères au plus, après retrait des espaces et passage en minuscules.
`prod` vaut `production`, `dev` et `development` valent `debug`. Toute autre valeur (`staging`, `internal`,
`qa`…) compte comme un build de test. Une valeur hors format est ignorée avec un avertissement `STAMINA` dans
Logcat ; une valeur vide ou un placeholder non résolu (`${…}`) est ignoré en silence. Dans les deux cas le SDK
passe au niveau suivant (code → manifeste → détection).

Garde-fou : un build débogable ou sur émulateur ne peut pas se déclarer `production` : la valeur est ignorée
avec un avertissement et le SDK passe au niveau suivant (au bout, la valeur détectée `debug` ou `simulator`). `Stamina.deviceInfo()["environment"]` donne la valeur retenue.

## API

| Méthode | Rôle |
|---|---|
| `configure(context, apiKey, …)` / `configure(context, StaminaConfig)` | Init non bloquante, idempotente ; `environment` facultatif |
| `deviceUserId()` | Id anonyme persisté (à partager avec RevenueCat) |
| `sendEvent(name, subtype?, params?)` | Événement ; `revenue`/`price` + `currency` pour le revenu |
| `trackOnboardingStep(step, stepIndex?, params?)` | Étape d'onboarding typée |
| `setCustomerUserId(id)` | Id interne (opaque/hashé), retry automatique |
| `linkRevenueCat(bridge)` | Identité partagée RevenueCat |
| `attribution()` / `refreshAttribution()` | Attribution de l'install |
| `syncAdvertisingId()` / `trackingStatus` | GAID (facultatif) |
| `sendTestEvent()` / `deviceInfo()` | Diagnostic |
| `flush()` / `clearData()` / `destroy()` | File, reset complet, arrêt |
| `isInitialized` / `isDisabled` | État (kill-switch si la clé est rejetée) |

Les appels non bloquants s'exécutent sur un thread unique du SDK, dans l'ordre d'appel.

## Comportement (identique aux autres SDK STAMINA)

Install envoyé une fois (retry 30 s / 2 min / 10 min) · file persistée 500 événements, lots de 100,
timer 20 s, backoff 30 s → 5 min · sessions automatiques via `ActivityLifecycleCallbacks` (nouvelle
session après 30 min d'arrière-plan, `session_end` avec durée) · kill-switch uniquement sur 401/403 JSON
du serveur · repli d'adresse `api.getstamina.io` → `stamina-tracker.stamina.workers.dev` · stockage
`SharedPreferences` `io.getstamina.sdk` (mêmes clés que le SDK React Native : un appareil qui change de
SDK garde son identité).

## Développement

```bash
scripts/test.sh    # serveur de conformité + ./gradlew :stamina:testDebugUnitTest (Robolectric, JDK d'Android Studio)
```

Tests : 14 unitaires (`EventsTest`, `BuildEnvironmentTest`) + 17 tests de conformité (`ConformanceTest`,
scénarios S1 à S10, faux signaux, vrai cycle de vie d'activité Robolectric). Si le port 4999 est déjà pris
par un autre serveur de conformité : `CONFORMANCE_PORT=5471 scripts/test.sh`. L'Install Referrer réel n'existe que pour une installation faite
par le Play Store (piste de test interne) : un APK sideloadé donne `null`.

## Licence

MIT — voir `LICENSE`.
