# Pixiv ECH backend

This shared Kotlin/JNI backend uses the PiXEz bootstrap design: verified AliDNS HTTPS DNS queries for `cloudflare-ech.com`, and dedicated Cloudflare addresses for `app-api.pixiv.net`, `oauth.secure.pixiv.net`, and `accounts.pixiv.net`. Rustls requires the server to accept ECH before releasing application data. It verifies both the certificate chain and the original URL hostname using Web PKI roots. There is no insecure TLS mode. The native client does not follow redirects or inherit proxies.

The **Enhanced** option is only enabled for App API and OAuth when the native library is loaded. `www.pixiv.net` and the image CDN are not assigned to the ECH front. Browser-based login UI continues to use the browser's transport; the OAuth HTTP client covers token exchange and refresh. **Auto**, when direct connect is enabled, tries ECH on eligible routes, then platform QUIC and verified OkHttp as available. No automatic replay follows an ambiguous application-data failure or bad certificate. A diagnostic HTTP status is not evidence of a successful authenticated Pixiv operation.

## Desktop JVM / CLI

Build this crate (`cargo build --release --manifest-path infrastructure/pixiv-network/native/ech/Cargo.toml`) for the desktop JVM's OS and architecture. Set `PTILO_ECH_LIBRARY` to the absolute path to `libptilo_ech.dylib` on macOS, `libptilo_ech.so` on Linux, or `ptilo_ech.dll` on Windows. The JVM system property `ptilo.ech.library` overrides the environment variable. A library installed on the JVM's native search path is also supported. A missing or incompatible binary leaves Enhanced unavailable without affecting the normal JVM build.

To smoke-test the actual client with no OAuth credentials, run:

```sh
PTILO_ECH_LIBRARY=/absolute/path/to/library PTILO_ECH_LIVE_TEST=1 \
  ./gradlew :infrastructure:pixiv-network:jvmTest --tests '*PixivEchLiveTest' --rerun
```

## Android

With Rustup, the Android NDK, and `aarch64-linux-android` / `x86_64-linux-android` Rust targets installed, run the following from the repository root:

```sh
infrastructure/pixiv-network/native/ech/build-android.sh "$ANDROID_NDK_HOME" "$PWD/build/ptilo-ech-jni"
./gradlew :androidApp:assembleFossDebug -Pptilo.ech.androidLibs="$PWD/build/ptilo-ech-jni"
```

Use NDK r28 or newer, and pass only `arm64-v8a` after the output directory to build just the physical-device ABI. The Gradle property points at a directory of ABI-specific subdirectories (`<abi>/libptilo_ech.so`); never mix debug/release files from another OS. Builds without the property omit the optional native artifact. No prebuilt binary is tracked.
