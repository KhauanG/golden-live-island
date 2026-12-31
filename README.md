<div align="center">

<img src="docs/demo.gif" alt="Golden Live Island, for Samsung Galaxy" width="100%">

# Golden Live Island

**A live island around your camera, for Samsung Galaxy.**

Music, calls, timers, deliveries, routes and messages, one tap away from any screen.

[Download](../../releases/latest) · [Português](README.pt-BR.md) · [Privacy](PRIVACY.md) · [Send feedback](../../issues/new)

</div>

<p align="center">
  <img src="docs/music.jpg" alt="Music card" width="24%">
  <img src="docs/chat.jpg" alt="Conversation card" width="24%">
  <img src="docs/delivery.jpg" alt="Delivery card" width="24%">
  <img src="docs/route.jpg" alt="Route card" width="24%">
</p>

<sub>Screens simulated on a Galaxy S25, using the app's real interface.</sub>
<p align="center"><sub>The phones are simulated. The island on them is drawn by the app itself.</sub></p>

## What it does

- **Lives around the camera.** The pill measures the clock, notifications, signal and battery in your status bar and fits the space that is left, so it doesn't cover them.
- **Several activities at once.** Each running activity is a small curved stroke beside the pill. Swipe to switch, tap to preview.
- **Music.** Album art, live wave, seek bar, 10 second jumps and audio output switcher.
- **Messages.** The conversation, the photo you received and quick replies, without leaving what you're doing.
- **Deliveries, rides and routes.** Reads the steps and the time left from the notification itself: "arrives in 8 min" becomes a progress bar.
- **Devices in 3D.** An animation when your watch, earbuds or speaker connects, with its battery.
- **Timer, stopwatch, alarms, calls, flashlight, recording, hotspot, Do Not Disturb** and more.
- **Your way.** Size, colors, gestures, animation pace, what each app may show, and where the island hides.

## Built to go easy on the battery

The island only wakes up when Android tells it something changed. With the screen off it draws nothing. The update check runs at most once a day, while the phone is charging.

## Requirements

| | |
|---|---|
| Android | 12 or newer |
| Samsung Galaxy | What it is designed and tuned for |
| Other brands | Experimental. It should run, but nobody has checked every phone yet. [Tell us how it looks on yours](../../issues/new) |

Known limits: phones with the camera in a corner get the island in the middle of the screen, and wide notches may hide part of the pill.

## Install

1. Download the `.apk` from the [latest release](../../releases/latest) and open it.
2. Open Golden Live Island and tap **Allow** on each item. If Android shows **Restricted setting**, open the app's info, tap the three dots at the top and choose **Allow restricted settings**.
3. On Samsung, open **Island health > Never sleeping apps** and add the app, so the phone doesn't close it.

**If Play Protect blocks the install:** in some countries, Brazil included, it blocks every app downloaded from a browser that asks for accessibility and notification access. The island needs both. You can install it from a computer with `adb install`, or read the code and build it yourself.

New versions show up inside the app, in **Updates**. Nothing is downloaded without your tap. [Obtainium](https://github.com/ImranR98/Obtainium) works too.

## Why these permissions

| Permission | Why |
|---|---|
| Accessibility | The only way to draw over the status bar and the lock screen. It reads the position of status bar icons and the name of the open app, not what is on your screen |
| Notification access | Messages, music, calls, deliveries and timers come from notifications |
| Internet and install apps | Only for the updater, in [`Novidades.kt`](app/src/main/java/com/khauan/ilha/Novidades.kt) |
| Nearby devices | Name and battery of the Bluetooth device that connected |
| List of installed apps | Lets you choose what each app may show |

There are no ads, no accounts and no analytics. Details in the [privacy policy](PRIVACY.md).

## Build

You need JDK 17 and the Android SDK 36.

```sh
./gradlew :app:testReleaseUnitTest :app:assembleRelease
```

Without the official key the build is signed with your debug key, so it won't install over the official version. The app name and the update repository are the first lines of [`app/build.gradle.kts`](app/build.gradle.kts). `simulador/` is a helper app that fakes music, calls and deliveries for testing.

The code and its comments are in Portuguese. Issues and pull requests in English or Portuguese are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md).

## License and trademarks

Code under [GPL-3.0](LICENSE).

This is an independent project. It is not made, sponsored or endorsed by Samsung, Apple, Google or any other brand. Samsung, Galaxy, Galaxy Watch, Galaxy Buds, AirPods, Beats, JBL and other names belong to their owners and are used only to say what the app works with. The 3D models are our own illustrations.
