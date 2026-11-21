# Courser Brand Redesign & Icon Unification Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Redesign the complete visual identity for Courser by implementing the Bookmark Ribbon Soundwave vector icon system across launcher, notification small icon, Material You dynamic themed icon, and in-app brand surfaces, while purging legacy PixelPlayer brand residuals.

**Architecture:** Replace outdated XML vector drawables (`ic_launcher_background`, `ic_launcher_foreground`, `new_monochrome`, `ic_courser_logo`, `monochrome_player`, and add `ic_notification_small`) with pixel-perfect Material 3 vectors. Update `MusicService.kt` to bind the unified notification small icon. Cleanse user-facing fork references and URLs in Kotlin and resource files.

**Tech Stack:** Android Vector Drawables (XML), Android 13+ Adaptive Icons (`<monochrome>`), Jetpack Media3 (`MediaNotificationProvider`), Kotlin, Jetpack Compose.

**Spec:** `docs/superpowers/specs/2026-11-21-courser-brand-redesign-design.md`

## Global Constraints
- Target SDK 37, Min SDK 30.
- All vectors must render sharply without raster artifacts; viewport 108dp for launcher, 24dp for notification.
- Gradle commands must be run with `--no-daemon --console=plain` and `BypassSandbox: true`.
- Zero broken references; all existing drawable IDs must be updated or aliased safely.

## Review Focus
1. Status bar small icon legibility: Must be a pure single-color 24x24dp vector silhouette with clean alpha mask.
2. Themed Icon (Material You) compliance: Must adapt dynamically to system wallpaper palette without hardcoded background fills.
3. MediaNotificationProvider in `MusicService.kt`: Must display the new brand icon on Android 11 through 16 notification shade.
4. About screen logo: Must scale cleanly and reflect the new brand geometry.
5. Compilation integrity: Zero resource compiler (`aapt2`) or Kotlin compilation errors.

---

### Task 1: Vector Assets Creation (Launcher, Themed Icon, In-App Logo & Notification)

**Files:**
- Modify: `app/src/main/res/drawable/ic_launcher_background.xml`
- Modify: `app/src/main/res/drawable/ic_launcher_foreground.xml`
- Modify: `app/src/main/res/drawable/new_monochrome.xml`
- Modify: `app/src/main/res/drawable/ic_courser_logo.xml`
- Create: `app/src/main/res/drawable/ic_notification_small.xml`
- Modify: `app/src/main/res/drawable/monochrome_player.xml`
- Modify: `wear/src/main/res/drawable/new_monochrome.xml`

- [ ] Step 1: Update `ic_launcher_background.xml` with the deep slate navy `#141B2B` container.
- [ ] Step 2: Implement the 3-pillar Bookmark Ribbon Soundwave in `ic_launcher_foreground.xml` (108dp viewport, safe keyline bounds, `#4A89F3`, `#6DD58C`, `#F9BC41`).
- [ ] Step 3: Implement the pure white single-color stencil in `new_monochrome.xml` for Material You dynamic theming.
- [ ] Step 4: Create `ic_notification_small.xml` (24x24dp viewport, pure `#FFFFFF`, optimized for status bar display).
- [ ] Step 5: Update `monochrome_player.xml` with the new notification vector to safeguard any legacy references.
- [ ] Step 6: Update `ic_courser_logo.xml` with the self-contained brand emblem for About screen and dialogs.
- [ ] Step 7: Update Wear OS `wear/src/main/res/drawable/new_monochrome.xml`.

---

### Task 2: Service & Notification Integration in MusicService

**Files:**
- Modify: `app/src/main/java/com/theveloper/pixelplay/data/service/MusicService.kt:890-900`
- Modify: `app/src/main/java/com/theveloper/pixelplay/data/service/MusicService.kt:1030-1040`

- [ ] Step 1: In `MusicService.kt:894`, update `localOnlyProvider.setSmallIcon(R.drawable.ic_notification_small)`.
- [ ] Step 2: In `MusicService.kt:1034`, update fallback notification builder `setSmallIcon(R.drawable.ic_notification_small)`.

---

### Task 3: Brand Cleansing (PixelPlayer -> Courser)

**Files:**
- Modify: `app/src/main/res/values/strings_settings.xml:623`
- Modify: `app/src/main/java/com/theveloper/pixelplay/data/ai/AiSystemPromptEngine.kt:226`
- Modify: `app/src/main/java/com/theveloper/pixelplay/presentation/components/BetaInfoBottomSheet.kt:74-75`
- Modify: `app/src/main/java/com/theveloper/pixelplay/presentation/components/ChangelogBottomSheet.kt:135`
- Modify: `app/src/main/java/com/theveloper/pixelplay/data/ai/provider/GenericOpenAiClient.kt:99`

- [ ] Step 1: Remove "A PixelPlayer fork." from `about_tagline` in `strings_settings.xml`.
- [ ] Step 2: Update `AiSystemPromptEngine.kt` to identify as "Courser Assistant — a knowledgeable audio and learning companion.".
- [ ] Step 3: Update GitHub URLs in `BetaInfoBottomSheet.kt` and `ChangelogBottomSheet.kt` to `https://github.com/blakejjia/courser`.
- [ ] Step 4: Update HTTP-Referer in `GenericOpenAiClient.kt` to Courser repo.

---

### Task 4: Verification & Compilation

- [ ] Step 1: Run `./gradlew :app:compileDebugKotlin --no-daemon --console=plain` with `BypassSandbox: true` and verify zero compilation errors.
- [ ] Step 2: Verify all modified drawables compile cleanly with `aapt2`.
- [ ] Step 3: Perform git diff review to ensure clean brand consistency.
