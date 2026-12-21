# Contributing to LewdBox

Contributions, bug reports, parser fixes, and pull requests are welcome!

## Prerequisites

- **JDK 17 or 21** (CI runs Temurin JDK 21)
- **Android SDK (API 35)**

## Local Development & Verification

Before opening a pull request, please verify compilation, unit tests, and Android Lint:

```bash
./gradlew testDebugUnitTest lintDebug
```

To build a release APK locally:

```bash
./gradlew assembleRelease
```

## Guidelines

- Keep all code, comments, UI text, and commit messages in **English**.
- Never commit API keys, personal credentials, or `.keystore` files (use `local.properties`, which is gitignored).
- Add or update JVM unit tests under `app/src/test/java/com/r34browser/app/` whenever changing security logic, parsers, backup serialization, or update verification.
- Never silently swallow `CancellationException` inside `suspend` functions.
- Always preserve Room migration paths when modifying database entities.
