package com.ideanotes.pro.ui

import com.ideanotes.pro.extensions.CustomTemplateExtension
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductivityUiTest {
    @Test
    fun gridAdaptsToSpacingAndLargeText() {
        assertEquals(4, gridColumns(440f, 1f, 104))
        assertEquals(2, gridColumns(439f, 1f, 104))
        assertEquals(2, gridColumns(440f, 2f, 104))
        assertEquals(1, gridColumns(280f, 2f, 104))
        assertEquals(1, gridColumns(0f, 1f, 116))
    }

    @Test
    fun searchByNameOrCommandPreservesExactTemplatesAndOrder() {
        val a = CustomTemplateExtension("a", "Daily plan", "/day", "{{date}}")
        val b = CustomTemplateExtension("b", "Review", "/plan", "Review {{title}}")
        val templates = listOf(a, b)
        assertEquals(templates, matchingTemplates(templates, " "))
        assertEquals(templates, matchingTemplates(templates, " PLAN "))
        assertEquals(listOf(b), matchingTemplates(templates, "/PlAn"))
        assertEquals(listOf(a), matchingTemplates(templates, "daily"))
        assertTrue(matchingTemplates(templates, "unknown").isEmpty())
    }
}
