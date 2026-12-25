# Safety Plan 2.0 for Android

Module `safetyplan2` (Kotlin, Compose, Material 3, one activity). The old Java app is in `app`, for reference and upgrade tests only.

**Nobody's plan may ever be lost.** The old app's SharedPreferences (`SafetyPlan`, `FriendsFamily`, `PhoneNumbers`, and the default file) are only ever read. Never open an editor on them, and never store anything of ours in a preferences file. Damaged and replaced plans are moved or kept, not deleted.

## Layout (`com.moodtools.safetyplan`)

| Package | What it holds |
|---|---|
| (root) | `SafetyPlanApp`, `AppGraph` (everything shared, via `context.graph`), `MainActivity` |
| `core.plan` | `Plan`, `PlanItem`, `PlanSection`, `PlanStore`, `PlanFile` (JSON), `PlanMerge`, `DraftStore` |
| `core.legacy` | Import from 1.x |
| `core.settings` | `SettingsStore`: chosen country, countries asked about, setup progress |
| `core.crisis` | Hotline file, resolver, country suggestion, updates |
| `core.phone` | `PhoneLink` (cleaning), `PhoneIntents` (dialer and messages) |
| `core.storage` | Atomic file writes |
| `ui` | `AppShell`: the three tabs (`Home`) and the screens that open over them |
| `ui.theme` | `SafetyPlanTheme` (colours, `LocalFillColors`), type sizes, `OwnText` (serif), `isLargeText()` |
| `ui.components` | Cards and rows, bars, buttons, `ExampleChips`, `ContactRow`, `Dialog`, `LocalNotices`, `rememberFeedback` |
| `ui.plan` | The Plan tab, `SectionInfo` (titles, questions, icons, examples), editors, contact picker, instructions |
| `ui.share` | Shared text, PDF, printing, export, import |
| `ui.crisis` | The Crisis tab (and `CrisisPage`, the same over another screen), its cards, the country list, `CrisisWords` |
| `ui.guide` | The list, the pages and `Guide`, which reads `raw/guide.json` |
| `ui.setup` | "Set up my plan": `SetupViewModel`, the screens, `SetupDrafts` |

`com.moodtools.crisis.app.MainActivity` is 1.x's launcher activity, kept as an `activity-alias` so existing home screen icons work. Never rename it.

## Using it from a screen

**Launch.** `graph.launch()` imports 1.x's data and loads the plan, once per process. Show nothing about the plan before it returns. Guide and Crisis don't wait for it. `Launch.showsSetup` is true only for a new person. `Launch.import`:
- `Incomplete(readable, isSaved)`: show the "earlier plan" notice. When `isSaved` is false, also show `readable`: it isn't in the plan.
- `Imported`, `NothingToDo`: say nothing.

