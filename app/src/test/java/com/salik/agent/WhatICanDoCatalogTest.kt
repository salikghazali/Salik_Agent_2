package com.salik.agent

import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.explore.TemplateCategory
import com.salik.agent.ui.explore.WhatICanDoCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatICanDoCatalogTest {

    @Test
    fun catalogHasExact7CategoriesAnd52Templates() {
        assertEquals(7, TemplateCategory.entries.size)
        assertEquals(52, WhatICanDoCatalog.templates.size)

        assertEquals(12, WhatICanDoCatalog.byCategory(TemplateCategory.LIFESTYLE_SHOPPING).size)
        assertEquals(6, WhatICanDoCatalog.byCategory(TemplateCategory.FLOATING_WINDOW).size)
        assertEquals(9, WhatICanDoCatalog.byCategory(TemplateCategory.NEWS_RESEARCH).size)
        assertEquals(8, WhatICanDoCatalog.byCategory(TemplateCategory.COMMUNICATION).size)
        assertEquals(9, WhatICanDoCatalog.byCategory(TemplateCategory.SCHEDULE_NOTES).size)
        assertEquals(5, WhatICanDoCatalog.byCategory(TemplateCategory.NUTRITION_EXERCISE).size)
        assertEquals(3, WhatICanDoCatalog.byCategory(TemplateCategory.PHONE_MANAGEMENT).size)
    }

    @Test
    fun allTemplateIdsAreUniqueAndTrilingualFieldsNonBlank() {
        val ids = WhatICanDoCatalog.templates.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        WhatICanDoCatalog.templates.forEach { tpl ->
            AppLanguage.entries.forEach { lang ->
                assertTrue("Blank title for ${tpl.id} in $lang", tpl.title(lang).isNotBlank())
                assertTrue("Blank description for ${tpl.id} in $lang", tpl.description(lang).isNotBlank())
                assertTrue("Blank prompt for ${tpl.id} in $lang", tpl.prompt(lang).isNotBlank())

                val combined = "${tpl.title(lang)} ${tpl.description(lang)} ${tpl.prompt(lang)}"
                assertFalse(
                    "Found stray FoneClaw branding in ${tpl.id} ($lang)",
                    combined.contains("foneclaw", ignoreCase = true)
                )
            }
        }
    }

    @Test
    fun keyPdfAskFirstAndSafetyConstraintsAreEnforced() {
        fun promptEn(id: String): String =
            WhatICanDoCatalog.templates.firstOrNull { it.id == id }
                ?.promptEn
                .also { assertNotNull("Missing template $id", it) }
                .orEmpty()

        // Do Not Disturb (Page 2)
        val dnd = promptEn("phone_dnd_on")
        assertTrue(dnd.contains("existing exceptions", ignoreCase = true))
        assertTrue(dnd.contains("Don't add to or change", ignoreCase = true))
        assertTrue(dnd.contains("ask me first", ignoreCase = true))

        // Phone Status (Page 3)
        val status = promptEn("phone_status_check")
        assertTrue(status.contains("evidence", ignoreCase = true))
        assertTrue(status.contains("verified readings", ignoreCase = true))

        // Diet Balance (Page 4) & Workout Plan (Page 5)
        assertTrue(promptEn("health_diet_balance").contains("ask me first", ignoreCase = true))
        assertTrue(promptEn("health_workout_plan").contains("ask me first", ignoreCase = true))

        // Calendar Add Event (Page 6) & Upcoming Events (Page 7)
        val addEvent = promptEn("sched_add_event")
        assertTrue(addEvent.contains("conflicts", ignoreCase = true))
        assertTrue(addEvent.contains("don't overwrite", ignoreCase = true))
        assertTrue(promptEn("sched_upcoming_events").contains("chronological order", ignoreCase = true))

        // Email Sort (Page 9) & Reply Draft (Page 8)
        val sortEmails = promptEn("comm_sort_emails")
        assertTrue(sortEmails.contains("needs a reply", ignoreCase = true))
        assertTrue(sortEmails.contains("needs action", ignoreCase = true))
        assertTrue(sortEmails.contains("awaiting an outcome", ignoreCase = true))
        assertTrue(sortEmails.contains("information only", ignoreCase = true))
        assertTrue(promptEn("comm_draft_reply").contains("confirmation before sending", ignoreCase = true))

        // Competitors (Page 10) & Catch Up on a Topic (Page 11)
        assertTrue(promptEn("news_competitors").contains("cite sources", ignoreCase = true))
        assertTrue(promptEn("news_catch_up_topic").contains("cite sources", ignoreCase = true))

        // Travel Checklist (Page 15) & Free Time (Page 14)
        assertTrue(promptEn("life_travel_checklist").contains("primary reference", ignoreCase = true))
        assertTrue(promptEn("life_free_time").contains("ask me first", ignoreCase = true))
    }

    @Test
    fun allFloatingWindowTemplatesAreGuidedSetupAndForbidScreenshots() {
        val floating = WhatICanDoCatalog.byCategory(TemplateCategory.FLOATING_WINDOW)
        assertEquals(6, floating.size)
        floating.forEach { tpl ->
            assertTrue("${tpl.id} must be guided setup", tpl.isGuidedSetup)
            assertTrue(
                "${tpl.id} must forbid taking screenshots",
                tpl.promptEn.contains("Don't take screenshots", ignoreCase = true)
            )
        }
    }

    @Test
    fun searchMatchesAcrossEnglishUrduAndHindi() {
        assertTrue(WhatICanDoCatalog.search("travel", AppLanguage.ENGLISH).any { it.id == "life_travel_checklist" })
        assertTrue(WhatICanDoCatalog.search("ای میل", AppLanguage.URDU).any { it.id == "comm_sort_emails" })
        assertTrue(WhatICanDoCatalog.search("कैलेंडर", AppLanguage.HINDI).any { it.id == "sched_add_event" })
    }
}
