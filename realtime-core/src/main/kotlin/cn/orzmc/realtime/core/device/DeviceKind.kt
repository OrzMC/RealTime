package cn.orzmc.realtime.core.device

/**
 * What a device drives in the world.
 *
 * [LECTERN] is the original analog signal clock: one lectern per digit, readable
 * by a comparator as `digit + 1`. [SEVEN_SEGMENT] is a display-only board whose
 * redstone lamps are written directly by the plugin and need no decoder.
 */
enum class DeviceKind(
    val configValue: String,
) {
    LECTERN("lectern"),
    SEVEN_SEGMENT("seven-segment"),
    ;

    companion object {
        fun fromConfig(value: String): DeviceKind? = entries.firstOrNull { it.configValue == value.lowercase() }
    }
}
