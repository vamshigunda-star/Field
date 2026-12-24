package com.vamshi.field.domain.model.testing

/**
 * Which side of the body a result was recorded on, for tests done on each side
 * (`FitnessTest.isBilateral`): single-leg stand, side plank, handgrip and so on.
 *
 * This is anatomical left/right, which never changes. Dominant/non-dominant is an
 * interpretation that can be layered on later from an athlete-profile field without
 * touching stored results.
 *
 * Stored in `test_results.side` as the enum name; `null` there means a single-score test, or a
 * result of a bilateral test recorded before sides existed (DB v18).
 */
enum class BodySide {
    LEFT,
    RIGHT;

    val label: String get() = if (this == LEFT) "Left" else "Right"
    val shortLabel: String get() = if (this == LEFT) "L" else "R"
    val opposite: BodySide get() = if (this == LEFT) RIGHT else LEFT

    companion object {
        /** Lenient parse of a stored value; anything unknown reads as "no side". */
        fun fromStored(value: String?): BodySide? = entries.firstOrNull { it.name == value }
    }
}
