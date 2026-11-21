# Unified Header & CourseTile Reuse Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Unify the visual and component design of Today's Learning Goal (`DailyGoalSettingsScreen`) and Today's Learn (`TodaysLearnScreen`) by replacing ad-hoc list cards with the standard `CourseTile` and adopting the standard `CollapsibleCommonTopBar` expressive header.

**Architecture:** Extend `CourseTile` with optional `customSubtitle` and `trailingAction` parameters without breaking existing callers. Refactor both `DailyGoalSettingsScreen` and `TodaysLearnScreen` to coordinate collapsible scrolling with `CourserLazyColumn` via `CollapsibleCommonTopBar`, rendering courses through `CourseTile` with goal-setting click callbacks.

**Tech Stack:** Kotlin 2.4, Jetpack Compose, Material Design 3 Expressive, AndroidX Media3, Hilt, Room.

**Spec:** `docs/superpowers/specs/2026-11-21-reuse-course-tile-daily-goal-design.md`

## Global Constraints
- Target JVM 21, Kotlin 2.4.0, AGP 9.2.1.
- Always use `CourserLazyColumn` with `hasBottomNavBar = false` on sub-screens to manage floating mini-player padding.
- Run Gradle commands with `--no-daemon --console=plain` and `BypassSandbox: true`.
- Zero breaking changes to `CourseTile`'s existing call sites (`HomeScreen`, `LibraryScreen`, `PlaylistContainer`).

## Review Focus
- Default fallback when `customSubtitle` is null must produce identical output to existing `"${playlist.songIds.size} total"`.
- `DailyGoalSettingsScreen` clicking on a course must open `SetCourseTargetDialog` and allow setting target or deleting course.
- `TodaysLearnScreen` clicking on a course must open `EditCourseGoalDialog` to modify target or delete, while the play icon button plays the course.
- Collapsible top bar must smoothly coordinate collapse fractions without overlapping list items on scroll.
- Empty states must remain intact when no courses exist or when the plan is empty.

---

### Task 1: Enhance `CourseTile.kt` with `customSubtitle` and `trailingAction`

**Files:**
- Modify: `app/src/main/java/com/theveloper/pixelplay/presentation/components/CourseTile.kt:70-125,215-235`

**Interfaces:**
- Produces:
  ```kotlin
  fun CourseTile(
      playlist: Playlist,
      progress: CourseProgressEntity? = null,
      isPlaying: Boolean = false,
      playingSectionNumber: Int? = null,
      isAudioPlaying: Boolean = true,
      isPinned: Boolean = false,
      onClick: () -> Unit,
      modifier: Modifier = Modifier,
      onPlayClick: (() -> Unit)? = null,
      isSelected: Boolean = false,
      isSelectionMode: Boolean = false,
      selectionIndex: Int = -1,
      onLongClick: (() -> Unit)? = null,
      onSelectionToggle: (() -> Unit)? = null,
      isReorderMode: Boolean = false,
      dragHandle: (@Composable () -> Unit)? = null,
      customSubtitle: String? = null,
      trailingAction: (@Composable () -> Unit)? = null
  )
  ```

- [ ] **Step 1: Add `customSubtitle: String? = null` and `trailingAction: (@Composable () -> Unit)? = null` to `CourseTile` parameters**
- [ ] **Step 2: Update subtitle display in `CourseTile`**
  Use `val displayedSubtitle = customSubtitle ?: subtitleText` so that when `customSubtitle` is provided, it takes precedence.
- [ ] **Step 3: Update action row in `CourseTile`**
  If `trailingAction` is provided and `!isReorderMode`, render `trailingAction()` in the trailing action area alongside or in place of standard actions.
- [ ] **Step 4: Verify compilation of existing callers**
  Run: `./gradlew :app:compileDebugKotlin --no-daemon --console=plain` (with `BypassSandbox: true`)
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  ```bash
  git add app/src/main/java/com/theveloper/pixelplay/presentation/components/CourseTile.kt
  git commit -m "feat(ui): add customSubtitle and trailingAction slots to CourseTile"
  ```

---

### Task 2: Refactor `DailyGoalSettingsScreen.kt` to use `CollapsibleCommonTopBar` and `CourseTile`

**Files:**
- Modify: `app/src/main/java/com/theveloper/pixelplay/presentation/screens/DailyGoalSettingsScreen.kt:1-340`

**Interfaces:**
- Consumes: `CourseTile` (from Task 1), `CollapsibleCommonTopBar`, `CourserLazyColumn`, `DailyGoalViewModel`.
- Produces: Visual parity with other Courser secondary screens using collapsible header and course tiles.

