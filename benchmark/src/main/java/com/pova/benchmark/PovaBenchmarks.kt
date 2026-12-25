package com.pova.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private val targetApp: String
    get() = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.pova.ui"

private fun MacrobenchmarkScope.openHome() {
    startActivityAndWait()
    device.wait(Until.hasObject(By.desc("Home")), 15_000)
}

/** Install at least one add-on first: an empty Home has nothing to scroll. */
private fun MacrobenchmarkScope.scrollHome() {
    val home = device.findObject(By.scrollable(true)) ?: return
    home.setGestureMargin(device.displayWidth / 5)
    repeat(3) {
        home.fling(Direction.DOWN)
        device.waitForIdle()
    }
    home.fling(Direction.UP)
    device.waitForIdle()
}

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test fun generate() = rule.collect(packageName = targetApp, includeInStartupProfile = true) {
        openHome()
        scrollHome()
        listOf("Search", "Live", "Library", "Settings", "Home").forEach { tab ->
            // Live is only there with a playlist.
            device.findObject(By.desc(tab))?.click() ?: return@forEach
            device.waitForIdle()
            if (tab == "Live") scrollHome()
        }
    }
}

@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test fun coldStartWithoutProfile() = start(CompilationMode.None())
    @Test fun coldStartWithProfile() = start(CompilationMode.Partial())

    private fun start(mode: CompilationMode) = rule.measureRepeated(
        packageName = targetApp,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = mode,
        startupMode = StartupMode.COLD,
        iterations = 8,
        setupBlock = { pressHome() },
    ) { startActivityAndWait() }
}

@RunWith(AndroidJUnit4::class)
class HomeScrollBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test fun scrollFrames() = rule.measureRepeated(
        packageName = targetApp,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM,
        iterations = 6,
        setupBlock = { openHome() },
    ) { scrollHome() }
}

/** Add a playlist first (Settings, Sources, TV playlists): without one there is no Live page. */
@RunWith(AndroidJUnit4::class)
class LiveScrollBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test fun scrollFrames() = rule.measureRepeated(
        packageName = targetApp,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(),
        startupMode = StartupMode.WARM,
        iterations = 6,
        setupBlock = {
            openHome()
            checkNotNull(device.findObject(By.desc("Live"))) { "Add a playlist first" }.click()
            device.waitForIdle()
        },
    ) { scrollHome() }
}
