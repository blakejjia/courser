# Courser Brand Visual Identity & Icon Unification Design

> **Document Type**: Visual Design Specification (Design Doc)  
> **Date**: 2026-11-21  
> **Status**: Approved by User  
> **Target**: Unified Visual Identity, App Icons, Notification SmallIcon, and Brand Cleansing for Courser.

---

## 1. Context & Motivation

Courser is an open-source course- and dictionary-based audio player for Android 11+ (API 30–37). 
Two critical issues existed:
1. **Icon Mismatch**: The App desktop launcher uses an origami faceted play button (`ic_launcher_foreground`), while the Media notification in `MusicService.kt` sets `setSmallIcon(R.drawable.monochrome_player)`, which displays an obsolete guitar/note icon from PixelPlayer.
2. **Visual Aesthetics**: The previous logo was overly harsh, mechanical, and punctured by a hollow black cutout, lacking Courser's core essence of structured learning, course progression, and Material 3 elegance.
3. **Brand Residuals**: Traces of the legacy "PixelPlayer" fork name remained in user-facing strings (e.g. `about_tagline`, AI system prompt, GitHub URLs), which must be replaced with the unified "Courser" trademark.

---

## 2. Core Visual Concept: "The Bookmark Ribbon Soundwave" (书签丝带声波柱)

### 2.1 Design Philosophy & Symbolism
A single, cohesive hero element (no typography, no composite clutter):
- **3 Graduated Vertical Pillars**: Arranged from tall to short (left to right), sculpting a sleek rightward play button arrow (▶).
- **The Anchor Bookmark (书签底柱)**: The leftmost primary pillar seamlessly integrates an iconic **V-notch ribbon bookmark cut** at its base. This subtly and unmistakably communicates **study bookmarks, chapter progression, and course milestone tracking**.
- **Material Design 3 Compliance**: 100% flat 2D vector geometry, large friendly corner radii (`rx="6"`), strictly zero 3D spheres, zero glossy reflections, and zero artificial gradients.

### 2.2 Color System
1. **Default Brand Palette (Tonal Scheme 1 - Wisdom Indigo & Morning Amber)**:
   - **Background Container**: Deep Slate Navy `#141B2B`
   - **Pillar 1 (Bookmark Anchor)**: Wisdom Indigo `#4A89F3` (Material Blue Tone 70)
   - **Pillar 2 (Rhythm Bar)**: Fresh Sage Green `#6DD58C` (Material Green Tone 75)
   - **Pillar 3 (Play Tip)**: Morning Amber Gold `#F9BC41` (Material Amber Tone 85)
2. **Material You Dynamic Theming (Themed Icons)**:
   - Implemented via a dedicated `<monochrome>` layer in `mipmap-anydpi-v26/ic_launcher.xml`.
   - Built as a single-color white stencil (`#FFFFFF`) with transparent cutouts between pillars and inside the V-notch. When the user enables Android 13+ Themed Icons, the system launcher automatically tints it using the user's wallpaper dynamic palette.
3. **Notification & Status Bar Icon (`ic_notification_small.xml`)**:
   - 24x24dp pure white vector silhouette (`#FFFFFF`), optimized for high legibility at 16~24dp in the system status bar and media notification shade.

---

## 3. Brand Cleanse & Unification

All user-visible and application references to "PixelPlayer" will be cleansed to "Courser":
1. `strings_settings.xml`: Remove `"A PixelPlayer fork."` from `about_tagline`.
2. `AiSystemPromptEngine.kt`: Change role description to `"Courser Assistant — a knowledgeable audio and learning companion."`.
3. `BetaInfoBottomSheet.kt` & `ChangelogBottomSheet.kt`: Update repo URLs to `https://github.com/blakejjia/courser`.
4. `MusicService.kt`: Point `setSmallIcon` to the new `R.drawable.ic_notification_small`, and update `monochrome_player.xml` to match.
5. In-app logo: Update `ic_courser_logo.xml` to the new Bookmark Ribbon Soundwave vector.

---

## 4. Verification & Testing Criteria
- `./gradlew :app:compileDebugKotlin --no-daemon --console=plain` passes with zero errors.
- Both debug build and release compilation pass.
- Launcher Adaptive Icon, Monocrome Themed Icon, and Notification Small Icon render cleanly on Android API 30–37.
