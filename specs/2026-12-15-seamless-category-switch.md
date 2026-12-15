# Plan: Seamless category switching in the Tests Library

## Context
Tests Library is a single-open accordion: opening category B closes the open category A.
Two earlier fixes stopped the view landing at the bottom of B and removed the long scroll
back up. One jerk is left, and the coach can see it. Picture A's last test in the middle of the
screen with B's header below it, then a tap on B:

- Frame 0: B's header sits mid-screen.
- Frame 1: A's videos **vanish in one frame**. There isn't enough content left above B to keep
  its header in place, so the list hits its top and B's header **teleports** about 700 px up.
- Then a short smooth scroll takes it to the top.

That one-frame removal of A is the jerk. Verified from screen-recording frames
(`sheet.png`, frames 0→1).

**What the research says** (Compose community threads, Android lists docs):
- The usual way to animate an accordion in a `LazyColumn` is to animate the section's content
  height (`AnimatedVisibility` with `expandVertically`/`shrinkVertically`, or
  `animateContentSize`) **inside** each item.
- `animateItem()` only animates items being added, removed or moved. It doesn't animate height
  changes, and it's reported to fight with size animations.

On its own, a height animation would still drift. A shrinking section above the visible area
moves whatever sits below it, which is the "push" you described. Seamless switching needs one
more piece: **the list has to follow B's header through the whole transition, frame by frame**,
not just once at the start.

**Intended result:** one continuous motion. A's tests fold away above, B's tests unfold below,
and B's header glides from where you tapped to the top of the list. Nothing teleports.

## Approach
All changes are in one file: `app/src/main/java/com/vamshi/field/ui/testlibrary/TestLibraryScreen.kt`
(`TestLibraryBody`). No ViewModel, domain or database changes, and no new dependencies.

1. **Animate the section body instead of toggling it.** Replace `if (isExpanded) { Divider + tests Column }`
   (around line 296) with
   `AnimatedVisibility(visible = isExpanded, enter = expandVertically(FieldMotion.defaultSpatial()) + fadeIn(FieldMotion.defaultEffects()), exit = shrinkVertically(FieldMotion.defaultSpatial()) + fadeOut(FieldMotion.defaultEffects()))`.
   - This reuses the existing motion tokens in `ui/theme/Motion.kt` (`FieldMotion`), so it matches
     the app's M3 Expressive springs.
   - The same `AnimatedVisibility` + `isExpanded` pattern already exists in `ui/roster/RosterComponents.kt:485`.
   - The outer `Surface` (border and shadow) grows and shrinks with its content, so the card
     keeps its look.
2. **Drive the header glide with one animation that follows the header each frame.** Add
   `val headerGlide = remember { Animatable(0f) }`. On tap, in `onToggleCategory`, when opening:
   - Read B's header offset `y0` from `listState.layoutInfo.visibleItemsInfo` (as today).
   - Call `listState.requestScrollToItem(indexB, -y0)` before `onAction`, so the first frame
     doesn't move (as today).
   - `scope.launch { headerGlide.snapTo(y0); headerGlide.animateTo(0f, FieldMotion.defaultSpatial()) { listState.requestScrollToItem(indexB, -value.roundToInt()) } }`.

   Each frame this re-anchors the list on B's header at the glided position, so A shrinking
   above can no longer push it. When there isn't enough content above to hold the header at
   that height, the list clamps it at the top. Because A shrinks smoothly, that clamped
   position also changes smoothly. That's how the old one-frame teleport turns into a glide.
   Because the glide and the fold use the same spring, they settle together.
   - Launching a new glide cancels any previous one (`Animatable` handles this: a second tap
     mid-animation just retargets).
   - If the coach drags the list during the glide, stop following: cancel the job when
     `listState.isScrollInProgress` turns true from a user drag (check with
     `listState.interactionSource` drag interactions).
3. **Remove what this replaces:** the `LaunchedEffect(uiState.expandedCategoryId)` block and the
   `scrolledForCategoryId` state. The glide now covers "move the opened header to the top", and
   returning to the screen won't re-scroll, because nothing runs on composition.
4. **Closing the open category** (tap its own header): no glide. Its body just shrinks below
   the header, which stays still because it's above the part that changes.
5. Update the block comment above `onToggleCategory` to describe the two-part mechanism
   (animated body plus a per-frame header anchor), so nobody "simplifies" it back.

Not in scope:
- Splitting the list into one item per test with `animateItem()`. That's a bigger rewrite of
  the card styling, and from my reading of Compose (not checked on device) `requestScrollToItem`
  resets item animations, which would bring the jump back.
- Moving the per-category `filter` out of composition (the drift I mentioned before). It
  doesn't run per frame here, because the glide never recomposes.

Once you approve, I'll also save a copy of this plan to `specs/2026-12-15-seamless-category-switch.md`.

## Verification
1. `gradlew installDebug` on the running emulator (`D:\Android\Sdk\platform-tools\adb.exe`).
2. Re-record your exact scenario: open Cardiovascular, drag until its last test (Yo-Yo) is
   mid-screen, then `screenrecord` while tapping Muscular Strength's header. Pull the clip and
   build the frame contact sheet with the existing cv2 script in the session scratchpad.
   **Pass:** Muscular Strength's header moves up a little each frame, with no single-frame
   jump (today's frame 0→1 jumps about 700 px), and A's tests visibly fold rather than vanish.
3. Repeat in the other direction: with Muscular Strength open, tap Cardiovascular above it.
   **Pass:** Cardiovascular's header never moves down, and its tests unfold below it.
4. Check three more cases:
   - First open with nothing open: header glides to the top, tests unfold.
   - Closing the open category: smooth shrink, no scroll.
   - Tapping a third category during a glide: retargets smoothly.
5. Open a test's detail and come back: no unexpected scroll. The video play button still
   opens the player.
6. `gradlew test` still passes. This is a UI-only change, so there's no new unit test. The
   frame check is the regression check.

## Revision after device testing (what actually shipped)
Step 2 as planned (a per-frame `requestScrollToItem(index, -y)` glide) **failed on device**:
negative offsets don't hold the header in place. The list jumped to the top of the open
category, and that category's shrink then pulled everything below it, so the header first
dropped off-screen. Replaced with:

- **Hold the old category open while it's on screen.** Local `collapsingId` state keeps A
  rendered as expanded if it sits above B.
- **Scroll the tapped header to the top.** `listState.animateScrollBy(header.offset,
  FieldMotion.defaultSpatial())`, while B unfolds below its header. Nothing above B changes,
  so nothing pushes.
- **Close A once it's off-screen.** In `finally`, pin with `requestScrollToItem(firstVisibleItemIndex,
  firstVisibleItemScrollOffset)` (positive offset) and clear `collapsingId` in the same frame.
  Content before the first visible item can resize without moving anything on screen. The pin is
  skipped if the coach is mid-drag, and a token stops a superseded tap from clearing a newer one.
- **Fold from the top.** `expandVertically(expandFrom = Top)` / `shrinkVertically(shrinkTowards = Top)`.
  The default (Bottom) slid the tests past the header while it grew.

Verified with 5× slowed animations and frame sheets: the header moves up a little each frame,
with no single-frame jump. Also checked the reverse direction, closing, and returning from detail.
Known edge, not handled: when the target is near the end of the list, there may not be enough
room to scroll the header fully to the top. A then closes while still partly visible.
