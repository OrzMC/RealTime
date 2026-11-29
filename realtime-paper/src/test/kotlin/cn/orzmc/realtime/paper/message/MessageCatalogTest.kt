package cn.orzmc.realtime.paper.message

import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MessageCatalogTest {
    private val catalog =
        MessageCatalog(
            mapOf(
                "prefix" to "&8[&bT&8] ",
                "line" to "{prefix}&fname={name}&7 count={count}",
                "leaf" to "{prefix}&7ok",
            ),
        )

    @Test
    fun `render substitutes every placeholder and keeps colour codes`() {
        assertEquals("§8[§bT§8] §fname=lobby§7 count=3", catalog.render("line", mapOf("name" to "lobby", "count" to "3")))
    }

    @Test
    fun `a missing key renders as itself`() {
        assertEquals("nope", catalog.render("nope"))
    }

    @Test
    fun `optional reports whether the key is configured`() {
        assertEquals("§8[§bT§8] §7ok", catalog.optional("leaf"))
        assertNull(catalog.optional("nope"))
    }

    @Test
    fun `a value that looks like a placeholder is not substituted again`() {
        // A clock can be called `{count}`; it must be shown, not expanded.
        assertEquals(
            "§8[§bT§8] §fname={count}§7 count=3",
            catalog.render("line", mapOf("name" to "{count}", "count" to "3")),
        )
        assertEquals(
            "{count}",
            PlainTextComponentSerializer
                .plainText()
                .serialize(catalog.component("line", mapOf("name" to "{count}", "count" to "3")))
                .substringAfter("name=")
                .substringBefore(" count="),
        )
    }

    @Test
    fun `a component can carry a click that only fills the command bar`() {
        val clickable = catalog.renderComponent("line", mapOf("name" to "lobby", "count" to "3"), "/rtime place lobby 0")

        assertEquals(ClickEvent.suggestCommand("/rtime place lobby 0"), clickable.clickEvent())
        assertEquals("name=lobby count=3", PlainTextComponentSerializer.plainText().serialize(clickable).substringAfter("] "))
    }

    @Test
    fun `components keep the text of a message with no placeholders`() {
        val component = catalog.component("leaf")
        assertTrue(PlainTextComponentSerializer.plainText().serialize(component).endsWith("ok"))
    }
}
