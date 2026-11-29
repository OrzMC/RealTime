package cn.orzmc.realtime.paper.message

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextReplacementConfig
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import org.bukkit.ChatColor

/**
 * Renders `messages.yml`.
 *
 * Two paths exist on purpose:
 *
 * - [render] returns a legacy string (`§`/`&` codes), which every message uses;
 * - [renderComponent] returns a `Component` and can attach a click event, which is
 *   what the "next step" lines use so a player can click instead of retyping a
 *   command.
 *
 * Both paths substitute placeholders in **one pass** (a regex over the template, or
 * one literal match per placeholder that is never re-scanned as a template), so a
 * clock name such as `{count}` is displayed as text instead of being substituted
 * again.
 */
class MessageCatalog(
    private val messages: Map<String, String>,
) {
    fun render(
        key: String,
        placeholders: Map<String, String> = emptyMap(),
    ): String {
        val template = messages[key] ?: key
        val values = mapOf("prefix" to messages["prefix"].orEmpty()) + placeholders
        val rendered = PLACEHOLDER.replace(template) { match -> values[match.groupValues[1]] ?: match.value }
        return ChatColor.translateAlternateColorCodes('&', rendered)
    }

    /** Like [render] but returns null when the key is not configured (optional lines). */
    fun optional(
        key: String,
        placeholders: Map<String, String> = emptyMap(),
    ): String? = if (messages.containsKey(key)) render(key, placeholders) else null

    /**
     * Renders a clickable line: the whole message suggests [command] in the chat bar
     * (never runs it — the player still presses enter, and permissions are checked
     * when the command actually runs).
     */
    fun renderComponent(
        key: String,
        placeholders: Map<String, String> = emptyMap(),
        suggest: String? = null,
    ): Component {
        val component = component(key, placeholders)
        if (suggest == null) return component
        return component
            .clickEvent(ClickEvent.suggestCommand(suggest))
            .hoverEvent(HoverEvent.showText(Component.text("点击填入 $suggest", NamedTextColor.GRAY)))
    }

    fun component(
        key: String,
        placeholders: Map<String, String> = emptyMap(),
    ): Component {
        // The prefix is server-owned configuration, so it may keep its colour codes.
        // Every other placeholder becomes a sentinel first: the value is inserted
        // afterwards, so a value that itself looks like `{count}` is never expanded.
        val template =
            PLACEHOLDER.replace(messages[key] ?: key) { match ->
                if (match.groupValues[1] == "prefix") {
                    messages["prefix"].orEmpty()
                } else {
                    SENTINEL + match.groupValues[1] + SENTINEL
                }
            }
        var component: Component = LEGACY.deserialize(template)
        placeholders.forEach { (name, value) ->
            component =
                component.replaceText(
                    TextReplacementConfig
                        .builder()
                        .matchLiteral(SENTINEL + name + SENTINEL)
                        .replacement(Component.text(value))
                        .build(),
                )
        }
        return component
    }

    private companion object {
        val LEGACY: LegacyComponentSerializer = LegacyComponentSerializer.legacyAmpersand()

        /** `{name}` style placeholders in `messages.yml`. */
        val PLACEHOLDER: Regex = Regex("""\{([a-zA-Z0-9_-]+)\}""")

        /** Cannot occur in a message value; keeps inserted text out of later matches. */
        const val SENTINEL: String = "\u0000"
    }
}
