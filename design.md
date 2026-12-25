# Field Design System & UI Architecture

This document serves as the single source of truth for the UI/UX design and frontend architecture of the Field application. Future UI changes, component modifications, and flow optimizations should be driven by the rules and structures defined here.

## 1. Design System Overview

- **Architecture Strategy**: The UI is built using **Jetpack Compose** and **Material 3**, strictly adhering to **Clean Architecture**. The Presentation layer is completely decoupled from the Data layer.
- **State Management**: Implements Unidirectional Data Flow (UDF). ViewModels expose a single immutable `StateFlow<UiState>` and receive user intents through a sealed `ScreenAction` interface.
- **Design Philosophy**: 
  - **Performance-Driven Visuals**: The app relies heavily on color-coded zones to instantly convey fitness performance percentiles (Green ≥80, Yellow 40-79, Red <40, Grey = no norm).
  - **Offline-First & Durable**: UI interactions are designed to persist to local Room SQLite databases efficiently, ensuring no data loss during live physical testing.
  - **Action Isolation**: Critical data entry is currently isolated in modal dialogs to prevent accidental input during active sports scenarios.
- **Typography**: **Plus Jakarta Sans**, bundled in `res/font/` (Regular, Medium, SemiBold, Bold, ExtraBold) and wired in `ui/theme/Type.kt`. It is bundled, not fetched through the Google Fonts provider, because a downloadable font falls back to Roboto when the first launch is offline. The family stops at ExtraBold (800); `FontWeight.Black` maps to the ExtraBold file. Display, headline and `titleLarge` styles use tabular figures (`tnum`) so scores line up. Licence: `assets/licenses/OFL-PlusJakartaSans.txt` (SIL OFL 1.1).

## 2. Information Architecture

### Core Entities
- **Individual (Athlete)**: The base unit of measurement. Includes profile data and critical medical alert flags.
- **Group (Roster)**: A collection of Individuals.
- **FitnessTest**: Defines what is being measured, its unit, valid bounds, and input paradigm (e.g., manual vs stopwatch).
- **TestingEvent**: A live session mapping specific Tests to a Group.
- **TestResult**: The recorded outcome (raw score and percentile) of an Individual in a Test.

### Data Flow
`UI Interaction` → `ViewModel.onAction(intent)` → `UseCase execution` → `Room DB (Persistence)` → `StateFlow Update` → `UI Recomposition`.

## 3. Screen Inventory

| Screen Name | Route / Path | Purpose | Key Components | Entry/Exit Points |
|---|---|---|---|---|
| **Dashboard** | `dashboard` | Home hub: Testing, Insights, Quick Actions (see §15) | `HomeHeader`, `LazyVerticalGrid` | Entry: App Launch / Exit: To any module |
| **EventHistory** | `event_history` | Every testing event, newest first, by month | `AppTopBar`, `LazyColumn` | Entry: Home → Quick Actions → History / Exit: SessionReport, AthleteDashboard, CreateEvent |
| **Roster** | `roster` | Group and athlete management | `ListDetailPaneScaffold` | Entry: BottomNav |
| **Athletes** | `athletes` | Read-only global athlete list | `LazyColumn` | Entry: BottomNav |
| **TestLibrary** | `test_library` | Categorized list of all fitness tests | `ListDetailPaneScaffold` | Entry: Dashboard |
| **CreateEvent** | `create_event` | Setup new testing session | Form Inputs | Entry: Dashboard / Exit: TestingGrid |
| **TestingGrid** | `testing_grid/{eventId}/{groupId}` | Live data entry interface | `AthleteRow`, `ScoreCell`, `ScrollableTabRow` | Entry: CreateEvent / Exit: Leaderboard, Report |
| **Stopwatch** | `stopwatch/...` | Live timing capture | Stopwatch Timer UI | Entry: TestingGrid |
| **AthleteDashboard**| `athlete/{athleteId}` | Individual profile & history | `ListDetailPaneScaffold`, Charts | Entry: Athletes, TestingGrid |
| **Auth Screens** | `sign_in`, `sign_up` | Authentication gates | Forms | Entry: Cold Start |

## 4. User Flows (Derived from Code)

