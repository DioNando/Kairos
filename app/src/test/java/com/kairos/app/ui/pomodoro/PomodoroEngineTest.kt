package com.kairos.app.ui.pomodoro

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Session cadrée par un bloc du Planning : le moteur tourne sur une horloge virtuelle (celle du
 * scheduler de test), ce qui permet de dérouler un bloc de 90 min en quelques millisecondes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PomodoroEngineTest {

    private class Harness(val test: TestScope) {
        val finished = mutableListOf<Pair<PomodoroPhase, Boolean>>()
        val logged = mutableListOf<Int>()
        val engine = PomodoroEngine(
            scope = test.backgroundScope,
            durations = { PomodoroDurations(focus = 25, shortBreak = 5, longBreak = 15, cyclesBeforeLongBreak = 4) },
            onPhaseFinished = { phase, ended -> finished += phase to ended },
            onFocusLogged = { _, seconds -> logged += seconds },
            now = { BASE + test.testScheduler.currentTime },
        )

        val now: Long get() = BASE + test.testScheduler.currentTime
        val state: PomodoroState get() = engine.state.value

        /** Démarre la phase courante et la laisse aller au bout. */
        fun runPhase() {
            engine.start()
            idle(state.remainingSeconds * 1000L + 600)
        }

        fun idle(ms: Long) {
            test.advanceTimeBy(ms)
            test.runCurrent()
        }

        fun minutes(): Int = state.totalSeconds / 60
    }

    @Test
    fun bloc_de_90_min_enchaine_trois_focus_puis_s_arrete() = runTest {
        val h = Harness(this)
        h.engine.setLinkedTask(42L)
        h.engine.startSessionUntil(h.now + 90 * MIN)
        runCurrent()
        assertTrue(h.state.isRunning)
        assertEquals(25, h.minutes())

        h.idle(25 * MIN + 600) // focus 1, déjà lancé
        assertEquals(PomodoroPhase.SHORT_BREAK, h.state.phase)
        h.runPhase() // pause
        assertEquals(PomodoroPhase.FOCUS, h.state.phase)
        h.runPhase() // focus 2
        h.runPhase() // pause
        assertEquals(25, h.minutes())
        h.runPhase() // focus 3 : il reste 5 min, pas la place d'une pause + d'un focus

        assertNull(h.engine.sessionEndAt.value)
        assertEquals(PomodoroPhase.FOCUS, h.state.phase)
        assertEquals(25, h.minutes()) // retour aux durées des réglages
        assertEquals(PomodoroPhase.FOCUS to true, h.finished.last())
        assertEquals(1, h.finished.count { it.second })
        assertEquals(listOf(25 * 60, 25 * 60, 25 * 60), h.logged)
    }

    @Test
    fun dernier_focus_raccourci_a_la_fin_du_bloc() = runTest {
        val h = Harness(this)
        h.engine.startSessionUntil(h.now + 40 * MIN)
        runCurrent()
        h.idle(25 * MIN + 600) // focus 1 : il reste 15 min
        assertEquals(PomodoroPhase.SHORT_BREAK, h.state.phase)
        h.runPhase() // pause : il reste 10 min
        assertEquals(PomodoroPhase.FOCUS, h.state.phase)
        // ~10 min (moins les quelques centaines de ms de latence du ticker à chaque fin de phase).
        assertTrue(h.state.totalSeconds in 590..600)
        assertNotNull(h.engine.sessionEndAt.value)
        h.runPhase()
        assertNull(h.engine.sessionEndAt.value)
        assertTrue(h.finished.last().second)
    }

    @Test
    fun focus_lance_en_retard_recale_sur_le_temps_restant() = runTest {
        val h = Harness(this)
        h.engine.startSessionUntil(h.now + 40 * MIN)
        runCurrent()
        h.idle(25 * MIN + 600)
        h.runPhase() // pause : il reste ~10 min
        h.idle(3 * MIN) // l'utilisateur traîne avant de relancer
        h.engine.start()
        runCurrent()
        assertEquals(6, h.minutes()) // ~6 min 59 s restantes, arrondi par défaut
        assertTrue(h.state.isRunning)
    }

    @Test
    fun reinitialiser_quitte_la_session_cadree() = runTest {
        val h = Harness(this)
        h.engine.startSessionUntil(h.now + 10 * MIN)
        runCurrent()
        assertEquals(10, h.minutes())
        h.engine.reset()
        assertNull(h.engine.sessionEndAt.value)
        assertEquals(25, h.minutes())
        assertEquals(false, h.state.isRunning)
    }

    @Test
    fun pomodoro_libre_inchange() = runTest {
        val h = Harness(this)
        h.engine.selectPhase(PomodoroPhase.FOCUS)
        h.runPhase()
        assertEquals(PomodoroPhase.SHORT_BREAK, h.state.phase)
        assertEquals(5, h.minutes())
        assertEquals(PomodoroPhase.FOCUS to false, h.finished.single())
    }

    private companion object {
        const val MIN = 60_000L
        const val BASE = 1_700_000_000_000L
    }
}
