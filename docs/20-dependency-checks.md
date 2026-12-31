# Dependency checks for the DJI builds

The `dji-build` job in `.github/workflows/dji-flight.yml` runs on pull requests, pushes to `main` and release tags. It uses no secrets: the DJI app key is empty and the release APK is unsigned. It does not test SDK registration, hardware or runtime behaviour.

## Bouncy Castle (app-v4)

DJI SDK 4.18 asks for the legacy `bcprov-jdk15on` and `bcpkix-jdk15on` artifacts. `app-v4` excludes them from that one dependency and adds the `jdk15to18` artifacts instead.

```bash
./gradlew :app-v4:verifyDjiRuntimeDependencies
```

This fails if either legacy artifact appears in `djiDebugRuntimeClasspath` or `djiReleaseRuntimeClasspath` by any path, if a replacement does not resolve to the declared version, or if anything is unresolved. There is no blanket exclude: a new path to the legacy artifacts should be looked at, not hidden.

`adapter-dji-v4` still sees the legacy artifacts on its compile classpath, because its DJI dependency is `compileOnly`. They are not packaged from there.

The check reads module coordinates. It does not detect Bouncy Castle classes copied into another artifact, and it does not show that DJI's code works with the newer version.

## Wire: open

GHSA-9rm7-3qhh-h2mc was reported in review as affecting Wire up to 6.4.4, fixed in 6.4.5. **Status: unresolved. Do not treat the DJI builds as clear of it.**

- This repository declares no Wire dependency and its own code does not import `com.squareup.wire`.
- `app-v4/proguard-rules.pro` keeps `com.squareup.wire.**` (DJI's own rules), and a comment in `uxsdk-v5/build.gradle.kts` says MSDK 5.18 brings Wire. Both point to DJI's SDKs as the source.
- An earlier claim that version 2.2.0 is bundled has not been confirmed.

To find the version and origin:

```bash
./gradlew :app-v4:reportWireOrigin :app-v5:reportWireOrigin
```

It lists resolved Wire modules with what requires them, and artifacts that contain Wire classes. It never fails because Wire is present, and it cannot detect classes that were renamed.

| Report shows | Next step |
|---|---|
| A resolved Wire module | An override is possible in Gradle, but DJI's compiled code may not work with a much newer Wire. Test it on hardware before shipping |
| Wire classes inside a DJI artifact | A Gradle constraint cannot replace them. Ask DJI for a fixed SDK |
| Neither | Check for renamed classes before closing the finding |

In every case, also check whether the vulnerable code can be reached with untrusted input.
