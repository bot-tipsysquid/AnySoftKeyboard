# TMM-346 AnySoftKeyboard S24 Ultra Diagnostic Plan

> **For Hermes:** Execute this plan directly, preserving strict RED–GREEN–REFACTOR evidence and opening a draft review request on the authenticated fork. Do not merge or propose a layout fix in this investigation.

**Goal:** Build, verify, publish for review, and preserve a side-by-side diagnostic AnySoftKeyboard APK from exact commit `8c1db51c8f23d1923d0eb05f70f1bb41d614fb6d` that captures enough Galaxy S24 Ultra runtime geometry to distinguish ASK-owned padding from system-owned IME/navigation-surface displacement.

**Architecture:** Instrument the existing `AnySoftKeyboardColorizeNavBar` lifecycle and `WindowInsets` boundary without changing layout policy. Persist newline-delimited JSON in app-private storage, expose a debug-only viewer/share activity, and install under a distinct application ID so the F-Droid production package and data remain untouched.

**Tech Stack:** Android/Java, AndroidX `WindowInsetsCompat`, Robolectric/JUnit, Gradle, Podman `linux/amd64` build isolation, `aapt2`/`apkanalyzer`/`apksigner`, Git/GitHub fork and draft PR.

**Durable Execution:** Not a durable runtime workflow. Build and evidence delivery are checkpointed in Git plus the TMM-346 evidence packet; every external mutation must be read back by immutable branch/PR identity.

---

## Non-negotiable constraints

- Work from detached source commit `8c1db51c8f23d1923d0eb05f70f1bb41d614fb6d` (`1.13-r1` exact source used by F-Droid 1.13.8175).
- Do **not** overwrite or alter `com.menny.android.anysoftkeyboard` or its data.
- Do **not** change inset consumption, padding policy, preference values, edge-to-edge policy, or window layout behavior as a proposed fix.
- Do **not** repeat bottom-offset preference trials.
- Do **not** claim Galaxy S24 Ultra reproduction or root cause until the exported trace from Ken’s device is captured and analyzed.
- Runtime trace must exclude typed text and suggestions.

## Execution status

- [x] Recover TMM-346 and Vault context.
- [x] Clone upstream AnySoftKeyboard and detach at the exact source commit.
- [x] Read repository instructions and exact inset/container source.
- [x] Establish the trace writer/export activity RED test (missing-symbol compilation failure).
- [x] Implement the minimal trace writer and export activity; writer/activity tests passed (`3 tests`).
- [x] Establish the lifecycle/geometry integration RED test (missing `on_start_input_view_entry`).
- [x] Make the lifecycle/geometry integration test green; the trace records the callback-provided `restarting` value rather than assuming runner semantics.
- [x] Apply side-by-side package/version/label/manifest configuration. The packaged debug manifest verifies package `com.menny.android.anysoftkeyboard.tmm346`, versionCode `8175`, versionName `1.13.8175-tmm346-diagnostic`, target SDK `35`, the production service class, and the diagnostic trace launcher.
- [x] Run the initial focused regression gate: Spotless plus 17 Robolectric tests across the diagnostic writer/viewer and all `AnySoftKeyboardColorizeNavBarTest` methods; 17 passed, 0 failed, 0 errors, 0 skipped.
- [x] Exact-commit review of `c6e8cae…` identified and blocked publication on three evidence-integrity/safety problems: synchronous trace persistence/full-row Logcat on the IME callback path, editor/app-context metadata beyond the required `restarting` flag, and package isolation limited to debug while instrumented main-source code remained in release/canary.
- [x] Add RED tests and make them green for dedicated trace-writer-thread persistence and removal of editor package/field/input metadata. Move the diagnostic application ID to the module default for every variant, disable publishing, remove full-row Logcat duplication, and avoid full geometry serialization before the padding mutation.
- [x] Re-run the final 17-test/Spotless gate after review hardening: 17 passed, 0 failures/errors/skips; `BUILD SUCCESSFUL in 5m 12s`.
- [x] Rebuild and repeat debug/release package, signature, content, size, and checksum verification. `assembleDebug` plus release-manifest processing passed in 2m 52s. Debug and release both use package `com.menny.android.anysoftkeyboard.tmm346`; publishing is disabled. Final preserved APK SHA-256: `a3127a9f4c736d23e61362e6b3b15e48049fc3a66e0d9ff4f6233fdb90cbdb39` (41,891,075 bytes). No ADB device is attached, so hardware execution remains pending.
- [x] Verify GitHub API and SSH both authenticate as `bot-tipsysquid`.
- [x] Create and read back `bot-tipsysquid/AnySoftKeyboard` as a public fork of `AnySoftKeyboard/AnySoftKeyboard`.
- [x] Push immutable review base `tmm-346/base-1.13.8175` at exact commit `8c1db51c…`.
- [ ] Commit and push the exact reviewed artifact to branch `diagnostics/tmm-346-s24-bottom-gap`.
- [ ] Open a **draft** PR/MR for review; do not merge.
- [ ] Preserve build, source, and operator evidence in the TMM-346 packet.
- [ ] Collect and analyze Ken’s Galaxy S24 Ultra trace.
- [ ] Reconcile TMM and Vault with proof/inference labels.