### Live Testing Flow
1. **Context**: User is on `TestingGridScreen`.
2. **Test Selection**: User swipes or taps a test category via `ScrollableTabRow`.
3. **Target Selection**: User taps an empty `ScoreCell` on an `AthleteRow`.
4. **Method Choice**: If the test supports timing, `TimingChoiceDialog` asks: "Stopwatch" or "Manual".
5. **Data Entry**: `ScoreEntryDialog` opens (modal).
6. **Persistence**: User inputs data and taps "Save" or "Save & Next".
7. **Resolution**: Dialog dismisses (or cycles to next athlete), UI recomposes with the colored `ScoreCell`.

*Friction Points*: The requirement to open a modal dialog for every single manual entry adds significant interaction cost. While "Save & Next" helps, the workflow is interrupted compared to inline spreadsheet-style data entry.

## 5. Component Architecture

### Reusable UI Components
- **`AppTopBar`** 
  - *Purpose*: Standardized top app bar navigation.
  - *Props*: `title`, `navigationIcon`, `actions`.
- **`AthleteRow`**
  - *Purpose*: Renders an athlete's identity and their score for a specific test.
  - *Props*: `athlete`, `test`, `savedResult`, `onCellClick`, `onAthleteClick`.
  - *Variants*: Displays a warning icon if the athlete has a medical alert.
- **`ScoreCell`**
  - *Purpose*: Visual block rendering the raw score and applying the performance color zone background.
  - *Props*: `savedResult`, `onClick`, `onLongPress`.
- **`ScoreEntryDialog`**
  - *Purpose*: Modal for capturing and validating numeric/time data.
  - *Props*: `inputParadigm`, `currentResult`, `validMin`, `validMax`, `onSave`, `onSaveAndNext`.
- **`TestInputSwitcher`**
  - *Purpose*: Dynamically swaps the input keyboard/layout based on the test type (numeric vs time).

## 6. Layout & Interaction Patterns

- **Layout Strategies**: 
  - **Cards & Rows**: Core list elements (athletes) are wrapped in `Card` for elevation and grouping.
  - **Adaptive Panes**: Newer architectural screens (Roster, AthleteDashboard) utilize `ListDetailPaneScaffold` to adapt to tablets, but `TestingGrid` currently does not.
- **Navigation Behavior**: ViewModels are navigation-agnostic. They emit callback intents (e.g., `TestingGridAction.OnNavigateBack`), and the Compose layer handles the actual `NavController` routing.
- **State Handling**: A unified `UiState` data class encapsulates all possible screen states (`isLoading`, `errorMessage`, `editingCell`), avoiding multiple independent reactive streams.

## 7. Live Testing Screen Deep Analysis (Critical Section)

### Current Structure
The `TestingGridScreen` operates as a scaffold containing a `ScrollableTabRow` for selecting the active `FitnessTest` and a `LazyColumn` for iterating through `Individuals`.

### Data Entry Model
It utilizes a distinct modal entry model. Interaction on the grid does not permit direct typing; it acts as a trigger to summon `ScoreEntryDialog`.

### Scalability Limitations (30-50 Athletes)
The codebase exhibits a critical performance limitation:
1. **O(N) Lookups in Render Phase**: Inside `TestingGridComponents.kt`'s `LazyColumn`, the code executes `gridData.results.find { it.individualId == athlete.id }` for every single athlete row during rendering. For 50 athletes and large result sets, this causes severe recomposition lag.
2. **Missing Lazy Keys**: The `items(gridData.students)` lacks a `key` parameter. When a single score is saved, Compose is forced to recompose the entire list rather than just the updated row.

### UX Issues
The modal-heavy approach guarantees input safety but sacrifices speed. Evaluating 40 athletes requires a minimum of 80 discrete taps (Tap cell -> Tap Save -> Tap cell).

## 8. Data Persistence Behavior

- **Trigger**: Data is persisted immediately upon explicit user confirmation ("Save" button in `ScoreEntryDialog`).
- **Mechanism**: The ViewModel's `saveScore` function executes `RecordTestResultUseCase` inside `viewModelScope.launch`.
- **Discrepancy**: While architectural documents (`DEVELOPMENT_CONTEXT.md`) reference a pending staging table (`StagePendingEntryUseCase`) and a bulk "Submit All" flow, the current implementation in `TestingGridViewModel.kt` executes immediate writes directly to the finalized `TestResult` table.

