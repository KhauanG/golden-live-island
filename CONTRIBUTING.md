# Contributing

Thanks for helping. English and Portuguese are both fine. *Pode escrever em português.*

**Reports.** The best way is **Send feedback** inside the app: it fills in the version and phone for you. Reports are public, so please leave out names, phone numbers, addresses and codes, and check your screenshots before attaching them.

**Phones that aren't Samsung.** Telling us that it works is as useful as telling us that it doesn't. A screenshot of the status bar with the island on it helps a lot.

**Code.**
- Every change has to keep the island stable and light on battery. No polling, no wake locks, and nothing running with the screen off.
- What the island reads never leaves the phone. Only `Novidades.kt` may use the internet.
- Text on screen always comes in both languages: `tr("português", "English")`.
- Rules about notifications go in plain functions with a unit test. Use invented names and messages in tests, never real ones.
- Run `./gradlew :app:testReleaseUnitTest` before opening the pull request.
- Don't copy code from other projects unless their license allows it, and say so in the pull request.