**Plan.** `graph.plan.state` is a `StateFlow<PlanState>`: `plan`, and `problem` when a file was damaged. All changes are `suspend` and return `SaveResult`. On `Failed` nothing changed, so keep the typed text on screen and show the save problem.
- `add`, `edit`, `delete`, `insert` (undo), `reorder`, `setSection` (an editor's Save), `setOther`
- `export()` gives the file's bytes. Use `PlanFile.EXPORT_NAME` and `EXPORT_MIME`.
- To import: `PlanFile.read(bytes)`, then for `Reading.Valid` either `addAll(plan)` (returns how many were new) or `replaceWith(plan)`. `replacedPlans()` and `restore()` bring an old one back.

**Drafts.** While someone types, `graph.drafts.set(section.id, Draft(…))`, or `DraftStore.OTHER`. `clear` it on Save and on Cancel.

**Screens over the tabs** are a route in `AppShell`, with `Page` and a `BackBar` or `SheetBar`. Tabs use `TabBar`. Content is `readableWidth()`, and rows stack when `isLargeText()`.

**Contacts** look and work the same on Plan and Crisis: `ContactRow(contact, rememberContactActions())`. No question before a call or text: the dialer and the messages app wait for a second press themselves. `rememberContactPicker` opens the phone's own list.

**Editors.** `EditorViewModel` keeps every change as a draft. Cancel throws it away at once; Back asks first. Save keeps lines an import added meanwhile.

**Typing.** `OwnTextField` for the person's own words (it keeps the cursor in view in a long note, and has Enter and Backspace), `typingKeys()` on any other text field, `focusMark { }` on every new window (a dialog, a menu) for the ring a real keyboard needs and its Escape key, and `pageKeys` on a page that is only read. `Page` keeps room around the line being typed, and on a phone on its side puts its bar beside the content (`SideBar`). The activity isn't recreated when the phone turns.

**Import** from anywhere with `rememberImporter()`. `AppShell` shows the questions and results. A file opened from another app arrives through the `OpenPlanFile` alias.

**Setup** is a route, `Setup`: the start for a new person, or over Plan from its row. The row shows while `Settings.setup` is `SKIPPED` or `IN_PROGRESS`. Lines go into the plan as they are added. What is still being typed is a draft under `setup/<section>`; leaving the step puts it in the plan, and so does the next launch (`SetupDrafts.addToPlan`) if the app was closed.

**Shortcuts** on the app icon start `MainActivity` with a `Place`'s action. Crisis opens over an editor or setup without closing it. They never dial and never show anything from the plan.

**Shared text and PDF** both come from `PlanDocument`. `PlanPdf` lets Android lay out the text, so every script works.

**Crisis.** `CrisisResolver.resolve(graph.crisis.data.value, settings.country, graph.countrySources)` gives a `CrisisResolution`:
- `emergency`: the first is the main button. It can be empty.
- `mainLine`, `textLine`, `otherLines`, and `cards`, which groups them for the screen: "Call 988" and "Text 988" share one. A line in `otherLines` with an `audience` is always labeled with it.
- `showsFindAHelpline`: show the link. Never fill a gap with another country's number.
- `rememberCrisis()` gives it to a screen, and `CrisisWords` its labels: services, audiences, hours, languages, buttons.
- Emergency entries with the same number are one button naming both services.
- `region == null`: ask for a country. `isDialedByHand` lines get Copy and no Call button.
- `CrisisHours.display(hours, locale)` for hours; `line.link` for web and WhatsApp.
- "Are you in Spain?": `CountrySuggestion.suggest(…, phoneZoneRegion(), …)`, then store the answer with `answered(…)`.

**Calls and texts.** `PhoneIntents.call(number)` and `.text(number, keyword)` return an intent, or null when the number can't be dialed safely: show it with Copy. `canCall`/`canText` are false on a tablet. Never call or text a real line while testing.

Work that must outlive its screen runs in `graph.scope`.

**Testing on a device.** Debug builds keep everything in a folder of its own with
`adb shell am start -S -n com.moodtools.crisis.app/com.moodtools.crisis.app.MainActivity --es sp_store <name>`, so a test starts clean and nothing is deleted. Release builds don't have it.

## Text, icons, hotlines

- Strings, `raw*/guide.json` and `xml/locales_config.xml` are generated. Add text to `safetyplan-ios/shared/strings/en.json`, then in safetyplan-ios run
  `python3 shared/tools/build_strings.py --android ../safetyplan-android/safetyplan2/src/main/res`.
  `plan.title` becomes `R.string.plan_title`. Never edit those files or hardcode English.
- Icons are the design's, as `R.drawable.ic_*`.
- `assets/crisis/lines.json` is a copy of `WebSafetyPlan/crisis/v1/lines.json`. Copy it byte for byte; `BuiltInLinesTest` checks that every line is used.

## Build and test

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew :safetyplan2:testDebugUnitTest   # JVM and Robolectric
./gradlew :safetyplan2:installDebug
./gradlew :safetyplan2:assembleRelease     # R8 on, unsigned
```

`PlanPdfDeviceTest` draws the PDF in nine scripts with a real phone's fonts. Install the `assembleDebugAndroidTest` APK and run it with `adb shell am instrument -w com.moodtools.crisis.app.test/androidx.test.runner.AndroidJUnitRunner`. Never use `connectedAndroidTest` on a phone with a plan: it removes the app and its data.

`src/test/resources/fixtures/` is a copy of `safetyplan-ios/shared/fixtures/` (without `realm/`): both apps must pass the same cases, so change them there first. Upgrade test: build 1.x from commit `7fdc1f6` (`:app:assembleDebug`), install it, write a plan, then install `safetyplan2` over it (same debug key).