---

### Task 1: Finish trace-writer and viewer contract

**Objective:** Maintain a durable, exportable NDJSON trace that cannot affect keyboard behavior if diagnostics fail.

**Files:**
- Create: `ime/app/src/main/java/com/anysoftkeyboard/diagnostics/Tmm346InsetTrace.java`
- Create: `ime/app/src/debug/java/com/anysoftkeyboard/diagnostics/Tmm346TraceActivity.java`
- Test: `ime/app/src/test/java/com/anysoftkeyboard/diagnostics/Tmm346InsetTraceTest.java`
- Test: `ime/app/src/test/java/com/anysoftkeyboard/diagnostics/Tmm346TraceActivityTest.java`

**Acceptance:**
- Each row contains schema version, source commit, sequence, cycle, event, wall/elapsed timestamps, process ID, SDK, device/build identifiers, package, and structured data.
- Export uses `ACTION_SEND`, `application/x-ndjson`, and `EXTRA_TEXT`.
- Viewer can refresh, clear, enable the IME, open input-method settings, and share.
- No trace call can crash or change IME behavior.

**Verification:**

```bash
./gradlew :ime:app:testDebugUnitTest \
  --tests 'com.anysoftkeyboard.diagnostics.*'
```

Expected: `3 tests`, all PASS.

### Task 2: Instrument the lifecycle/insets/geometry boundary

**Objective:** Capture before/after evidence at the exact transition candidate without modifying policy.

**Files:**
- Modify: `ime/app/src/main/java/com/anysoftkeyboard/ime/AnySoftKeyboardColorizeNavBar.java`
- Modify: `ime/app/src/main/java/com/anysoftkeyboard/keyboards/views/KeyboardViewContainerView.java`
- Modify/Test: `ime/app/src/test/java/com/anysoftkeyboard/ime/AnySoftKeyboardColorizeNavBarTest.java`

**Required events:**
- `on_start_input_view_entry`
- `on_start_input_view_after_super`
- `setup_window_insets`
- `insets_callback_before_apply`
- `insets_callback_after_apply`
- `post_apply_layout`
- `request_apply_insets`
- `on_finish_input_view_entry` / `after_super`
- `on_window_shown`
- `on_window_hidden_entry` / `after_super`
- configuration and error events

**Required fields:**
- cycle/event ordering and `restarting` callback value;
- target SDK, orientation, density, display pixels;
- `navigation_bar_min_height`, user extra bottom padding, previous/current/computed final padding;
- current/maximum IME window bounds, window attributes, flags, soft-input mode, navigation-bar color, decor UI flags;
- decor, `android.R.id.inputArea`, input-area parent, input container, and main-keyboard measured/layout/screen bounds;
- root and callback insets for navigation bars, system bars, cutout, IME, mandatory gestures, and tappable elements, including relevant visibility/ignoring-visibility values;
- navigation-mode resource and secure-setting observations when readable.

**RED proof:** The integration test initially failed because `on_start_input_view_entry` was absent.

**GREEN verification:**

```bash
./gradlew :ime:app:testDebugUnitTest \
  --tests 'com.anysoftkeyboard.ime.AnySoftKeyboardColorizeNavBarTest.testTmm346TraceCapturesLifecycleAndGeometryBoundary'
```

Expected: PASS while all pre-existing colorized-navigation tests remain green.

### Task 3: Configure the side-by-side diagnostic variant

**Objective:** Guarantee the artifact cannot replace the F-Droid installation.

**Files:**
- Modify: `ime/app/build.gradle`
- Modify: `ime/app/src/debug/AndroidManifest.xml`
- Modify: `ime/app/src/debug/res/values/strings.xml`

**Implementation:**
- Module-wide `override_app_id = 'com.menny.android.anysoftkeyboard.tmm346'` so every build type is isolated from production data.
- `shouldBePublished = false` so the diagnostic branch cannot create Play publication tasks.
- Diagnostic version metadata based on `1.13.8175` / versionCode `8175`.
- Unmistakable `ASK TMM-346 Diagnostic` app/IME label.
- Export/viewer activity available only in the debug manifest.

**Verification:**
- Production F-Droid ID remains `com.menny.android.anysoftkeyboard`; this branch's module-wide configured ID is diagnostic.
- Debug APK and generated release manifest both resolve to exactly `com.menny.android.anysoftkeyboard.tmm346`.
- Publishing is disabled for the module.
- Manifest target SDK is `35`.
- Diagnostic launcher/activity and IME service both resolve under the diagnostic package.

