package com.dynamicpulse.app.model

object DefaultPresets {
    val all: List<HapticPattern> = listOf(
        HapticPattern(
            id = "taptic_tap",
            name = "Taptic Crisp Tap",
            description = "Ultra-short sharp tap simulating an iPhone micro-click.",
            category = PatternCategory.TAP,
            steps = listOf(
                WaveformStep(14, 190)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "soft_tick",
            name = "Feather Tick",
            description = "Gentle low-energy tick for scroll wheels and subtle UI feedback.",
            category = PatternCategory.TAP,
            steps = listOf(
                WaveformStep(10, 125)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "scroll_tick",
            name = "Picker Wheel Tick",
            description = "Minimal non-buzzy click tuned for continuous scrolling.",
            category = PatternCategory.TAP,
            steps = listOf(
                WaveformStep(9, 110)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "taptic_thud",
            name = "Deep Thud",
            description = "Soft ramped pulse for long-press confirmations.",
            category = PatternCategory.TAP,
            steps = listOf(
                WaveformStep(14, 140),
                WaveformStep(16, 210),
                WaveformStep(10, 95)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "taptic_double",
            name = "iOS Double Ping",
            description = "Clean two-beat notification tap without sluggish tail.",
            category = PatternCategory.NOTIFICATION,
            steps = listOf(
                WaveformStep(16, 175),
                WaveformStep(55, 0),
                WaveformStep(18, 220)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "vip_chime",
            name = "VIP Triple Ascend",
            description = "Distinctive three-step rising pattern for priority contacts.",
            category = PatternCategory.NOTIFICATION,
            steps = listOf(
                WaveformStep(14, 135),
                WaveformStep(40, 0),
                WaveformStep(16, 185),
                WaveformStep(40, 0),
                WaveformStep(20, 240)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "taptic_success",
            name = "Dynamic Success",
            description = "Light pre-tick followed by an ascending confirmation pulse.",
            category = PatternCategory.NOTIFICATION,
            steps = listOf(
                WaveformStep(12, 130),
                WaveformStep(45, 0),
                WaveformStep(16, 185),
                WaveformStep(14, 240)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "taptic_warning",
            name = "Triple Staccato",
            description = "Three crisp descending taps for priority alerts.",
            category = PatternCategory.NOTIFICATION,
            steps = listOf(
                WaveformStep(18, 230),
                WaveformStep(45, 0),
                WaveformStep(15, 175),
                WaveformStep(45, 0),
                WaveformStep(12, 125)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "magsafe_snap",
            name = "MagSafe Charge Snap",
            description = "Magnetic lock-on tick followed by a smooth charging swell.",
            category = PatternCategory.CREATIVE,
            steps = listOf(
                WaveformStep(12, 200),
                WaveformStep(48, 0),
                WaveformStep(16, 110),
                WaveformStep(18, 175),
                WaveformStep(20, 225),
                WaveformStep(16, 135)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "heartbeat",
            name = "Heartbeat (Lub-Dub)",
            description = "Organic dual-intensity pulse mimicking a natural heartbeat.",
            category = PatternCategory.CREATIVE,
            steps = listOf(
                WaveformStep(18, 160),
                WaveformStep(42, 0),
                WaveformStep(24, 235),
                WaveformStep(160, 0),
                WaveformStep(18, 155),
                WaveformStep(42, 0),
                WaveformStep(22, 220)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "soft_breeze",
            name = "Soft Breeze Swell",
            description = "Smooth intensity ramp up and gentle fade down.",
            category = PatternCategory.CREATIVE,
            steps = listOf(
                WaveformStep(18, 85),
                WaveformStep(20, 145),
                WaveformStep(22, 200),
                WaveformStep(20, 140),
                WaveformStep(16, 80)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "call_pulse",
            name = "Taptic Ringtone Rhythm",
            description = "Dynamic rhythmic pulse loop for incoming calls without motor drone.",
            category = PatternCategory.CALL,
            steps = listOf(
                WaveformStep(20, 190),
                WaveformStep(45, 0),
                WaveformStep(24, 235),
                WaveformStep(65, 0),
                WaveformStep(18, 175),
                WaveformStep(260, 0)
            ),
            isBuiltIn = true
        ),
        HapticPattern(
            id = "call_urgent",
            name = "Syncopated Call",
            description = "Crisp syncopated 3-beat ring rhythm.",
            category = PatternCategory.CALL,
            steps = listOf(
                WaveformStep(22, 230),
                WaveformStep(40, 0),
                WaveformStep(22, 230),
                WaveformStep(40, 0),
                WaveformStep(28, 250),
                WaveformStep(280, 0)
            ),
            isBuiltIn = true
        )
    )

    fun findById(id: String, customPatterns: List<HapticPattern> = emptyList()): HapticPattern {
        return (all + customPatterns).firstOrNull { it.id == id } ?: all.first()
    }
}
