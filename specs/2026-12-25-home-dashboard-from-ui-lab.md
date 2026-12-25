# Spec: Port the ui-lab Home dashboard into Field

## 1. Objective & scope
- **As a coach**, I want Home grouped by what I'm doing (Testing → Insights → Quick Actions),
  with a live look at my latest session's top three and one athlete's radar, so that I can act
  and see progress without hunting through tabs.
- **Source of truth for the design:** the uncommitted work in
  `C:\Users\APF\AndroidStudioProjects\Alearning-ui-lab` (base commit `933eccc`) and its
  `design.md` §15. Field's master `DashboardScreen.kt` / `GettingStartedCard.kt` are identical to
  ui-lab's base (checked ignoring line endings), so the dashboard ports cleanly.
- **In scope**
  1. Home layout from ui-lab: header, "New to Field? Start here", Getting Started (unchanged),
     **Testing** (Group Testing sticker hero; Individual + Quick test cards), **Insights**
     (podium Leaderboard + Athlete Radar, real data only), **Quick Actions** (Roster, Tests Library,
     Recommendations, History).
  2. **Header = mockup art + live text** (decision 1). The picture's painted text is removed; the
     date, greeting (coach's real name), athlete/event counts and the Settings gear are live
     Compose on top.
  3. New **History** screen (`event_history`) and its use case.
  4. **Brand orange `#FF5E00` → `#CC4B00` app-wide** (`SportOrange`, `DynamicOrange`) (decision 2).
  5. **Roster athlete tile always blue** for restricted athletes too; the warning icon beside the
     name stays the medical flag (decision 3).
- **Out of scope:** the other ui-lab experiments in the backup tar (Trackside banner,
  `FieldPrimitives`, `Dimens`, `ObserveDashboardSummaryUseCase`), the `prototype` build type,
  moving `DashboardViewModel` off repositories, the catalog v36 work already in the tree.

## 2. Verified context
- Read (ui-lab): `DashboardScreen.kt` (1246 lines), `DashboardViewModel.kt`,
  `components/HomeHeaderImage.kt`, `components/HomeHeaderBanner.kt`,
  `domain/usecase/reports/ObserveHomeInsightsUseCase.kt`, `ObserveEventHistoryUseCase.kt`,
  `ui/history/EventHistoryScreen.kt` + `ViewModel`, diffs of `NavGraph.kt`, `Screen.kt`,
  `RosterComponents.kt`, `Color.kt`, `design.md`; `res/drawable-nodpi/home_header_banner.webp`
  (2000×1000).
- Confirmed on Field master: `PeopleRepository.getIndividualsInGroup`, `getGroupAthleteCounts`;
  `TestingRepository.getAllResults`, `getTestsForEvent`; `GetAthleteRadarDataUseCase`;
  `FitnessTest.readingRules`; `ui/theme/PressInteraction.kt`; `Screen.SessionReport.createRoute(groupId, sessionId)`,
  `Screen.AthleteDashboard.createRoute(athleteId, contextSessionId)`, `Screen.CreateEvent.createRoute()`.
  Test fakes exist: `FakePeopleRepository`, `FakeTestingRepository`, `FakeStandardsRepository`.
- **No schema change.** Database stays at 18; no migration; no prepackaged-DB rebuild.
- **Drift noticed**
  - `RosterComponents.kt` moved on master since ui-lab branched (commit `1076069`, edit athlete):
    the tile change must be applied by hand, not by copying the file.
  - `DashboardViewModel` injects `PeopleRepository`, `TestingRepository` and
    `data.storage.OnboardingPreferencesStore` (a `data.*` import in `ui/`). Pre-existing; left as is.
  - ui-lab leaves the leaderboard picker reachable by nothing (`OnLeaderboardClick` is never sent
    once the Leaderboard tile is gone) and `OnAnalyticsClick` unused. Removed in the port
    (`showLeaderboardPicker`, `LeaderboardEventPickerSheet`, both actions).
  - `Color.kt` says "AUTO-GENERATED from design.md": the orange change goes in both.

## 3. Files
| Action | Path | Purpose |
|---|---|---|
| MODIFY | `ui/dashboard/DashboardScreen.kt` | ui-lab layout; header swapped for live `HomeHeader`; dead picker removed |
| MODIFY | `ui/dashboard/DashboardViewModel.kt` | `insights`, `isInsightsLoading`, `OnHistoryClick`, `OnOpenAthleteClick`; drop picker state |
| NEW | `ui/dashboard/components/HomeHeader.kt` | text-free art + live date/greeting/counts + gear |
| NEW | `res/drawable-nodpi/home_header_art.webp` | the mockup with its text painted out (2000×1000) |
| NEW | `domain/usecase/reports/ObserveHomeInsightsUseCase.kt` | copied from ui-lab |
| NEW | `domain/usecase/reports/ObserveEventHistoryUseCase.kt` | copied from ui-lab |
| NEW | `ui/history/EventHistoryScreen.kt`, `EventHistoryViewModel.kt` | copied from ui-lab |
| MODIFY | `ui/navigation/Screen.kt`, `NavGraph.kt` | `EventHistory` route; Home → History / Athlete |
| MODIFY | `ui/theme/Color.kt`, `design.md` | orange `#CC4B00`; §15 Home + History doc |
| MODIFY | `ui/roster/RosterComponents.kt` | tile always blue (hand-applied) |
| NEW | `test/.../domain/usecase/reports/ObserveHomeInsightsUseCaseTest.kt`, `ObserveEventHistoryUseCaseTest.kt` | rules below |

(`HomeHeaderImage.kt` and `HomeHeaderBanner.kt` are not ported: the first bakes in the name, the
second is superseded by `HomeHeader`.)

## 4. Contracts
Use-case types are taken verbatim from ui-lab (`HomeInsights`, `AthleteRadarPreview`,
`LeaderboardPreview`, `LeaderboardPreviewEntry`, `EventHistoryItem`).

```kotlin
// ui/dashboard/components/HomeHeader.kt
@Composable
fun HomeHeader(
    coachFirstName: String,          // "" → "Coach"
    athleteCount: Int,
    eventCount: Int,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
)

// DashboardUiState: ui-lab's, minus showLeaderboardPicker
// DashboardAction: ui-lab's, minus OnLeaderboardClick, OnDismissLeaderboardPicker, OnAnalyticsClick
```

## 5. Implementation, layer by layer
1. **Art asset.** From `home_header_banner.webp`, paint out the three text blocks (date,
   greeting, counts) and the "Field — Testing" title + logo with OpenCV inpainting from the
   surrounding gradient, keeping the line figures, swirls and gear disc. Save as
   `home_header_art.webp`. Check the result by eye before going on.
2. **Domain.** Copy both use cases unchanged.
3. **Presentation.** Port ui-lab's ViewModel and Screen; replace `HomeHeaderImage` with
   `HomeHeader(uiState.coachFirstName, uiState.activeAthletes, uiState.scheduledTestCount, …)`.
4. **HomeHeader.** `BoxWithConstraints`, 2:1, capped at 720 dp and centred, `RoundedCornerShape(10%)`.
   Over the art: logo + "Field — Testing" top-left, gear in a 48 dp target top-right
   (contentDescription "Settings"), and bottom-left the date (`EEEE, d MMM`, upper-case), greeting
   (`Good morning/afternoon/evening, <first name>`, `maxLines = 1`, ellipsis, `heading()`), and
   `countOf(n, "Athlete") • countOf(n, "Event")`. Text sizes scale with the banner width so a
   360 dp phone and a tablet both match the mockup's proportions; text stays in the left ~60 %
   so it never runs into the figures.
5. **History + nav.** Copy screen/VM; add `Screen.EventHistory`, wire `NavGraph` exactly as ui-lab.
6. **Orange + roster.** `Color.kt` and `design.md` table to `#CC4B00`; roster tile per ui-lab diff.
7. **design.md §15**, adjusted: header is art + live text, not a fixed picture.

## 6. Constraints for this change
- **Zone colours stay out of decoration.** Podium, confetti and avatars use brand colours only;
  nothing on Home re-types the 80/40 thresholds.
- **Readings, not rows.** The leaderboard preview goes through `toReadings` (weaker side's best on
  bilateral tests); scores print via `formatScore`. Don't "simplify" this in the port.
- **Counts use `countOf`.** ui-lab's banner wrote `"$athleteCount Athletes"` — "1 Athletes".
- **Commit only this work.** The working tree carries uncommitted catalog v36 changes; stage files
  by path and leave those untouched.

## 7. Verification
- **Unit:** `ObserveHomeInsightsUseCaseTest` — latest group session with results wins; non-members
  excluded; lower-is-better test ranks ascending; bilateral test ranks by weaker side; radar picks
  the most recently graded athlete and ignores ungraded results; empty DB → both null.
  `ObserveEventHistoryUseCaseTest` — newest first; group event "x of y" and `isIncomplete`;
  solo event picks its athlete.
- **Build:** `gradlew assembleDebug`, then `gradlew test`.
- **Manual (emulator):** fresh install → empty Insights placeholders, "Start here" visible, header
  says "Good …, <your name>" and "0 Athletes • 0 Events"; add athletes + run a group session →
  podium fills, tap opens that event's leaderboard; radar tap opens the athlete; History lists the
  event, tap opens its session report; dark theme; tablet width (header capped and centred);
  roster restricted athlete shows blue tile + warning icon; orange buttons elsewhere look right.
