# Building Android APKs

Normal builds include every ABI available in the native dependencies:

```sh
./gradlew :app:assembleDebug
```

To select one ABI, pass the optional Gradle project property:

```sh
./gradlew :app:assembleDebug -Psafari.abi=arm64-v8a
```

Supported selections are `armeabi-v7a`, `arm64-v8a`, `x86` and `x86_64`. Omit the property to restore all ABIs. Invalid or empty selections fail during configuration with an actionable message. The property applies to every app build type and uses `providers.gradleProperty`, so Gradle tracks the value as a configuration-cache input; no custom environment lookup, task-time Project access or cache disabling is needed.

For APKs requested for upload, always explicitly pass `-Psafari.abi=arm64-v8a` for the user's Pixel 8. Verify the APK signature/ZIP integrity and that its native libraries contain only that ABI before uploading privately to Google Drive. Return the actual uploaded file URL after metadata/checksum verification. A default multi-ABI APK is for development/emulators and is not the upload artifact.

Gradle reference: [configuration-cache requirements and tracked inputs](https://docs.gradle.org/current/userguide/configuration_cache_requirements.html). Android reference: [64-bit architectures and ARM ABI names](https://developer.android.com/google/play/requirements/64-bit).
