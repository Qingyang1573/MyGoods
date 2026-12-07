# MyGoods agent notes

## Data safety
- Users already have real data. Do not change `core/` models, `app/.../data/`, serialized enum names, preference values (e.g. view names `持有/库存/在用/已退出`), icon keys or category color values unless explicitly asked.
- `./gradlew formatKotlin` may touch `core/`; diff `core/` afterwards and revert anything unintended.
- New features that need saved settings store them outside `Inventory` (e.g. the usage forecast plan in SharedPreferences `usage_forecast`). Such settings are not part of the ZIP backup.
- Keep the debug signing certificate unchanged so new APKs install over old ones.

## Build and verify (JDK 17)
```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
./gradlew checkKotlinFormat :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

## UI tests on the project emulator
- AVD lives in `.android-sdk/avd` (`MyGoods_API35`). Start with
  `ANDROID_AVD_HOME=$PWD/.android-sdk/avd ANDROID_SDK_ROOT=$PWD/.android-sdk .android-sdk/emulator/emulator -avd MyGoods_API35 -no-window -no-audio -gpu swiftshader_indirect`.
- `connectedDebugAndroidTest` uninstalls the app and deletes screenshots. To keep them:
  `./gradlew :app:installDebug :app:installDebugAndroidTest`, then
  `adb shell am instrument -w -e class com.mygoods.InventoryUiTest com.mygoods.test/androidx.test.runner.AndroidJUnitRunner`
  and pull `/sdcard/Android/data/com.mygoods/files/screenshots/`.
- Test matrix: 393 dp light (default), 320 dp dark (`wm size 880x1760`, `cmd uimode night yes`), and 320 dp with `settings put system font_scale 1.3`.
- Save buttons sit in a pinned bottom bar (not scrollable), so tests click them without `performScrollTo()`.