## 9. Design Inconsistencies & UX Gaps

- **Adaptive Layout Mismatch**: While `RosterScreen` uses `ListDetailPaneScaffold`, the most complex screen (`TestingGrid`) is relegated to a simple `LazyColumn`, missing an opportunity to display athlete details alongside the grid on tablets.
- **Anti-Pattern (State Mapping in UI)**: The UI layer is calculating test completion progress and matching athletes to results. This logic belongs in the ViewModel or UseCase to emit a pre-processed `List<AthleteRowState>`.
- **Data Entry Friction**: The reliance on `AlertDialog` for rapid data entry creates a bottleneck.

## 10. Implicit Design Rules (Extracted)

1. **"ViewModels Do Not Navigate"**: Navigation is handled strictly via sealed action classes returned to the UI layer.
2. **"Colors Dictate Performance, Not Branding"**: Green, Yellow, and Red are reserved exclusively for physiological performance zones and medical alerts, never for generic primary buttons.
   - The reverse also holds: brand orange (`SportOrange`) means "start something" and is used only on primary start actions. Warning flags, selected navigation and chart lines take zone tokens or `colorScheme.primary`, never orange, because orange sits close enough to Healthy-yellow text to be misread as a zone.
   - The skill radar always shows every axis; vertices and outline are drawn only for tested axes, and untested axes show "—". Never plot an untested axis at a placeholder value.
3. **"Medical Alerts supersede UI space"**: If an athlete has an alert, a warning icon must prefix their name across all list views.
4. **"Explicit Commits"**: Data is never auto-saved on text change; it always requires a button press.

## 11. Recommendations for Design System Evolution

- **Normalize Patterns**: Enforce standard `key = { it.id }` tracking in all `LazyColumn` components across the app to resolve scroll jank.
- **Improve Scalability**: Shift the `List.find()` result matching logic out of the Compose function. The `GetTestingGridDataUseCase` should construct a `Map<String, TestResult>` or a flattened UI model.
- **Reduce Complexity**: Redesign `TestingGridScreen` to support **inline cell editing** (spreadsheet style) to eliminate the modal dialogs for tests using the `MANUAL_ENTRY` paradigm.

## 12. Color Palette

The app reads this markdown table during the Gradle `preBuild` phase to auto-generate `Color.kt`. **Do not alter the format of this table.**
To change the app's colors, modify the Hex values here and rebuild the app.

| Name | Hex |
|---|---|
| ElectricBlue | #0052FF |
| DynamicOrange | #FFCC4B00 |
| AquaCyan | #00D1FF |
| NavyVariant | #1B263B |
| SportBlue | #0052FF |
| SportOrange | #FFCC4B00 |
| SportOrangeContainer | #FFF4EC |
| PeachIconBg | #F6D0C0 |
| BlueIconBg | #C7D7FF |
| SurfaceWhite | #FFFFFF |
| BackgroundLight | #F7F9FA |
| TextPrimary | #111827 |
| TextSecondary | #6B7280 |
| OutlineGrey | #E5E7EB |
| PerformanceGreen | #E8F5E9 |
| PerformanceGreenText | #1B5E20 |
| PerformanceGreenBorder | #A5D6A7 |
| PerformanceYellow | #FFFDE7 |
| PerformanceYellowText | #8A6A00 |
| PerformanceYellowBorder | #FFF59D |
| PerformanceRed | #FFEBEE |
| PerformanceRedText | #B71C1C |
| PerformanceRedBorder | #EF9A9A |
| PerformanceGrey | #FAFAFA |
| PerformanceGreyText | #757575 |
| PerformanceGreyBorder | #EEEEEE |
| PerformanceGreenDark | #14532D |
| PerformanceGreenTextDark | #86EFAC |
| PerformanceGreenBorderDark | #166534 |
| PerformanceYellowDark | #713F12 |
| PerformanceYellowTextDark | #FDE047 |
| PerformanceYellowBorderDark | #854D0E |
| PerformanceRedDark | #7F1D1D |
| PerformanceRedTextDark | #FDA4AF |
| PerformanceRedBorderDark | #991B1B |
| PerformanceGreyDark | #374151 |
| PerformanceGreyTextDark | #D1D5DB |
| PerformanceGreyBorderDark | #4B5563 |

