package com.vamshi.field.domain.model.demo

import com.vamshi.field.domain.model.people.BiologicalSex
import com.vamshi.field.domain.model.testing.BodySide

/**
 * The sample roster every new install opens with: two sports squads, a season of testing
 * events, and the performance story behind each athlete. Seeded by `SampleDataSeeder`; the scores
 * themselves come from [SampleScoreGenerator] and are graded by the app's own norm lookup, so the
 * colours, radar, trends and leaderboards a coach sees are the app working, not painted on.
 *
 * Ids are fixed: [DemoDataIds] derives the read-only lock and the Show sample data filter from
 * them, and changing one strands the old rows on existing installs. Names, stories and events can
 * change freely: bump [VERSION] and installs that carry an older sample set re-seed it.
 *
 * Abilities are in "band units" against each test's Healthy Fitness Zone for the athlete's sex and
 * age: 0 is the middle of Healthy, about +1 is the Superior cut-off, about -1 the Needs Improvement
 * one. Anchoring to the norms (rather than raw kg or seconds) keeps every score plausible for the
 * athlete's age and sex, and keeps the story readable in the app's colours.
 */
object SampleDataset {

    /**
     * Bump when the roster, events or stories change; installs on an older set re-seed.
     * 2: first set (1.0.16, generic surnames, Riverside Strikers / Northfield Comets).
     * 3: original character names, squads renamed Cosmos and Nova. Ids unchanged from 2.
     */
    const val VERSION = 3

    enum class Quality { SPEED, AGILITY, POWER, STRENGTH, ENDURANCE, MUSCULAR_ENDURANCE, FLEXIBILITY, BALANCE, COORDINATION, REACTION }

    /**
     * A test in the sample battery. [step] is the precision a coach would record it to, and is
     * chosen so a score never lands in a gap between two norm bands (T-Test bands meet at
     * 11.1/11.2, so it is timed to 0.1 s).
     */
    data class BatteryTest(val testId: String, val quality: Quality, val step: Double)

    data class SampleGroup(val id: String, val name: String, val location: String, val cycle: String)

    /**
     * A left/right gap on the bilateral tests: the [weakerSide] scores [startPercent] % below the
     * other side at the first event, closing linearly to [endPercent] % by the last.
     */
    data class SideGap(val weakerSide: BodySide, val startPercent: Double, val endPercent: Double)

    data class SampleAthlete(
        val id: String,
        val firstName: String,
        val lastName: String,
        /** Whole years on the day the sample data is seeded. */
        val age: Int,
        val sex: BiologicalSex,
        val groupId: String,
        /** Ability per quality at the first event, in band units (see the class comment). */
        val ability: Map<Quality, Double>,
        /** Change per quality from the first event to the last, in band units. */
        val trend: Map<Quality, Double> = emptyMap(),
        /** Session-to-session wobble, in band units. Most athletes are steady; some are not. */
        val consistency: Double = 0.12,
        /** Per-test adjustments where one test of a quality tells a different story (Thor's pull-ups). */
        val testOffsets: Map<String, Double> = emptyMap(),
        val sideGap: SideGap? = null,
        val medicalAlert: String? = null,
        val notes: String? = null,
        /** Events this athlete missed: absent, injured, or not yet on the squad. */
        val absentFrom: Set<String> = emptySet(),
        /** Days before seeding the athlete joined the squad; null = from the start. */
        val joinedDaysAgo: Int? = null,
    )

    data class SampleEvent(
        val id: String,
        val groupId: String,
        val name: String,
        val daysAgo: Int,
        /** How far through the season this event sits, 0 (first) to 1 (last). Drives [SampleAthlete.trend]. */
        val progress: Double,
        val battery: List<BatteryTest>,
        val location: String,
        val notes: String? = null,
    )

    // ---- Tests ---------------------------------------------------------------------------------