### Task 4: Run local quality gates and build the APK

**Objective:** Produce a signed, inspectable APK with repeatable test/build evidence.

**Commands:**

```bash
./gradlew :ime:app:testDebugUnitTest \
  --tests 'com.anysoftkeyboard.diagnostics.*' \
  --tests 'com.anysoftkeyboard.ime.AnySoftKeyboardColorizeNavBarTest'
./gradlew :ime:app:spotlessCheck
./gradlew :ime:app:assembleDebug
```

**Artifact verification:**
- `apksigner verify --verbose --print-certs` succeeds.
- `aapt2 dump badging`/`apkanalyzer manifest print` verifies package, version, target SDK, label, service, and trace activity.
- APK DEX contains the exact source commit and TMM-346 schema identifiers.
- Record APK SHA-256 and size from the real file.

### Task 5: Freeze and publish the review artifact

**Objective:** Put all source and plan changes on a reviewable fork branch and open a draft PR/MR without merging.

**Steps:**
1. Verify authenticated GitHub account and SSH push identity; stop on mismatch. **Complete:** both resolve to `bot-tipsysquid`.
2. Discover an existing fork before creating one. **Complete:** initial lookup returned no repository.
3. Fork `AnySoftKeyboard/AnySoftKeyboard` under the verified account. **Complete and read back:** `bot-tipsysquid/AnySoftKeyboard`, public fork, parent `AnySoftKeyboard/AnySoftKeyboard`.
4. Configure `upstream` as `AnySoftKeyboard/AnySoftKeyboard` and fork as `origin`. **Complete.**
5. Push base branch `tmm-346/base-1.13.8175` at exact commit `8c1db51c…`. **Complete; remote SHA matched.** This prevents a noisy or misleading comparison against the fork’s current `main`.
6. Create branch `diagnostics/tmm-346-s24-bottom-gap` from the exact commit. **Complete locally.**
7. Commit only source/tests/manifest/build config plus this plan and operator documentation.
8. Push and verify remote branch SHA equals local HEAD.
9. Query for an existing PR with head `bot-tipsysquid:diagnostics/tmm-346-s24-bottom-gap` and base `tmm-346/base-1.13.8175` before creating.
10. Open a draft PR titled `diagnostics: capture TMM-346 IME inset geometry` against the immutable base branch.
11. Read back PR URL, draft state, base, head branch, and head SHA; query checks separately.

**Important:** A draft PR is a review vehicle for this diagnostic branch, not a proposed upstream fix and not permission to merge.

### Task 6: Preserve the TMM-346 evidence packet

**Objective:** Make the diagnostic build and its provenance reviewable without the working tree.

**Evidence directory:**
`/var/home/alice/Documents/Hermes Vault/raw/anysoftkeyboard-s24-ultra-bottom-gap/tmm-346-diagnostic/`

**Preserve:**
- APK;
- complete source patch including untracked files;
- exact commit and branch/PR identity;
- APK and patch SHA-256;
- signing/manifest/package inspection output;
- targeted test results and build log;
- this execution plan;
- operator instructions;
- explicit statement that no S24 runtime trace has yet been captured.

### Task 7: Collect the missing Galaxy S24 Ultra runtime trace

**Objective:** Produce authoritative pre/post evidence from Ken’s actual Samsung/One UI environment.

**Operator sequence:**
1. Install the diagnostic APK side-by-side.
2. Confirm the production package is still installed and unchanged.
3. Enable and select `ASK TMM-346 Diagnostic`.
4. Open the diagnostic viewer and clear trace.
5. Focus a text field.
6. Tap ASK microphone.
7. Let Google voice typing open.
8. Return to ASK and confirm whether the 67-encoded-pixel symptom recurs visually.
9. Immediately share/export the NDJSON trace.
10. Preserve the exported bytes and SHA-256 before analysis.

**Do not** alter bottom-offset or other layout preferences during this capture unless a new runtime observation makes a specific controlled trial necessary.

### Task 8: Root-cause analysis and tracker reconciliation

**Objective:** Decide the failing ownership boundary only from the captured trace.

**Analysis decision points:**
- If app-level padding changes by the displacement amount, trace the originating callback/inset value.
- If app padding is stable but input-container/input-area/window screen coordinates move, identify the first outer owner whose geometry changed.
- If all ASK view/window geometry is stable but the compositor-visible keyboard surface moves, classify the gap as system/compositor-owned pending SurfaceFlinger/window evidence.
- Compare callback insets, root insets, visibility, window metrics, and lifecycle ordering across the normal and failed cycles.

**Reconcile:**
- Update the Vault investigation note with direct evidence, inference, and remaining unknowns separately.
- Attach preserved evidence references and hashes.
- Update TMM-346 status; do not resolve until the root-cause acceptance criteria are met.