> `PerformanceYellowText` is a deep gold (`#8A6A00`, hue 46°, ≥4.8:1 on the chip, card and page backgrounds). The previous `#F57F17` read as orange beside `SportOrange` and only reached 2.6:1 contrast. Keep Healthy text in the yellow hue family and at ≥4.5:1; pure yellow text is unreadable on light surfaces.

## 13. Design Control Layer (Rules for Agents/Engineers)

When modifying the UI, the following strict rules apply based on this document:

1. **Layout Paradigm Shifts**: 
   - If transforming `TestingGrid` to an adaptive layout, you MUST implement `ListDetailPaneScaffold` to match `RosterScreen.kt` and `TestLibraryScreen.kt`.
2. **Component Updates**:
   - If the data entry model shifts from Modal → Inline, you MUST update `AthleteRow.kt` and `ScoreCell.kt` to handle focus and keyboard IME actions, and immediately deprecate `ScoreEntryDialog`.
3. **Performance Color Updates**:
   - Thresholds live in `domain/model/reports/PerformanceThresholds.kt` and nowhere else. `ScoreCell` and every other zone-coloured surface get their colours from `performanceZoneColors(...)` in `ui/theme/PerformanceZoneColors.kt`. The UI must never calculate its own percentiles or re-type the thresholds — that is exactly how the grid drifted to 60/30 while the reports stayed at 80/40.
4. **State Management**:
   - If addressing the O(N) lookup scalability limitation, you MUST modify `TestingGridViewModel` and `GetTestingGridDataUseCase`—do NOT attempt to fix it by writing complex memoization within `TestingGridComponents.kt`.

## 14. Traceability Requirement

- **Routes**: `ui/navigation/Screen.kt`
- **Testing UI Context**: `ui/testing/TestingGridScreen.kt`, `ui/testing/TestingGridComponents.kt`
- **Testing Logic**: `ui/testing/TestingGridViewModel.kt`
- **Global Context**: `DEVELOPMENT_CONTEXT.md`
- **Home**: `ui/dashboard/DashboardScreen.kt`, `ui/dashboard/components/HomeHeader.kt`, `ui/dashboard/DashboardViewModel.kt`, `domain/usecase/reports/ObserveHomeInsightsUseCase.kt`
- **History**: `ui/history/EventHistoryScreen.kt`, `ui/history/EventHistoryViewModel.kt`, `domain/usecase/reports/ObserveEventHistoryUseCase.kt`

## 15. Home Screen (from ui-lab, 2026-12-25)

Home keeps the 1.0.8 visual language (white surfaces, 1 dp outline at 12 % alpha, 22–24 dp corners, round tinted icon wells in `BlueIconBg` / `PeachIconBg`, `pressInteraction` press feedback) and groups the features by what the coach is doing. Top to bottom:

1. **Header** (`components/HomeHeader.kt`): the ui-lab mockup's illustrated banner with **live text**. The art is `res/drawable-nodpi/home_header_art.webp` (2000×1000): a blue → brand-orange gradient with swirls, line figures of real Field tests (sprint, vertical jump, coach with stopwatch, cone-and-ladder drill) and track lanes, with the mockup's text, logo and gear painted out. Over it, in Compose: the logo and "**Field** — Testing" top-left, a white Settings disc top-right (48 dp target, announced "Settings"), and bottom-left the date ("FRIDAY, 25 DEC"), "Good morning / afternoon / evening, <coach's first name>" (falls back to "Coach"; up to two lines; a heading for TalkBack) and "5 Athletes • 12 Events" via `countOf`. All sizes are fractions of the banner width measured off the mockup; the text block keeps to the left 70 % so it never runs into the figures. The banner is at least 2:1, grows taller (art cropped from the right) when text needs more room, is clipped at 10 % corner radius to hide the art's white corners, and is capped at 720 dp and centred on tablets. There is no separate top bar.
2. **"New to Field? Start here"** link to How to use. Hidden once there is at least one athlete and one event. The dismissable Getting Started checklist follows it, unchanged.
3. **Testing**: three ways to test, deliberately unequal.
   - **Group Testing**: the most prominent card, drawn like a sticker. It has a flat `SportOrange` face, a darker rim and a thick bottom lip. Oval running-track lanes with lane dots come in from the top-right, behind an illustrated cream stopwatch and whistle with dark outlines, a small runner and yellow sparkles. Then the title, "Launch a live testing session", and a full-width white **Start Session →** pill with its own lip.
   - **Individual Test** and **Quick Test**: two equal white cards side by side, each with a rounded-square icon tile (blue / peach), an arrow, a bold title and one line. They share the sticker rim and lip, tinted with their accent (blue / orange).
