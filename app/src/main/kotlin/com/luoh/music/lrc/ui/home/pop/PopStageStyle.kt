package com.luoh.music.lrc.ui.home.pop

/** Distinct visual rendering pipelines for the home dynamic lyrics stage. */
internal object PopStageStyle {
    const val CINEMA = "cinema"
    const val KINETIC = "kinetic"
    const val EDITORIAL = "editorial"
    const val AMBIENT = "ambient"

    val ALL = listOf(CINEMA, KINETIC, EDITORIAL, AMBIENT)

    fun normalize(value: String): String = value.takeIf { it in ALL } ?: CINEMA

    fun showsPreLitMist(stageStyle: String): Boolean = stageStyle == CINEMA || stageStyle == AMBIENT

    /** Fresh-install and restore-defaults baseline: Flow style with stable typography and zero jitter. */
    fun defaultStyle(): PopLyricsStyle = applyTo(PopLyricsStyle(), CINEMA)

    /** Switch to one of the stage styles with balanced framing and motion defaults. */
    fun applyTo(current: PopLyricsStyle, target: String): PopLyricsStyle {
        val style = normalize(target)
        val preservedClassicScale = if (current.sizingMode == "classic") current.classicScalePercent else null
        return when (style) {
            CINEMA -> current.copy(
                preset = "custom",
                stageStyle = CINEMA,
                sizingMode = "classic",
                classicScalePercent = preservedClassicScale ?: 136,
                layout = "centered",
                entrance = "rise",
                entranceMs = 460,
                lookaheadMs = 60,
                travelPercent = 0,
                activeScalePercent = 108,
                rotationDegrees = 0,
                camera = "drift",
                cameraPercent = 16,
                cameraSpeedPercent = 100,
                breathing = true,
                transition = "fade",
                rowMotionPercent = 0,
                staggerPercent = 0,
                sustainShakePercent = 0,
                passedOpacityPercent = 82,
                paginate = true,
                pageLength = 8,
                motionStrength = "balanced",
            )
            KINETIC -> current.copy(
                preset = "custom",
                stageStyle = KINETIC,
                sizingMode = "classic",
                classicScalePercent = preservedClassicScale ?: 136,
                layout = "staggered",
                entrance = "scatter",
                entranceMs = 360,
                lookaheadMs = 65,
                travelPercent = 65,
                activeScalePercent = 128,
                rotationDegrees = 6,
                camera = "follow",
                cameraPercent = 55,
                cameraSpeedPercent = 115,
                breathing = true,
                transition = "zoom",
                rowMotionPercent = 30,
                staggerPercent = 90,
                sustainShakePercent = 0,
                passedOpacityPercent = 74,
                paginate = true,
                pageLength = 6,
                motionStrength = "balanced",
            )
            EDITORIAL -> current.copy(
                preset = "custom",
                stageStyle = EDITORIAL,
                sizingMode = "classic",
                classicScalePercent = preservedClassicScale ?: 138,
                layout = "centered",
                entrance = "rise",
                entranceMs = 420,
                lookaheadMs = 45,
                travelPercent = 24,
                activeScalePercent = 100,
                rotationDegrees = 0,
                camera = "off",
                cameraPercent = 0,
                breathing = false,
                transition = "fade",
                pushDirection = "up",
                rowMotionPercent = 0,
                staggerPercent = 0,
                sustainShakePercent = 0,
                passedOpacityPercent = 86,
                paginate = true,
                pageLength = 8,
                motionStrength = "gentle",
            )
            else -> current.copy(
                preset = "custom",
                stageStyle = AMBIENT,
                sizingMode = "classic",
                classicScalePercent = preservedClassicScale ?: 132,
                layout = "centered",
                entrance = "rise",
                entranceMs = 620,
                lookaheadMs = 90,
                travelPercent = 0,
                activeScalePercent = 104,
                rotationDegrees = 0,
                camera = "drift",
                cameraPercent = 12,
                cameraSpeedPercent = 80,
                breathing = true,
                transition = "fade",
                rowMotionPercent = 0,
                staggerPercent = 0,
                sustainShakePercent = 0,
                passedOpacityPercent = 76,
                paginate = true,
                pageLength = 8,
                motionStrength = "gentle",
            )
        }.normalized()
    }
}