- [ ] **Step 1: Introduce scroll state and collapse fraction calculation**
  - Use `rememberLazyListState()` for `CourserLazyColumn`.
  - Calculate `collapseFraction` using standard density and `headerHeight` (e.g. `112.dp to 56.dp`).
  - Set up `nestedScrollConnection` for smooth collapsing.
- [ ] **Step 2: Replace `CenterAlignedTopAppBar` with `CollapsibleCommonTopBar`**
  - Title: `"Today's Learning Goal"`
  - Subtitle: `"${courseTargets.size} in plan • ${sortedCourses.size} total"`
  - Back button handling: `onBackClick`.
- [ ] **Step 3: Replace `OutlinedCard + ListItem` with `CourseTile`**
  - In `items(sortedCourses, key = { "goal_course_${it.id}" })`:
    - `playlist = course`
    - `isSelected = isInPlan`
    - `customSubtitle = if (isInPlan) "$currentTarget/day • ${course.songIds.size} lessons" else "${course.songIds.size} lessons"`
    - `onClick = { selectedCourseForGoal = course }`
  - Remove all unused imports (`ListItem`, `ListItemDefaults`, `OutlinedCard`, `AutoStories`, etc.).
- [ ] **Step 4: Verify compilation**
  Run: `./gradlew :app:compileDebugKotlin --no-daemon --console=plain` (with `BypassSandbox: true`)
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  ```bash
  git add app/src/main/java/com/theveloper/pixelplay/presentation/screens/DailyGoalSettingsScreen.kt
  git commit -m "refactor(ui): reuse CollapsibleCommonTopBar and CourseTile in DailyGoalSettingsScreen"
  ```

---

### Task 3: Refactor `TodaysLearnScreen.kt` to use `CollapsibleCommonTopBar` and display goal targets

**Files:**
- Modify: `app/src/main/java/com/theveloper/pixelplay/presentation/screens/TodaysLearnScreen.kt:1-315`

**Interfaces:**
- Consumes: `CourseTile` (from Task 1), `CollapsibleCommonTopBar`, `CourserLazyColumn`, `DailyGoalViewModel`, `PlaylistViewModel`.

- [ ] **Step 1: Replace `CenterAlignedTopAppBar` with `CollapsibleCommonTopBar`**
  - Title: `"Today's Learn"`
  - Subtitle: `"${plannedCourses.size} planned ${if (plannedCourses.size == 1) "course" else "courses"}"`
  - Add action icon for adding courses (`Icons.Rounded.Add`) in the top bar actions, allowing one-tap navigation to `DailyGoalSettings`.
- [ ] **Step 2: Refine the "Start Learning" action area**
  - Keep the full-width `"Start Learning"` button prominently at the top of the list when planned courses are present.
- [ ] **Step 3: Update `CourseTile` invocations in `TodaysLearnScreen`**
  - For planned courses:
    - Pass `customSubtitle = "${planned.targetCount}/day • ${planned.playlist.songIds.size} lessons"`.
    - Keep `onClick = { courseToEdit = planned }` to edit target.
    - Keep `onPlayClick = { dailyGoalViewModel.playCourse(planned.playlist.id, playerViewModel) }`.
  - For empty plan / quick add list:
    - Pass `customSubtitle = "${course.songIds.size} lessons"`.
    - `onClick = { courseToEdit = PlannedCourse(playlist = course, targetCount = 1) }`.
- [ ] **Step 4: Verify compilation and tests**
  Run: `./gradlew :app:compileDebugKotlin --no-daemon --console=plain` (with `BypassSandbox: true`)
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit**
  ```bash
  git add app/src/main/java/com/theveloper/pixelplay/presentation/screens/TodaysLearnScreen.kt
  git commit -m "refactor(ui): modernize TodaysLearnScreen with CollapsibleCommonTopBar and target subtitles"
  ```

---

### Task 4: Full App Build & End-to-End Verification

**Files:**
- None (verification task)

- [ ] **Step 1: Run full unit test suite**
  Run: `./gradlew :app:testDebugUnitTest --no-daemon --console=plain` (with `BypassSandbox: true`)
  Expected: BUILD SUCCESSFUL, all unit tests pass.
- [ ] **Step 2: Build Debug APK**
  Run: `./gradlew :app:assembleDebug --no-daemon --console=plain` (with `BypassSandbox: true`)
  Expected: BUILD SUCCESSFUL.
- [ ] **Step 3: Verify git status and clean diff**
  Run: `git status`
  Expected: All modified files committed cleanly.