    // One test per fitness category the radar draws, plus a second where a contrast teaches
    // something: straight-line speed vs change of direction, two-leg vs one-leg power.
    private val BEEP = BatteryTest("test_beep", Quality.ENDURANCE, 1.0) // stage-encoded, see generator
    private val SQUAT = BatteryTest("test_1rm_squat", Quality.STRENGTH, 2.5)
    private val PULL_UP = BatteryTest("test_pull_up", Quality.STRENGTH, 1.0)
    private val PLANK = BatteryTest("test_plank_hold", Quality.MUSCULAR_ENDURANCE, 1.0)
    private val SHOULDER = BatteryTest("test_shoulder_flexibility", Quality.FLEXIBILITY, 0.5)
    private val SPRINT_40 = BatteryTest("test_40m_sprint", Quality.SPEED, 0.01)
    private val T_TEST = BatteryTest("test_t", Quality.AGILITY, 0.1)
    private val SHUTTLE_5_10_5 = BatteryTest("test_5_10_5_shuttle_run", Quality.AGILITY, 0.01)
    private val VERTICAL_JUMP = BatteryTest("test_vertical_jump", Quality.POWER, 1.0)
    private val SINGLE_LEG_HOP = BatteryTest("test_single_leg_hop", Quality.POWER, 1.0)
    private val Y_BALANCE = BatteryTest("test_y_balance", Quality.BALANCE, 0.5)
    private val WALL_TOSS = BatteryTest("test_wall_toss", Quality.COORDINATION, 1.0)
    private val RULER_DROP = BatteryTest("test_ruler_drop", Quality.REACTION, 0.5)

    private val FULL_BATTERY = listOf(
        SPRINT_40, T_TEST, SHUTTLE_5_10_5, VERTICAL_JUMP, SINGLE_LEG_HOP, SQUAT, PULL_UP,
        BEEP, PLANK, SHOULDER, Y_BALANCE, WALL_TOSS, RULER_DROP,
    )
    private val SPEED_POWER = listOf(SPRINT_40, T_TEST, SHUTTLE_5_10_5, VERTICAL_JUMP, SINGLE_LEG_HOP)
    private val CONDITIONING = listOf(BEEP, PLANK, PULL_UP, SQUAT)

    // ---- Groups --------------------------------------------------------------------------------

    const val STRIKERS = "sample_group_strikers"
    const val COMETS = "sample_group_comets"

    val groups: List<SampleGroup> = listOf(
        SampleGroup(STRIKERS, "Cosmos", "Cosmos Training Ground", "2026 Season"),
        SampleGroup(COMETS, "Nova", "Nova Training Ground", "2026 Season"),
    )

    // ---- Events --------------------------------------------------------------------------------

    private const val ST_BASELINE = "sample_event_strikers_baseline"
    private const val ST_SPEED_1 = "sample_event_strikers_speed_1"
    private const val ST_MID = "sample_event_strikers_mid"
    private const val ST_SPEED_2 = "sample_event_strikers_speed_2"
    private const val ST_FINAL = "sample_event_strikers_final"
    private const val CM_BASELINE = "sample_event_comets_baseline"
    private const val CM_CONDITIONING = "sample_event_comets_conditioning"
    private const val CM_MID = "sample_event_comets_mid"
    private const val CM_FINAL = "sample_event_comets_final"

