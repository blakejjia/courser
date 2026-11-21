# Design Doc: Unified Header & CourseTile Reuse for Today's Learn & Daily Goal Settings

**Date**: 2026-11-21  
**Status**: Approved  
**Author**: Antigravity & User  

---

## 1. Intent & Why

In Courser, the "Today's Learning Goal" page (`DailyGoalSettingsScreen`) and "Today's Learn" page (`TodaysLearnScreen`) are visually and architecturally disjointed from the rest of the application:
1. `DailyGoalSettingsScreen` reimplemented an ad-hoc list item with `OutlinedCard` + `ListItem` + a generic round `AutoStories` icon, ignoring the universal `CourseTile` used everywhere else (`HomeScreen`, `LibraryScreen`, `PlaylistContainer`).
2. Both screens use a plain `CenterAlignedTopAppBar` instead of the expressive, collapsible header (`CollapsibleCommonTopBar`) adopted across Courser's secondary/detail screens.
3. `TodaysLearnScreen` uses `CourseTile` but fails to surface each course's daily target count (`X/day`) in its subtitle or metadata.

By refactoring both screens to reuse `CollapsibleCommonTopBar` and `CourseTile`, we achieve 100% visual and interactive consistency across Courser, delete redundant custom UI code, and make daily goals clear and actionable.

---

## 2. Goals & Non-Goals

### Goals
- **Eliminate duplication**: Remove the custom `OutlinedCard + ListItem` implementation in `DailyGoalSettingsScreen`.
- **Reuse `CourseTile`**: Render courses in both `DailyGoalSettingsScreen` and `TodaysLearnScreen` using `CourseTile`.
- **Support Custom Subtitles**: Extend `CourseTile` with an optional `customSubtitle: String? = null` parameter (100% backward-compatible, default `null`) to display targets like `"2/day • 35 lessons"`.
- **Harmonize Top Bars**: Adopt `CollapsibleCommonTopBar` in both `DailyGoalSettingsScreen` and `TodaysLearnScreen` with responsive title/subtitle collapsing.
- **Maintain Clear Click Actions**:
  - In `DailyGoalSettingsScreen`: clicking `CourseTile` opens `SetCourseTargetDialog` to adjust the daily target or remove the course.
  - In `TodaysLearnScreen`: clicking `CourseTile` opens `EditCourseGoalDialog` to modify target or remove, while the play button plays the course.

### Non-Goals
- Altering data layer persistence or DataStore/Room logic (`DailyGoalViewModel`, `UserPreferencesRepository`).
- Breaking or modifying existing `CourseTile` behavior in `HomeScreen`, `LibraryScreen`, or `PlaylistContainer`.

---

## 3. Approaches Considered

- **Approach 1 (Isolated Fix on `DailyGoalSettingsScreen`)**:
  Only refactor `DailyGoalSettingsScreen` to reuse `CourseTile` and `CollapsibleCommonTopBar`, leaving `TodaysLearnScreen` as-is.
  *Tradeoff*: Simpler diff, but leaves `TodaysLearnScreen` inconsistent with its own sub-screen.
- **Approach 2 (Deep Unification - Selected)**:
  Harmonize both `DailyGoalSettingsScreen` and `TodaysLearnScreen` to use `CollapsibleCommonTopBar` and `CourseTile` with custom subtitles.
  *Tradeoff*: Touches two screens, but delivers complete consistency and clarity across the entire daily study workflow.

---

## 4. Detailed Component Changes

### 4.1 `CourseTile.kt`
- Add optional `customSubtitle: String? = null` (defaults to `null`). If non-null, use `customSubtitle`; otherwise fall back to `subtitleText` (`"${playlist.songIds.size} total"`).
- Add optional `trailingAction: (@Composable () -> Unit)? = null` (defaults to `null`). If non-null and not in reorder mode, rendered in the action row.

### 4.2 `DailyGoalSettingsScreen.kt`
- Replace `CenterAlignedTopAppBar` with `CollapsibleCommonTopBar`:
  - Title: `"Today's Learning Goal"`
  - Subtitle: `"${courseTargets.size} in plan • ${sortedCourses.size} total"`
  - Nested scroll connection coordinating top bar collapsing with `CourserLazyColumn`.
- Replace `items(sortedCourses)` card rendering:
  - Call `CourseTile`:
    - `playlist = course`
    - `isSelected = isInPlan`
    - `customSubtitle = if (isInPlan) "$currentTarget/day • ${course.songIds.size} lessons" else "${course.songIds.size} lessons"`
    - `onClick = { selectedCourseForGoal = course }`
- Delete all unused `ListItem` / `OutlinedCard` code.

### 4.3 `TodaysLearnScreen.kt`
- Replace `CenterAlignedTopAppBar` with `CollapsibleCommonTopBar`:
  - Title: `"Today's Learn"`
  - Subtitle: `"${plannedCourses.size} planned ${if (plannedCourses.size == 1) "course" else "courses"}"`
  - Action button in top bar or header row for adding courses.
- In `items(plannedCourses)`:
  - Call `CourseTile`:
    - `customSubtitle = "${planned.targetCount}/day • ${planned.playlist.songIds.size} lessons"`
    - `onClick = { courseToEdit = planned }`
    - `onPlayClick = { dailyGoalViewModel.playCourse(planned.playlist.id, playerViewModel) }`
