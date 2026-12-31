package com.salik.agent

import androidx.compose.ui.graphics.Color
import com.salik.agent.ui.components.RobotMood
import com.salik.agent.ui.components.RobotState
import com.salik.agent.ui.components.SalikMoodController
import com.salik.agent.ui.components.resolveMoodPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SalikRobotTest {

    @Test
    fun allElevenRobotStatesExistAndMatchRobotMood() {
        assertEquals(11, RobotState.entries.size)
        assertEquals(11, RobotMood.entries.size)
        assertEquals(
            RobotState.entries.toSet(),
            RobotMood.entries.map { it.toRobotState() }.toSet()
        )
    }

    @Test
    fun moodPalettesMatchVideoVerifiedColors() {
        val defaultPrimary = Color(0xFF8474F6)
        val defaultSecondary = Color(0xFF38BDF8)

        val angry = resolveMoodPalette(RobotState.ANGRY_POKE, defaultPrimary, defaultSecondary)
        assertEquals(Color(0xFFF97316), angry.rimStart)
        assertEquals(Color(0xFFEF4444), angry.rimEnd)

        val success = resolveMoodPalette(RobotState.SUCCESS, defaultPrimary, defaultSecondary)
        assertEquals(Color(0xFF22C55E), success.rimStart)
        assertEquals(Color(0xFF15803D), success.rimEnd)

        val petted = resolveMoodPalette(RobotState.PETTED_HAPPY, defaultPrimary, defaultSecondary)
        assertEquals(Color(0xFFF472B6), petted.rimStart)
        assertEquals(Color(0xFF34D399), petted.rimEnd)

        val approval = resolveMoodPalette(RobotState.WAITING_APPROVAL, defaultPrimary, defaultSecondary)
        assertEquals(Color(0xFFF59E0B), approval.rimStart)

        val idle = resolveMoodPalette(RobotState.IDLE, defaultPrimary, defaultSecondary)
        assertEquals(defaultPrimary, idle.rimStart)
        assertEquals(defaultSecondary, idle.rimEnd)
    }

    @Test
    fun moodControllerSyncsStateAndClampsLookTarget() {
        SalikMoodController.setState(RobotState.PETTED_HAPPY)
        assertEquals(RobotState.PETTED_HAPPY, SalikMoodController.state.value)

        SalikMoodController.updateLookTarget(2.5f, -3.0f)
        assertTrue(SalikMoodController.hasExternalLook.value)
        assertEquals(1f, SalikMoodController.lookTarget.value.x, 0.001f)
        assertEquals(-1f, SalikMoodController.lookTarget.value.y, 0.001f)

        SalikMoodController.clearLookTarget()
        assertFalse(SalikMoodController.hasExternalLook.value)
        assertEquals(0f, SalikMoodController.lookTarget.value.x, 0.001f)
        assertEquals(0f, SalikMoodController.lookTarget.value.y, 0.001f)

        SalikMoodController.setState(RobotState.IDLE)
    }
}
