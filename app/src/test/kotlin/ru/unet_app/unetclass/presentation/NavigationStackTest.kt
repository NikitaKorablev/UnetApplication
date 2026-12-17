package ru.unet_app.unetclass.presentation

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationStackTest {
    private lateinit var results: File

    @Before
    fun setUp() {
        results = Files.createTempDirectory("result-stack").toFile()
    }

    @After
    fun tearDown() {
        results.deleteRecursively()
    }

    @Test
    fun restoredStackDropsFullscreenAndKeepsExistingResult() {
        val stack = mutableListOf(
            encode("home"),
            encode("result", results.absolutePath),
            encode("fullscreen", "${results.absolutePath}/united_mask.png", "Объединённая маска"),
        )

        restoreResultStack(stack)

        assertEquals(listOf("home", "result"), stack.map { decode(it).first() })
        assertEquals(results.absolutePath, decode(stack.last()).getOrNull(1))
    }

    @Test
    fun missingResultFallsBackToHome() {
        val removed = File(results, "removed")
        val stack = mutableListOf(
            encode("home"),
            encode("result", removed.absolutePath),
            encode("fullscreen", "${removed.absolutePath}/united_mask.png", "Маска"),
        )

        restoreResultStack(stack)

        assertEquals(listOf("home"), stack.map { decode(it).first() })
    }

    @Test
    fun emptyOrBrokenStackAlwaysHasHome() {
        val stack = mutableListOf(encode("fullscreen", "/missing.png", "Маска"))
        restoreResultStack(stack)
        assertEquals(listOf("home"), stack.map { decode(it).first() })

        val empty = mutableListOf<String>()
        restoreResultStack(empty)
        assertEquals(listOf("home"), empty.map { decode(it).first() })
    }
}
