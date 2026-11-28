package dev.pi.jetbrains.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class JcefCompatibilityTest {
    @Test
    fun `appends the elevation flag to an empty argument list`() {
        assertEquals("--do-not-de-elevate", JcefCompatibility.mergeExtraArguments(null, listOf("--do-not-de-elevate")))
        assertEquals("--do-not-de-elevate", JcefCompatibility.mergeExtraArguments("", listOf("--do-not-de-elevate")))
    }

    @Test
    fun `keeps the arguments already configured in the VM options`() {
        assertEquals(
            "--disable-gpu-compositing,--do-not-de-elevate",
            JcefCompatibility.mergeExtraArguments("--disable-gpu-compositing", listOf("--do-not-de-elevate")),
        )
    }

    @Test
    fun `does not duplicate arguments that are already present`() {
        assertEquals(
            "--disable-gpu-compositing,--do-not-de-elevate",
            JcefCompatibility.mergeExtraArguments(
                "--disable-gpu-compositing, --do-not-de-elevate",
                listOf("--disable-gpu-compositing", "--do-not-de-elevate"),
            ),
        )
    }

    @Test
    fun `repeated merges stay idempotent`() {
        val once = JcefCompatibility.mergeExtraArguments(null, listOf("--do-not-de-elevate"))
        val twice = JcefCompatibility.mergeExtraArguments(
            once,
            listOf("--do-not-de-elevate", "--do-not-de-elevate"),
        )

        assertEquals(once, twice)
    }

    @Test
    fun `drops empty entries and surrounding whitespace`() {
        assertEquals(
            "--disable-gpu-compositing,--do-not-de-elevate",
            JcefCompatibility.mergeExtraArguments(" ,--disable-gpu-compositing, ", listOf("--do-not-de-elevate")),
        )
    }
}