4. **Insights**: two illustrated cards side by side, 212 dp tall, both from real data (`ObserveHomeInsightsUseCase`), never sample data. Both use the sticker treatment in their own accent (peach under the Leaderboard, blue under the Radar).
   - **Leaderboard** (warm: `SportOrangeContainer` card, trophy, confetti streamers): a podium in the order 2nd · 1st · 3rd, with initials avatars (orange / blue / cyan), first names and numbered steps, and the test name underneath. Data: the top three of the most recent group session that has results, on the event's first test, group members only, results reduced through `toReadings` and ranked in the test's better direction. Tap: that event's full leaderboard.
   - **Athlete Stats** (cool: light-blue card): one real athlete's radar, never a squad average, with the athlete's first name in a pill. The athlete is the one most recently graded (latest session date, then entry time, results with a percentile only). The spokes come from `GetAthleteRadarDataUseCase`, so the card always matches that athlete's own dashboard. Short spoke labels ("Cardio", "Strength", "Musc. Endur.", …; custom categories keep a short name or their first word). Untested spokes keep a faded label but get no vertex; below three tested spokes only the dots are drawn. Tap: Reports › Athlete Profile with that athlete selected (switch athletes there).
   - While loading, both cards are empty. With no data, each card says when it will fill ("The top three appear after your first group session" / "An athlete's profile appears after their first graded test").
   - Confetti, podium and avatar colours are brand colours (orange, blue, cyan). Performance zone colours (green / yellow / red) are never used decoratively here.
5. **Quick Actions**: the 1.0.8 round-icon tiles in a 2 × 2 grid: Roster, Tests Library, Recommendations, **History**. Reports is not repeated (it is a bottom-nav tab). The Leaderboard tile and its event-picker sheet are gone: the Insights podium opens the leaderboard.

**History** (`event_history`): every testing event, newest first, grouped by month. Each event is a white 1.0.8 card with a round icon well (blue group icon for a group session, peach person icon for an individual or quick test), the name, and "Thu 24 Dec • group" or "Individual • athlete". An unfinished group session adds "x of y logged" and an "In progress" chip. A group event opens its session report; an individual one opens that athlete's dashboard for that session. Empty state: "No events yet" with **Start a session**.

**Brand orange (2026-12-25):** `SportOrange` and `DynamicOrange` (the theme's `secondary`) are both `#CC4B00` everywhere in the app; they were `#FF5E00`. The deeper tone carries white text at about 4.6:1 (the old one about 3:1), so orange buttons and badges with white labels pass AA. Trade-off: orange as text or an icon on the dark background drops from about 5.7:1 to about 3.8:1 — fine for icons and large text, not for small orange body text in dark theme.

**Tablets and dark theme:** Home is one centred column at most 720 dp wide, the header's own cap, so cards never stretch across a tablet; the side margins are grid padding, so they still scroll. Quick Actions sit 4 across when the column is at least 600 dp wide, otherwise 2 × 2. Header text carries a soft black shadow (35 %, 8 px blur) so it stays legible where it crosses the art's swirls. In dark theme the Insights radar shape is Electric Blue lifted 40 % toward white; plain Electric Blue barely shows on the dark card.

**Sticker treatment:** the Group Testing hero, the Individual / Quick test cards and both Insights cards share one look: a darker rim (the card's accent mixed 45 % into its fill) and a 5–6 dp bottom lip in the same tone. The Quick Actions tiles keep the plain 1.0.8 card.

**Roster athlete card (2026-12-25):** the initials tile is always blue, including for athletes with a medical alert or restriction. The red warning icon beside the name is the single medical flag on the card.
