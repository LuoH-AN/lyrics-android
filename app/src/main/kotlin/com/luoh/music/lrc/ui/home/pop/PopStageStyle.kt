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

    /** Switch to one of the signature stage styles with cohesive framing and motion defaults. */
    fun applyTo(current: PopLyricsStyle, target: String): PopLyricsStyle {
        val style = normalize(target)
        return when (style) {
            CINEMA -> current.copy(
                preset = "custom",
                stageStyle = CINEMA,
                sizingMode = "classic",
                classicScalePercent = 136,
                layout = "centered",
                entrance = "rise",
                entranceMs = 460,
                lookaheadMs = 80,
                travelPercent = 45,
                activeScalePercent = 114,
                rotationDegrees = 0,
                camera = "drift",
                cameraPercent = 32,
                cameraSpeedPercent = 100,
                breathing = true,
                transition = "fade",
                rowMotionPercent = 18,
                staggerPercent = 0,
                sustainShakePercent = 0,
                passedOpacityPercent = 80,
                paginate = true,
                pageLength = 8,
                motionStrength = "balanced",
            )
            KINETIC -> current.copy(
                preset = "custom",
                stageStyle = KINETIC,
                sizingMode = "focus",
                layout = "staggered",
                entrance = "scatter",
                entranceMs = 340,
                lookaheadMs = 70,
                travelPercent = 95,
                activeScalePercent = 148,
                rotationDegrees = 10,
                camera = "follow",
                cameraPercent = 75,
                cameraSpeedPercent = 130,
                breathing = true,
                transition = "zoom",
                rowMotionPercent = 55,
                staggerPercent = 120,
                sustainShakePercent = 110,
                passedOpacityPercent = 72,
                paginate = true,
                pageLength = 6,
                motionStrength = "strong",
            )
            EDITORIAL -> current.copy(
                preset = "custom",
                stageStyle = EDITORIAL,
                sizingMode = "classic",
                classicScalePercent = 142,
                layout = "centered",
                entrance = "rise",
                entranceMs = 420,
                lookaheadMs = 50,
                travelPercent = 65,
                activeScalePercent = 105,
                rotationDegrees = 0,
                camera = "off",
                cameraPercent = 0,
                breathing = false,
                transition = "slide",
                pushDirection = "up",
                rowMotionPercent = 0,
                staggerPercent = 0,
                sustainShakePercent = 0,
                passedOpacityPercent = 88,
                paginate = true,
                pageLength = 8,
                motionStrength = "balanced",
            )
            else -> current.copy(
                preset = "custom",
                stageStyle = AMBIENT,
                sizingMode = "classic",
                classicScalePercent = 130,
                layout = "centered",
                entrance = "rise",
                entranceMs = 620,
                lookaheadMs = 100,
                travelPercent = 25,
                activeScalePercent = 108,
                rotationDegrees = 0,
                camera = "drift",
                cameraPercent = 24,
                cameraSpeedPercent = 85,
                breathing = true,
                transition = "fade",
                rowMotionPercent = 10,
                staggerPercent = 0,
                sustainShakePercent = 0,
                passedOpacityPercent = 78,
                paginate = true,
                pageLength = 8,
                motionStrength = "gentle",
            )
        }.normalized()
    }
}
