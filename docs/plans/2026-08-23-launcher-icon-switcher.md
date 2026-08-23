# MeowFit Launcher Icon Switcher Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Add five original adaptive launcher icons that users can switch from MeowFit settings.

**Architecture:** Use one `activity-alias` per built-in icon and a project-local manager that persists the selected stable ID and toggles package components. Compose renders the same icon catalog in a selection grid, while share-card branding resolves the selected drawable instead of an arbitrary gallery preview.

**Tech Stack:** Android 14 SDK, Kotlin, Jetpack Compose, adaptive icon XML, `PackageManager`, JUnit 4.

---

### Task 1: Create and validate icon artwork

**Files:**
- Create: `app/src/main/res/drawable-nodpi/icon_*_foreground.png`
- Create: `app/src/main/res/drawable/icon_*_background.xml`
- Create: `app/src/main/res/mipmap-anydpi-v26/ic_launcher_*.xml`

**Step 1:** Generate five independent transparent foregrounds with strong silhouettes and no text.

**Step 2:** Inspect each source image and crop/normalize it into Android's adaptive-icon safe zone.

**Step 3:** Add flat-color backgrounds and adaptive-icon XML resources.

**Step 4:** Render or inspect the composed icons at launcher scale; reject clipped or low-contrast variants.

### Task 2: Implement launcher component switching with tests

**Files:**
- Create: `app/src/main/java/com/example/calorietracker/util/LauncherIconManager.kt`
- Create: `app/src/test/java/com/example/calorietracker/util/LauncherIconCatalogTest.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Step 1:** Write tests for stable ID parsing, unique aliases, and one default icon.

**Step 2:** Run the focused test and verify it fails before the catalog exists.

**Step 3:** Implement the icon catalog, preference storage, component toggling, and drawable-to-bitmap loader.

**Step 4:** Replace the direct launcher intent filter with five `activity-alias` entries.

**Step 5:** Compile and run the focused tests.

### Task 3: Replace the misleading gallery preview UI

**Files:**
- Modify: `app/src/main/java/com/example/calorietracker/ui/screens/SettingsScreen.kt`
- Modify: `app/src/main/java/com/example/calorietracker/MainActivity.kt`
- Modify: `app/src/main/java/com/example/calorietracker/util/IconManager.kt`

**Step 1:** Change `SettingsScreen` parameters to accept the selected ID and a selection callback.

**Step 2:** Replace `AppIconDialog` with a two-column resource preview grid and selected-state feedback.

**Step 3:** Remove the gallery picker wiring and route selections through `LauncherIconManager`.

**Step 4:** Make existing share-card icon loading resolve the selected launcher resource and remove obsolete custom-icon UI behavior while retaining backup compatibility.

**Step 5:** Compile Compose and resolve accessibility or lint findings.

### Task 4: Verify the complete change

**Files:**
- Test: `app/src/test/java/com/example/calorietracker/util/LauncherIconCatalogTest.kt`
- Test: existing unit and Android test sources

**Step 1:** Run Kotlin and AndroidTest compilation; expect success.

**Step 2:** Run all JVM tests; when the Chinese-path Gradle worker fails, run JUnit directly against compiled classes.

**Step 3:** Run `assembleDebug` and `lintDebug`; expect zero lint errors.

**Step 4:** Inspect the final APK metadata and hash.

**Step 5:** If a disposable emulator is available, switch through all aliases and capture the settings screen; otherwise report device validation as pending rather than modifying a connected personal phone.
