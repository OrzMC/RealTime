package cn.orzmc.realtime.paper.config

import java.time.ZoneId
import java.util.Locale

data class RealTimeConfiguration(
    val generalEnabled: Boolean,
    val zoneId: ZoneId,
    val locale: Locale,
    val debugLogging: Boolean,
    val commandFormat: String,
    val messages: Map<String, String>,
    /**
     * Message keys whose template was replaced by the built-in default because the
     * file still had a pre-0.10.0 shape. Reported once at startup.
     */
    val migratedMessages: List<String> = emptyList(),
)
