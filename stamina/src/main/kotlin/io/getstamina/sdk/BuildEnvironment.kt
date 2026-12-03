// Environnement du build — docs/13-SPEC-SDK.md §13. Un build de test (debug, émulateur, piste de test du
// Play Store, recette) ne doit pas compter dans les chiffres : le serveur ne compte que `production`.
//
// Résolution, par priorité décroissante :
//   1. explicite   : StaminaConfig(environment = BuildConfig.FLAVOR)
//   2. build       : <meta-data android:name="io.getstamina.environment" android:value="${staminaEnvironment}" />
//   3. détection   : `simulator` (émulateur), `debug` (FLAG_DEBUGGABLE), sinon `production`
//
// Fonctions pures (aucun Context, aucun android.*) : testables en JVM simple.
package io.getstamina.sdk

internal object BuildEnvironment {
    /** Clé de la meta-data du manifeste de l'app (niveau 2). */
    const val META_ENVIRONMENT = "io.getstamina.environment"

    const val PRODUCTION = "production"
    const val DEBUG = "debug"
    const val SIMULATOR = "simulator"

    private val TOKEN = Regex("^[a-z0-9_-]{1,32}$")
    private val ALIASES = mapOf("prod" to PRODUCTION, "dev" to DEBUG, "development" to DEBUG)

    /**
     * Normalise une valeur des niveaux 1 et 2 : espaces retirés, minuscules, alias. Renvoie `null` :
     * - sans avertissement pour une valeur absente, vide ou une variable de build non résolue (`$(…)`,
     *   `${…}`) — cas normal d'un build qui ne règle rien ;
     * - avec un `warn` pour une valeur hors format.
     */
    fun normalize(raw: String?, source: String, warn: (String) -> Unit = Log::warn): String? {
        if (raw == null) return null
        val value = raw.trim().lowercase()
        if (value.isEmpty() || value.contains("$(") || value.contains("\${")) return null
        if (!TOKEN.matches(value)) {
            warn("environment ($source) : \"$raw\" hors format (a-z, 0-9, _ et -, 32 caractères max) — ignoré.")
            return null
        }
        return ALIASES[value] ?: value
    }

    /**
     * Valeur envoyée au serveur. `explicit` = option de `configure()`, `buildSetting` = meta-data du
     * manifeste, `detected` = détection automatique. Garde-fou : un `production` explicite ou de build est
     * ignoré quand la détection dit `debug` ou `simulator`.
     */
    fun resolve(explicit: String?, buildSetting: String?, detected: String, warn: (String) -> Unit = Log::warn): String {
        val developmentBuild = detected == DEBUG || detected == SIMULATOR
        val levels = listOf("configure" to explicit, "manifeste" to buildSetting)
        for ((source, raw) in levels) {
            val value = normalize(raw, source, warn) ?: continue
            if (value == PRODUCTION && developmentBuild) {
                warn("environment ($source) = production ignoré : ce build est détecté comme « $detected ».")
                continue
            }
            return value
        }
        return detected
    }
}
