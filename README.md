# Mask Pro

Offline Android privacy & document masking app (`com.maskpro.app`).

## Download

Download the signed release APK from the [Releases](../../releases) page.

## Build

Configure `local.properties` (Android SDK path) and `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) for release signing, then run:

```bash
./gradlew assembleRelease
```
