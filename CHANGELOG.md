# Changelog

## 1.1.0 — 2026-11-06

- `extras.environment` envoyé avec l'install : `production`, `debug` (build débogable) ou `simulator`. Le
  dashboard ne compte que la production.
- Environnement du build déclarable (spécification §13), pour sortir aussi les builds de recette et les
  pistes de test du Play Store, que rien ne distingue de la production sur l'appareil :
  - `StaminaConfig(environment = …)` et `Stamina.configure(context, apiKey, environment = …)`
    (ex. `BuildConfig.FLAVOR`) ;
  - sinon meta-data `io.getstamina.environment` du manifeste de l'app, alimentée par `manifestPlaceholders`
    par `buildType` ou `flavor` ;
  - sinon détection automatique (inchangée).
- Valeur normalisée (espaces retirés, minuscules ; `prod` → `production`, `dev` / `development` → `debug`) ;
  une valeur hors format `[a-z0-9_-]{1,32}` est ignorée avec un avertissement `STAMINA` ; une valeur vide ou
  un placeholder non résolu (`${…}`) est ignoré en silence. Garde-fou (avec avertissement, puis niveau suivant) : un build débogable ou sur émulateur ne peut pas se déclarer `production`.
- `environment` envoyé au premier niveau de chaque `POST /v1/sdk/events` et `POST /v1/sdk/identify` (en plus de
  l'install) : un appareil installé avec un ancien SDK est reclassé dès son premier lot. Recalculé à chaque
  `configure()`, jamais persisté. `deviceInfo()` renvoie la valeur résolue.

## 1.0.0 — 2026-09-21

Première version publique.

- Install attribué : Install Referrer Play Store, GAID (Limit Ad Tracking respecté), Android ID, UA WebView, modèle.
- GAID rattaché à l'install après coup s'il n'était pas disponible au premier lancement.
- Sessions automatiques (30 min) via `ActivityLifecycleCallbacks`, file d'événements persistée (500, lots de 100, backoff), install envoyé une fois avec retry.
- Kill-switch sur clé rejetée (401/403 JSON), repli d'adresse. Aucune dépendance réseau imposée (HttpURLConnection).
- Démarrage sans code : `<meta-data android:name="io.getstamina.API_KEY" …/>` (androidx.startup).
- Pont RevenueCat sans dépendance (`StaminaPurchasesBridge`).
- Conforme à la spécification commune des SDK STAMINA (9 scénarios de conformité).
