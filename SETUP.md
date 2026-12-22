# Setup: one-tap Jam on the Galaxy Tab

Takes about 10 minutes, done once. Your dashboard (spotijam.lovable.app) and Spotify login stay as they are.

## 1. Update the dashboard in Lovable

1. Open the Jam Station project in Lovable.
2. Paste the prompt from [LOVABLE_PROMPT.md](LOVABLE_PROMPT.md) and let Lovable apply it.
3. Publish.

## 2. Install Jam Helper on the tablet

1. On the tablet, open Chrome and go to
   **https://github.com/dominikmeixner/jam-helper/releases/latest**.
2. Under *Assets*, tap **JamHelper.apk**. If Chrome warns that the file may be harmful, tap **Trotzdem
   herunterladen** (Download anyway).
3. Tap **Öffnen** (Open) when the download finishes.
4. Android says Chrome isn't allowed to install apps:
   1. Tap **Einstellungen** (Settings).
   2. Turn on **Diese Quelle zulassen** (Allow from this source).
   3. Go back and tap **Installieren** (Install).
5. If Play Protect asks to scan the app, scanning is fine. Then choose **Trotzdem installieren** (Install anyway).

## 3. Allow restricted settings (Android 13 and newer)

Android blocks accessibility for apps installed from a file until you allow it once.

1. Open **Jam Helper** and tap **Open App info**.
2. Tap **⋮** (top right), then **Eingeschränkte Einstellungen zulassen** (Allow restricted settings), and
   confirm with your PIN or fingerprint.
   - Don't see this menu item? Do step 4 first. When Android says the setting is restricted, come back and
     do this step.

## 4. Turn on the accessibility service

1. In Jam Helper, tap **Open accessibility settings**.
2. Tap **Installierte Apps** (Installed apps), then **Jam Helper**, then switch it **On**, then **Zulassen**
   (Allow).
3. Go back to Jam Helper. It should say **✓ Service is ON**.

## 5. Test it

1. In Jam Helper, tap **Start / fetch Jam now**. Spotify opens, taps through by itself (about 5–10 seconds),
   and the dashboard opens with the QR.
2. In the dashboard, long-press the clock, open **Settings**, and tap **Test helper app**. You should see
   "Jam Helper is installed and ready ✓".
3. From now on, tap **Start a Jam** on the dashboard.

## 6. Volume from your phone

1. Open Jam Helper. Under **Volume remote (phone)** it shows the address and PIN, for example
   `On · http://192.168.1.50:8765 · PIN 4821`.
2. On your phone, connected to the same Wi-Fi, scan the **Volume** QR on the dashboard, or type that address.
3. Enter the PIN. Then save the page to your home screen (Chrome: ⋮ → *Zum Startbildschirm hinzufügen*,
   Add to Home screen).
4. Optional: set **Max volume** in Jam Helper so nobody can go above it. You can also **Change PIN**.

**Tip:** give the tablet a fixed address in your router (often called *DHCP-Reservierung* / DHCP
reservation). Then the address and the phone's bookmark never change. Without it, Jam Helper updates the
dashboard's QR by itself whenever the address changes, but saved bookmarks would break.

## 7. Recommended tablet settings

Settings app paths below are for Samsung One UI in German.

**Keep Jam Helper running.** Go to **Einstellungen → Akku → Hintergrundnutzungslimits →
Apps, die nie in den Standby-Modus wechseln** (Apps that never sleep), and add **Jam Helper** and
**Chrome** (or Jam Station). Otherwise Samsung may switch the service off after a few days, and Start Jam
will then say the service is off.

**Screen timeout.** The dashboard keeps the screen on by itself while it's open. Set **Anzeige →
Bildschirm-Timeout** to 10 minutes anyway, as a backup.

**Don't use App Pinning (Bildschirm anheften).** A pinned app can't open other apps, so Start Jam couldn't
open Spotify.

## Troubleshooting

| What you see | What to do |
|---|---|
| Start a Jam opens the GitHub page | Jam Helper isn't installed. Do step 2. |
| "Turn on Jam Helper's accessibility service first" | Do step 4. If it keeps happening after a few days, see *Keep Jam Helper running* above. |
| Toast "couldn't finish automatically" | Spotify probably renamed a button. Use the manual route (Link teilen → Mehr → Jam Station) for now. Then in Jam Helper, tap **Share last failure report** and send it to whoever maintains this. The fix is a one-word label change. |
| The dashboard opens but no QR appears | Open Jam Helper and check the **Dashboard URL** is `https://spotijam.lovable.app`. |
| A message says Jam Helper read your clipboard | Normal. That's how it picks up the copied Jam link. |
| The switch in accessibility settings is greyed out | Do step 3. |
| Phone says "Tablet not reachable" | The phone must be on the same Wi-Fi, not on mobile data or a guest network. Check the address in Jam Helper. |
| Volume stops partway up when using headphones/AUX | Android's hearing-protection limit. Confirm the warning once on the tablet, or use USB/Bluetooth to the amp. |

## Signing key (for maintainers)

Releases are signed with the key in `signing-key/` in Dominik's Spotijam folder. Never commit it.

The GitHub repo needs these 4 secrets, under **Settings → Secrets and variables → Actions → New repository
secret**. Values are in `jam-helper-signing-KEEP-PRIVATE.txt`.

| Secret | Value |
|---|---|
| `JAM_KEYSTORE_BASE64` | Run `[Convert]::ToBase64String([IO.File]::ReadAllBytes("jam-helper-release.jks"))` in PowerShell inside the `signing-key` folder, and paste the output. |
| `JAM_KEYSTORE_PASSWORD` | The store password. |
| `JAM_KEY_ALIAS` | `jamhelper` |
| `JAM_KEY_PASSWORD` | The key password (same as the store password). |

To publish a new version, tag it (`git tag v1.0.1 && git push origin v1.0.1`), or go to **Actions → Release
APK → Run workflow**.
