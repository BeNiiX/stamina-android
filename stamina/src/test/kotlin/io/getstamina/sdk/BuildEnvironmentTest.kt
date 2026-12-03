// Résolution de l'environnement du build (docs/13-SPEC-SDK.md §13) — fonctions pures, JVM simple.
package io.getstamina.sdk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildEnvironmentTest {
    private val warnings = mutableListOf<String>()
    private val warn: (String) -> Unit = { warnings.add(it) }

    private fun normalize(raw: String?) = BuildEnvironment.normalize(raw, "test", warn)
    private fun resolve(explicit: String?, build: String?, detected: String) = BuildEnvironment.resolve(explicit, build, detected, warn)

    @Test fun normalize_trimsAndLowercases() {
        assertEquals("staging", normalize(" Staging "))
        assertEquals("qa-2_b", normalize("\tQA-2_b\n"))
        assertEquals("testflight", normalize("TestFlight"))
        assertEquals("a".repeat(32), normalize("A".repeat(32)))
        assertTrue(warnings.isEmpty())
    }

    @Test fun normalize_aliases() {
        assertEquals("production", normalize("prod"))
        assertEquals("production", normalize(" PROD "))
        assertEquals("debug", normalize("dev"))
        assertEquals("debug", normalize("Development"))
        assertEquals("production", normalize("production"))
        assertTrue(warnings.isEmpty())
    }

    @Test fun normalize_nullIsSilent() {
        assertNull(normalize(null))
        assertTrue(warnings.isEmpty())
    }

    @Test fun normalize_unsetIsSilent() {
        for (unset in listOf("", "   ", "\$(STAMINA_ENVIRONMENT)", "\${staminaEnvironment}", " \${env} ")) {
            assertNull("\"$unset\"", normalize(unset))
        }
        assertTrue("aucun warn : $warnings", warnings.isEmpty())
    }

    @Test fun normalize_outOfFormatIgnoredWithOneWarning() {
        val invalid = listOf("pré prod!", "pre prod", "a".repeat(33), "prod.eu", "été")
        for (bad in invalid) {
            warnings.clear()
            assertNull("\"$bad\"", normalize(bad))
            assertEquals("un warn pour \"$bad\"", 1, warnings.size)
        }
    }

    @Test fun resolve_priority() {
        assertEquals("staging", resolve("staging", "internal", "production"))
        assertEquals("internal", resolve(null, "internal", "production"))
        assertEquals("production", resolve(null, null, "production"))
        assertEquals("debug", resolve(null, null, "debug"))
        assertEquals("simulator", resolve(null, null, "simulator"))
        assertTrue(warnings.isEmpty())
    }

    @Test fun resolve_invalidFallsToNextLevel() {
        assertEquals("internal", resolve("pré prod!", " Internal ", "production"))
        assertEquals("production", resolve("", "\${staminaEnvironment}", "production"))
        assertEquals("debug", resolve("\$(STAMINA_ENVIRONMENT)", null, "debug"))
        assertEquals("seul « pré prod! » avertit : $warnings", 1, warnings.size)
    }

    @Test fun resolve_testValuesAllowedOnAnyBuild() {
        assertEquals("staging", resolve("staging", null, "debug"))
        assertEquals("qa", resolve(null, "qa", "simulator"))
        assertEquals("debug", resolve("dev", null, "production"))
        assertEquals("simulator", resolve("simulator", null, "production"))
    }

    @Test fun resolve_guardProductionOnDevelopmentBuild() {
        for (detected in listOf("debug", "simulator")) {
            warnings.clear()
            assertEquals(detected, resolve("production", null, detected))
            assertEquals(detected, resolve("prod", null, detected))
            assertEquals(detected, resolve(null, "production", detected))
            assertEquals(detected, resolve("production", "prod", detected))
            assertEquals("5 warns", 5, warnings.size)
            // production explicite refusé : on passe au niveau suivant, qui peut être une valeur de test
            assertEquals("staging", resolve("production", "staging", detected))
        }
        warnings.clear()
        assertEquals("production", resolve("production", null, "production"))
        assertEquals("production", resolve("staging-typo!", "prod", "production"))
        assertEquals(1, warnings.size)
    }
}
