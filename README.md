# Copy Page Title URL

A small, open-source Android app that copies a web page as a Markdown link:

```markdown
[Page title](https://example.com/)
```

## Use

1. In your browser, share a page and choose **Copy Page Title URL**.
2. The app displays and copies the Markdown link. If the share does not include
   a title, it fetches the page title.
3. Edit the title or URL if needed, then tap **Copy Markdown link** to copy and
   return to the previous app.

The app requires Android 8.0 (API 26) or newer. It does not require an account
or a browser extension. Fetching a title contacts the page's website; pages that
require a login or JavaScript may need a manually entered title.

## Download

For a pull request build, open the PR's **Checks** tab, select the **Android**
workflow run, and download an APK from **Artifacts**. The optimized APK is
smaller; the debug APK is intended for development.

Both use a temporary debug signing key, not a production key. APKs from
different runs may use different keys, so Android may require uninstalling an
older build before installing a newer one.

Release Please opens a version and changelog PR from conventional commits.
After that PR is merged and the build passes, it creates a GitHub Release and
attaches an optimized, debug-signed APK. It updates `version.txt`, which the
build uses for the APK's `versionName` and numeric `versionCode`. The default
`GITHUB_TOKEN` may not automatically trigger CI for a Release Please PR; use
the workflow's manual dispatch if its checks do not start.

## Development

Install [mise](https://mise.jdx.dev/), then run:

```sh
ANDROID_SDK_ACCEPT_LICENSES=1 mise install
mise exec -- ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Setting `ANDROID_SDK_ACCEPT_LICENSES=1` accepts the
[Android SDK license terms](https://developer.android.com/studio/terms).
The Gradle wrapper is the authoritative Gradle version for builds. The project
uses native Android Views and Jsoup to keep the runtime small.

The current toolchain uses Java 27, Gradle 9.9.4, Android Gradle Plugin 9.5.3,
Kotlin 2.5.0, and Android SDK 37.2. The app targets API 37 and supports API 26
and newer. Robolectric runs the share and copy interaction tests on APIs 28 and
37; these tests do not replace testing on a physical device.

`ShareFlow` owns share selection, editing, copy state, and lookup results. Its
tests use an in-memory lookup callback; `MainActivity` connects it to Android
Views, the clipboard, saved instance state, and page fetching. Late lookup
results are ignored after edits or activity destruction. The app keeps native
Views and a plain state holder rather than adding Jetpack lifecycle dependencies.

GitHub Actions caches mise tools, Gradle dependencies and build outputs, and
Robolectric Android images. Each PR build uploads both debug and optimized APKs.

Dependabot checks Gradle dependencies and GitHub Actions weekly. GitHub
Dependabot does not support `mise.toml`; a Renovate configuration is included for
mise tools. Enable the [Renovate GitHub app](https://github.com/apps/renovate)
on this repository to activate those updates.

## License

[MIT](LICENSE)
