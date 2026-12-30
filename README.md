<div align="center">

<img src="docs/images/en/hero.webp" alt="Solco: the collection, a vinyl on the turntable and a disc just recognized">

<br><br>

[![Build](https://github.com/andreche42/solco/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/andreche42/solco/actions/workflows/build.yml)
[![Android 8+](docs/images/badges/android.svg)](#-try-it)
[![Kotlin and Compose](docs/images/badges/kotlin.svg)](app/src/main/java/io/github/andreche42/solco)
[![Material You](docs/images/badges/material.svg)](#-what-it-does)
[![Data from MusicBrainz](docs/images/badges/data.svg)](https://musicbrainz.org)

**[Website](https://andreche42.github.io/solco/)** · **English** · [Italiano](README.it.md)

</div>

Point the camera at the barcode. Solco works out **which album it is** and **whether it's a vinyl or a CD**, finds the cover and the tracks, and puts it on your shelf. Then tap it, and the disc starts to spin.

*Solco* is Italian for the groove of a record.

<div align="center">
<br>
<img src="docs/images/turntable.webp" width="62%" alt="A vinyl spinning on Solco's turntable, with the needle on the second track">
<br><br>
</div>

## 💿 What it does

<table>
<tr>
<td width="34%"><img src="docs/images/en/scan-added.webp" alt="Solco recognized a vinyl and added it"></td>
<td>

### Just scan

Nothing to pick and nothing to type: a recognized disc goes straight into the collection, and you can already move on to the next.

- **Vinyl or CD**, it tells by itself.
- When different releases share a barcode, it asks which one is yours.
- If you already have a disc, it says so instead of adding it twice.
- No barcode? **Search by name**.
- Not in the archive? **Write it yourself**: your own photo as the cover, the track list side by side (you can paste it whole), label, year and more. Every disc can be edited later too.

</td>
</tr>
<tr>
<td>

### A real turntable

Every album has its own disc, with the cover on the label.

- The **grooves** follow the length of the tracks: tap a song and the needle moves right there.
- Tapping a song also plays a **preview** of it, streamed from Apple Music when it's there.
- Switch to **side B** and the record flips over.
- **CDs** have their printed face, their reflections and a display with the track number.

Below are the tracks, their lengths, the label, the year and the catalog number.

</td>
<td width="34%"><img src="docs/images/en/vinyl.webp" alt="The page of a vinyl: turntable, cover, sides and tracks"></td>
</tr>
<tr>
<td width="34%"><img src="docs/images/en/home.webp" alt="The collection, with discs coming out of their sleeves"></td>
<td>

### Your shelf

Discs peek out of their sleeves, black or silver: you can tell vinyls from CDs at a glance.

- Filter by format, search, and sort by artist, title, year or last added.
- **Material You**: the colors come from your wallpaper, in light and dark.
- The collection **stays on the phone** and opens without a connection. **Export** it to a file and **import** it on another phone.
- When a new version is out you get **just a notification**: the app never downloads or installs anything by itself. After an update it tells you **what's new**.
- In English and Italian.

</td>
</tr>
</table>

<div align="center">
<img src="docs/images/en/cd.webp" width="30%" alt="A CD on the platter, with the track display">
&nbsp;&nbsp;&nbsp;
<img src="docs/images/en/vinyl-dark.webp" width="30%" alt="The page of a vinyl in dark theme">
</div>

## 📲 Try it

You need a phone with **Android 8** or later.

**[Download the latest version](https://github.com/andreche42/solco/releases/latest)**: take the APK at the bottom of the page and open it on the phone. It isn't on the Play Store. You can also build it yourself.

> [!NOTE]
> If you had a test APK, uninstall it first: it's signed differently, and its collection is lost. From 0.1.0 on, each version updates the one before.

## 🔒 Privacy

The collection is kept on the phone and in its Android backup. Solco has no accounts, no ads and no server of its own.

It sends out only the barcodes and names you look up, to [MusicBrainz](https://musicbrainz.org), and asks the [Cover Art Archive](https://coverartarchive.org) for covers. When you play a preview it sends them to Apple too, which streams the music. The covers you photograph stay on the phone, and in the files you export. When you open it, it asks GitHub if a new version is out, which you can turn off in the settings. What the camera sees while scanning is never saved or sent. Google's [ML Kit](https://developers.google.com/ml-kit) reads them on the phone, and may send Google usage statistics.

## 🛠️ Build it yourself

You need JDK 21 and the Android SDK. [Android Studio](https://developer.android.com/studio) installs both.

```bash
git clone https://github.com/andreche42/solco.git
cd solco
./gradlew installDebug          # installs it on the connected phone
./gradlew testDebugUnitTest     # runs the tests
```

<details>
<summary><b>How it's made</b></summary>
<br>

| Where | What |
| --- | --- |
| [`data/MusicBrainz.kt`](app/src/main/java/io/github/andreche42/solco/data/MusicBrainz.kt) | From a barcode to an album, and the choice between vinyl and CD |
| [`data/Collection.kt`](app/src/main/java/io/github/andreche42/solco/data/Collection.kt) | The collection, in a Room database |
| [`ui/Turntable.kt`](app/src/main/java/io/github/andreche42/solco/ui/Turntable.kt) | Turntable, arm and needle |
| [`ui/DiscArt.kt`](app/src/main/java/io/github/andreche42/solco/ui/DiscArt.kt) | Vinyls, CDs and sleeves, all drawn with Compose |
| [`ui/ScanScreen.kt`](app/src/main/java/io/github/andreche42/solco/ui/ScanScreen.kt) | Camera (CameraX) and barcode reading (ML Kit) |

The screens on this page are drawn by the real app, in [`ScreensTest`](app/src/test/java/io/github/andreche42/solco/ScreensTest.kt).

</details>

## 🙏 Thanks to

- [MusicBrainz](https://musicbrainz.org), the free encyclopedia of music, and the people who write it. If one of your discs is missing, [you can add it](https://musicbrainz.org/doc/How_to_Add_a_Release), and everyone will find it.
- [Cover Art Archive](https://coverartarchive.org) for the covers, which belong to their owners.

The albums on this page are invented, covers included.