    val events: List<SampleEvent> = listOf(
        SampleEvent(
            ST_BASELINE, STRIKERS, "Pre-season Baseline", daysAgo = 270, progress = 0.0,
            battery = FULL_BATTERY, location = "Cosmos Training Ground",
            notes = "Full battery before the training block. Everyone's starting point.",
        ),
        SampleEvent(
            ST_SPEED_1, STRIKERS, "Speed & Power Check I", daysAgo = 200, progress = 0.25,
            battery = SPEED_POWER, location = "Cosmos Training Ground",
            notes = "Short check-in: sprint, change of direction and jumps only.",
        ),
        SampleEvent(
            ST_MID, STRIKERS, "Mid-season Testing", daysAgo = 135, progress = 0.5,
            battery = FULL_BATTERY, location = "Cosmos Training Ground",
            notes = "Thor was away and missed this session.",
        ),
        SampleEvent(
            ST_SPEED_2, STRIKERS, "Speed & Power Check II", daysAgo = 65, progress = 0.75,
            battery = SPEED_POWER, location = "Cosmos Training Ground",
        ),
        SampleEvent(
            ST_FINAL, STRIKERS, "End-of-season Testing", daysAgo = 14, progress = 1.0,
            battery = FULL_BATTERY, location = "Cosmos Training Ground",
            notes = "Full battery to close the season. Compare with the Pre-season Baseline.",
        ),
        SampleEvent(
            CM_BASELINE, COMETS, "Baseline Assessment", daysAgo = 240, progress = 0.0,
            battery = FULL_BATTERY, location = "Nova Training Ground",
            notes = "First full battery of the season.",
        ),
        SampleEvent(
            CM_CONDITIONING, COMETS, "Conditioning Check", daysAgo = 165, progress = 0.35,
            battery = CONDITIONING, location = "Nova Sports Hall",
            notes = "Fitness and strength only, tested indoors.",
        ),
        SampleEvent(
            CM_MID, COMETS, "Mid-point Testing", daysAgo = 95, progress = 0.6,
            battery = FULL_BATTERY, location = "Nova Training Ground",
            notes = "Adam's first session with the squad.",
        ),
        SampleEvent(
            CM_FINAL, COMETS, "Final Testing", daysAgo = 7, progress = 1.0,
            battery = FULL_BATTERY, location = "Nova Training Ground",
        ),
    )

    // ---- Athletes ------------------------------------------------------------------------------

    private fun profile(
        speed: Double, agility: Double, power: Double, strength: Double, endurance: Double,
        muscularEndurance: Double, flexibility: Double, balance: Double, coordination: Double, reaction: Double,
    ): Map<Quality, Double> = mapOf(
        Quality.SPEED to speed, Quality.AGILITY to agility, Quality.POWER to power,
        Quality.STRENGTH to strength, Quality.ENDURANCE to endurance,
        Quality.MUSCULAR_ENDURANCE to muscularEndurance, Quality.FLEXIBILITY to flexibility,
        Quality.BALANCE to balance, Quality.COORDINATION to coordination, Quality.REACTION to reaction,
    )

    private val M = BiologicalSex.MALE
    private val F = BiologicalSex.FEMALE

