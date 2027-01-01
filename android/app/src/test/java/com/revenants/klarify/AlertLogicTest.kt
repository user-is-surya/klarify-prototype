package com.revenants.klarify

import org.junit.Assert.*
import org.junit.Test

class AlertLogicTest {
    private fun state(seq: Long, uptime: Long, vararg h: Pair<String, Long>) = BoardState.parse(
        """{"input":"mic","connected":true,"uptime_ms":$uptime,"seq":$seq,"current":null,"history":[${
            h.joinToString(",") { """{"t_ms":${it.second},"sound":"${it.first}","level":"info","muted":false}""" }
        }],"muted":["doorbell"],"id":"ab","version":"2.0.0","mic_ok":true}""")

    @Test fun oldAlertsAreNotRepeatedOnFirstContact() =
        assertTrue(AlertLogic().onState(state(3, 90_000, "doorbell" to 1000L), 0).isEmpty())

    @Test fun anAlertHappeningDuringFirstContactIsShown() =
        assertEquals(1, AlertLogic().onState(state(1, 9000, "doorbell" to 8000L), 0).size)

    @Test fun eachAlertIsReportedOnceAndInOrder() {
        val l = AlertLogic()
        l.onState(state(1, 50_000, "doorbell" to 1000L), 0)
        val s = state(3, 60_000, "baby_cry" to 59_000L, "smoke_alarm" to 58_000L, "doorbell" to 1000L)
        assertEquals(listOf(Sound.SMOKE, Sound.BABY), l.onState(s, 1).map { it.sound })
        assertTrue(l.onState(s, 2).isEmpty())
    }

    @Test fun alertsStillArriveAfterTheBoardRestarts() {
        val l = AlertLogic()
        l.onState(state(7, 900_000), 0)
        assertEquals(1, l.onState(state(1, 5000, "doorbell" to 4000L), 1).size)
    }

    @Test fun offlineIsReportedOnceAfterTwentySecondsAndClears() {
        val l = AlertLogic()
        assertNull(l.link(99_000))
        l.onState(state(0, 1000), 100_000)
        assertNull(l.link(119_000))
        assertEquals(AlertLogic.Link.LOST, l.link(121_000))
        assertNull(l.link(125_000))
        l.onState(state(0, 9000), 126_000)
        assertEquals(AlertLogic.Link.BACK, l.link(126_001))
    }

    @Test fun sleepCanCrossMidnight() {
        assertTrue(Sleep.active(23 * 60, 22 * 60, 7 * 60)); assertTrue(Sleep.active(60, 22 * 60, 7 * 60))
        assertFalse(Sleep.active(12 * 60, 22 * 60, 7 * 60)); assertTrue(Sleep.active(14 * 60, 13 * 60, 15 * 60))
    }

    @Test fun onlyUnseenUrgentAlertsRepeat() {
        val a = Alert(1, Sound.SMOKE, Level.URGENT, 0, false, false)
        assertTrue(Repeat.due(a, 0, 30_000)); assertFalse(Repeat.due(a, 20_000, 30_000))
        assertFalse(Repeat.due(a.copy(acked = true), 0, 30_000)); assertFalse(Repeat.due(a.copy(level = Level.INFO), 0, 30_000))
        assertFalse(Repeat.due(a, 0, 600_000))
    }

    @Test fun historySurvivesSaving() {
        val a = listOf(Alert(5, Sound.BABY, Level.IMPORTANT, 9, true, false, true))
        assertEquals(a, Alert.list(org.json.JSONArray(a.map { it.json() }).toString()))
    }
}
