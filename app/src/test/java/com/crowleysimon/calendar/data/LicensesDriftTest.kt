package com.crowleysimon.calendar.data

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class LicensesDriftTest {
    @Test
    fun allLibrariesInVersionCatalogAreCoveredByLicenses() {
        val candidates = listOf(
            File("gradle/libs.versions.toml"),
            File("../gradle/libs.versions.toml"),
        )
        val toml = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate gradle/libs.versions.toml from ${File(".").absolutePath}")

        val groupRegex = Regex("""group\s*=\s*"([^"]+)"""")
        val uncovered = toml.readLines()
            .mapNotNull { line -> groupRegex.find(line)?.groupValues?.get(1) }
            .distinct()
            .filterNot { Licenses.isCovered(it) }

        assertTrue("Uncovered library groups in libs.versions.toml: $uncovered", uncovered.isEmpty())
    }
}
