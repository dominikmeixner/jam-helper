# Jam Helper

A small Android companion for the **Jam Station** dashboard (https://spotijam.lovable.app). It turns the
dashboard's **Start a Jam** button into a real one-tap action:

1. Dashboard opens `jamstation://start`.
2. Jam Helper's accessibility service opens Spotify and taps, by label:
   **Erstellen → Jam → Link teilen → Link kopieren**.
   If a Jam is already running, it opens that one (the "Jam von …" pill) instead of starting a new one.
3. It reads the copied link and opens `https://spotijam.lovable.app/share?text=<link>`, the dashboard's
   existing share route. The QR appears.

If "Link kopieren" isn't there, it falls back to **Mehr → (Mehr) → Jam Station** in the share sheet. If
anything fails, it leaves Spotify open and shows a toast with the 2-tap manual route:
**Link teilen → Mehr → Jam Station**.

## Please read: this automates Spotify's UI

Spotify has **no API for Jams**. Jam Helper works by finding Spotify's buttons by their text (German and
English) and tapping them, like a person would. It never uses screen coordinates, private APIs, cookies or
tokens.

The catch is that **a Spotify app update can rename or move a button**, and then the one-tap flow stops
until the label is updated. When that happens:

- **Option 1, no rebuild:** in Jam Helper, open *Edit labels*, change the text, and save.
- **Option 2, permanent:** edit [`app/src/main/assets/spotify_labels.json`](app/src/main/assets/spotify_labels.json)
  (the only place labels live) and tag a new release.

To see what Jam Helper sees on a screen, use *Capture a Spotify screen* or *Share last failure report*.

The labels were taken from a screen recording of Spotify on a Galaxy Tab in German (December 2026).

**Privacy:**
- Jam Helper makes **no outgoing connections**.
- It only taps through Spotify after you press Start Jam.
- Reports are only shared when you press *Share*.
- Its only network use is the volume remote (below), which listens on your home Wi-Fi.

Android shows a strong warning when you enable any accessibility service. That warning is generic and
correct: such a service *can* read the screen.

## Volume remote (since 1.1.0)

Any phone on the same Wi-Fi can change the tablet's media volume. Open `http://<tablet-ip>:8765`, or scan
the **Volume** QR on the dashboard, and enter the PIN shown in Jam Helper.

- **What you get:** a slider, −/+ and Mute.
- **Max volume:** a limit you set in Jam Helper (default 80%). The tablet's own volume buttons are pulled
  back to it too.
- **Security:**
  - Only connections from the home network are answered.
  - Requests must address the tablet by IP or `.local` name, which blocks DNS-rebinding.
  - 5 wrong PINs lock the remote for a minute.
- **Address changes:** when the tablet's address changes, Jam Helper opens the dashboard with
  `?volume=<url>` so the QR stays correct.
- **Plain http:** the page uses `http://` because it runs on the tablet inside your home network.

## Install / update

On the tablet, open https://github.com/dominikmeixner/jam-helper/releases/latest and install
**JamHelper.apk**. Full walkthrough: [SETUP.md](SETUP.md).

## Development

- Kotlin, minSdk 26, no third-party runtime dependencies.
- Unit tests (including [`VolumeApiTest`](app/src/test/java/at/meixner/jamhelper/VolumeApiTest.kt) for the volume remote):
  - [`JamFlowTest`](app/src/test/java/at/meixner/jamhelper/JamFlowTest.kt) runs the whole flow against a
    simulated Spotify built from the recorded screens.
  - [`LinkExtractorTest`](app/src/test/java/at/meixner/jamhelper/LinkExtractorTest.kt) covers link parsing
    and cleanup.
  - [`LabelConfigTest`](app/src/test/java/at/meixner/jamhelper/LabelConfigTest.kt) checks the label file.
- **CI** (`.github/workflows/ci.yml`) runs on every push: unit tests, lint and a debug build.
- **Release** (`.github/workflows/release.yml`) runs when you push a tag `vX.Y.Z`. It builds a signed APK and
  attaches it to a GitHub Release as `JamHelper.apk`. It needs the 4 signing secrets described in SETUP.md.

```bash
git tag v1.0.1 && git push origin v1.0.1
```
