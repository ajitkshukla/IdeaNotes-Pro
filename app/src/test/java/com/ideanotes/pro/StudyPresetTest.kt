package com.ideanotes.pro

import com.ideanotes.pro.ai.accountPrompt
import com.ideanotes.pro.ui.StudyPreset
import com.ideanotes.pro.ui.applyToDraft
import org.junit.Assert.*
import org.junit.Test

class StudyPresetTest {
    @Test fun switchingPresetsKeepsTheExcerptAndDoesNotStackPrompts() {
        val draft = "Explain in Hindi\n\n∛27 = 3"
        val quiz = StudyPreset.QUIZ.applyToDraft(draft)
        assertEquals(quiz, StudyPreset.QUIZ.applyToDraft(quiz))
        assertEquals(StudyPreset.MATH.instruction + "\n\n" + draft, StudyPreset.MATH.applyToDraft(quiz))
        assertEquals(StudyPreset.OUTLINE.instruction, StudyPreset.OUTLINE.applyToDraft(StudyPreset.CARDS.instruction))
    }

    @Test fun customEditsArePreservedAndCardsUseTheStudyDelimiter() {
        val custom = StudyPreset.QUIZ.instruction + " In French."
        assertTrue(StudyPreset.CARDS.applyToDraft(custom).endsWith(custom))
        assertTrue(StudyPreset.CARDS.instruction.contains("Question :: Answer"))
    }

    @Test fun studyInstructionsWorkWithAndWithoutExplicitNoteInclusion() {
        for (item in StudyPreset.entries) {
            val draft = item.applyToDraft("")
            assertEquals(item.instruction, accountPrompt(draft, "Private", "Secret", false))
            assertEquals("$draft\n\nNote text:\nPrivate\nSecret", accountPrompt(draft, "Private", "Secret", true))
        }
    }
}