    val athletes: List<SampleAthlete> = listOf(
        // ---- Cosmos ----
        SampleAthlete(
            "sample_athlete_steve_carter", "Steve", "Rogers", age = 36, sex = M, groupId = STRIKERS,
            ability = profile(1.4, 1.3, 1.4, 1.5, 1.4, 1.6, 0.1, 1.0, 0.9, 1.0),
            trend = mapOf(Quality.FLEXIBILITY to 0.3),
            consistency = 0.08,
            notes = "Squad captain.",
        ),
        SampleAthlete(
            "sample_athlete_tony_mehta", "Tony", "Stark", age = 37, sex = M, groupId = STRIKERS,
            ability = profile(-0.9, -0.6, -0.7, -0.5, -1.6, -1.4, -0.5, -0.3, 1.2, 1.4),
            trend = mapOf(
                Quality.ENDURANCE to 1.6, Quality.SPEED to 1.0, Quality.STRENGTH to 1.0,
                Quality.MUSCULAR_ENDURANCE to 1.4, Quality.AGILITY to 0.7, Quality.POWER to 0.8,
                Quality.FLEXIBILITY to 0.4, Quality.BALANCE to 0.4,
            ),
            medicalAlert = "Heart condition: stop if chest pain",
            notes = "Started the season deconditioned after time in the lab.",
        ),
        SampleAthlete(
            "sample_athlete_thor_lindqvist", "Thor", "Odinson", age = 34, sex = M, groupId = STRIKERS,
            ability = profile(0.4, -0.6, 1.8, 2.1, 0.2, 0.9, -1.3, -0.2, -0.4, 0.0),
            testOffsets = mapOf("test_pull_up" to -1.3, "test_single_leg_hop" to -0.4),
            absentFrom = setOf(ST_MID),
        ),
        SampleAthlete(
            "sample_athlete_bruce_menon", "Bruce", "Banner", age = 38, sex = M, groupId = STRIKERS,
            ability = profile(-1.0, -1.1, -0.6, -0.4, -0.9, -0.5, 1.2, 0.8, -0.2, -0.3),
            trend = mapOf(Quality.STRENGTH to 0.3),
            notes = "Prefers yoga to the weights room.",
        ),
        SampleAthlete(
            "sample_athlete_natasha_ivanova", "Natasha", "Romanoff", age = 33, sex = F, groupId = STRIKERS,
            ability = profile(1.0, 1.8, 0.9, 0.3, 0.9, 1.1, 1.9, 1.7, 1.0, 1.6),
        ),
        SampleAthlete(
            "sample_athlete_clint_fernandes", "Clint", "Barton", age = 37, sex = M, groupId = STRIKERS,
            ability = profile(0.3, 0.4, 0.2, 0.2, 0.3, 0.4, -0.2, 1.1, 2.0, 1.9),
            trend = mapOf(
                Quality.ENDURANCE to -1.7, Quality.SPEED to -0.7, Quality.POWER to -0.6,
                Quality.AGILITY to -0.4,
            ),
            medicalAlert = "Hearing loss: use a visual start signal",
        ),
        SampleAthlete(
            "sample_athlete_wanda_kowalski", "Wanda", "Maximoff", age = 24, sex = F, groupId = STRIKERS,
            ability = profile(-0.3, -0.1, -0.4, -0.9, -0.7, -0.5, 0.8, 0.4, 0.7, 0.5),
            trend = mapOf(Quality.ENDURANCE to 1.5, Quality.MUSCULAR_ENDURANCE to 1.7, Quality.STRENGTH to 0.9),
        ),
        SampleAthlete(
            "sample_athlete_sam_okafor", "Sam", "Wilson", age = 35, sex = M, groupId = STRIKERS,
            ability = profile(1.6, 0.9, 0.8, 0.4, 2.1, 1.0, 0.2, 0.4, 0.4, 0.6),
            trend = mapOf(Quality.SPEED to 0.2),
        ),
        SampleAthlete(
            "sample_athlete_peter_joshi", "Peter", "Parker", age = 17, sex = M, groupId = STRIKERS,
            ability = profile(1.2, 2.0, 1.9, 0.5, 0.6, 0.7, 1.4, 1.6, 1.2, 2.0),
            trend = mapOf(Quality.STRENGTH to 0.8, Quality.ENDURANCE to 0.5),
            notes = "Youngest on the squad: graded against 13–19 norms.",
        ),
        SampleAthlete(
            "sample_athlete_bucky_rao", "Bucky", "Barnes", age = 36, sex = M, groupId = STRIKERS,
            ability = profile(0.4, 0.2, 0.6, 1.3, 0.7, 1.2, -0.3, 0.2, 0.5, 0.8),
            trend = mapOf(Quality.SPEED to 0.5, Quality.AGILITY to 0.6, Quality.POWER to 0.5),
            sideGap = SideGap(BodySide.RIGHT, startPercent = 20.0, endPercent = 5.0),
            medicalAlert = "Right knee reconstruction: rehab ongoing",
        ),

        // ---- Nova ----
        SampleAthlete(
            "sample_athlete_peter_brooks", "Peter", "Quill", age = 36, sex = M, groupId = COMETS,
            ability = profile(0.3, 0.2, 0.1, 0.0, 0.3, -0.1, -0.2, 0.0, 0.6, 0.4),
            consistency = 0.5,
            notes = "Team captain. Training attendance varies.",
        ),
        SampleAthlete(
            "sample_athlete_gamora_pereira", "Gamora", "Zen Whoberi", age = 29, sex = F, groupId = COMETS,
            ability = profile(1.6, 1.9, 1.4, 1.2, 1.3, 1.5, 1.3, 1.4, 1.2, 1.5),
        ),
        SampleAthlete(
            "sample_athlete_drax_nair", "Drax", "the Destroyer", age = 38, sex = M, groupId = COMETS,
            ability = profile(-0.9, -0.8, 0.9, 2.1, 0.0, 1.4, -1.4, -0.4, -1.0, -0.6),
            testOffsets = mapOf("test_pull_up" to -0.6),
        ),
        SampleAthlete(
            "sample_athlete_rocket_singh", "Rocket", "Raccoon", age = 22, sex = M, groupId = COMETS,
            ability = profile(0.8, 1.4, -1.4, -1.6, -0.3, 0.0, 0.6, 1.0, 1.6, 2.1),
        ),
        SampleAthlete(
            "sample_athlete_groot_thomas", "Groot", "Flora Colossus", age = 25, sex = M, groupId = COMETS,
            ability = profile(-1.4, -1.6, 0.4, 1.6, -0.4, 0.9, -1.5, -0.5, -0.8, -1.3),
            trend = mapOf(
                Quality.AGILITY to 3.0, Quality.SPEED to 2.0, Quality.COORDINATION to 1.5,
                Quality.REACTION to 1.3, Quality.BALANCE to 0.8,
            ),
            notes = "Still growing.",
        ),
        SampleAthlete(
            "sample_athlete_mantis_kapoor", "Mantis", "Brandt", age = 27, sex = F, groupId = COMETS,
            ability = profile(-0.2, 0.4, -0.5, -1.1, 0.2, 0.1, 2.0, 1.9, 0.6, 1.0),
            trend = mapOf(Quality.STRENGTH to 0.6),
        ),
        SampleAthlete(
            "sample_athlete_nebula_mendes", "Nebula", "Luphomoid", age = 31, sex = F, groupId = COMETS,
            ability = profile(0.9, 1.0, 0.9, 1.0, 1.8, 1.6, 0.2, 0.6, 0.6, 1.0),
            trend = mapOf(Quality.SPEED to 0.6, Quality.AGILITY to 0.7, Quality.POWER to 0.5),
            notes = "Gamora's sister and rival.",
        ),
        SampleAthlete(
            "sample_athlete_yondu_grant", "Yondu", "Udonta", age = 38, sex = M, groupId = COMETS,
            ability = profile(-0.2, 0.0, -0.3, 0.2, 0.4, 0.1, -0.6, 0.4, 2.2, 1.7),
            trend = mapOf(Quality.ENDURANCE to -1.2, Quality.MUSCULAR_ENDURANCE to -0.7, Quality.SPEED to -0.4),
        ),
        SampleAthlete(
            "sample_athlete_kraglin_das", "Kraglin", "Obfonteri", age = 33, sex = M, groupId = COMETS,
            ability = profile(-0.6, -0.5, -0.4, -0.3, -0.7, -0.5, -1.5, -0.2, 0.4, -0.4),
            trend = mapOf(
                Quality.ENDURANCE to 0.8, Quality.STRENGTH to 0.6, Quality.MUSCULAR_ENDURANCE to 0.7,
                Quality.COORDINATION to 0.9, Quality.SPEED to 0.4,
            ),
        ),
        SampleAthlete(
            "sample_athlete_adam_iyer", "Adam", "Warlock", age = 22, sex = M, groupId = COMETS,
            ability = profile(1.0, 0.7, 1.3, 1.0, -0.2, 0.4, 0.3, 0.2, 0.0, 0.6),
            trend = mapOf(Quality.ENDURANCE to 0.8),
            absentFrom = setOf(CM_BASELINE, CM_CONDITIONING),
            joinedDaysAgo = 110,
            notes = "Joined the squad mid-season.",
        ),
    )

    val groupIds: Set<String> = groups.mapTo(linkedSetOf()) { it.id }
    val athleteIds: Set<String> = athletes.mapTo(linkedSetOf()) { it.id }
    val eventIds: Set<String> = events.mapTo(linkedSetOf()) { it.id }
}
