# Prompt to paste into Lovable

Paste everything in the box into Lovable's chat for the `spotijam` project. Part A is needed for one-tap
Start Jam. Parts B and C are improvements from the review and can be left out.

```
Please make these changes to Jam Station. Keep the existing design and behaviour otherwise.

A. ONE-TAP JAM via the "Jam Helper" Android app (package at.meixner.jamhelper)
1. The big "Start a Jam" button currently links to spotify://. Change its href to this Android intent URL
   (keep it a plain <a href>, it must be a direct user tap):
   intent://start#Intent;scheme=jamstation;package=at.meixner.jamhelper;S.browser_fallback_url=https%3A%2F%2Fgithub.com%2Fdominikmeixner%2Fjam-helper%2Freleases%2Flatest;end
   Change the two hint lines under it to one small line:
   "No helper app? In Spotify: Jam → Link teilen → Mehr → Jam Station"
2. While a Jam QR is shown, add a small secondary button "Refresh link" next to the clear button
   (same style, min height 56px) that uses the same intent URL. (The helper fetches the invite link of the
   Jam that is already running instead of starting a new one.)
3. In Settings, add a section "Jam Helper app" with:
   - a button "Test helper app" linking to
     intent://ping#Intent;scheme=jamstation;package=at.meixner.jamhelper;S.browser_fallback_url=https%3A%2F%2Fgithub.com%2Fdominikmeixner%2Fjam-helper%2Freleases%2Flatest;end
   - the text "Shows a message on the tablet saying whether Jam Helper is installed and switched on. If it's
     not installed, this opens the download page."
4. Also accept the Jam link as a ?jam=<url> query parameter on the main page: run it through the same
   extraction/validation as /share, save it, then remove the parameter with history.replaceState.

B. JAM LINK HANDLING
5. Tighten validation: only https. Accept spotify.link/<code> and spotify.app.link/<code>. For open.spotify.com
   ONLY accept paths /socialsession/<id> (optionally prefixed by /intl-xx). Reject track/playlist/album links
   and keep the existing link when a share is rejected.
6. Normalise open.spotify.com Jam links before saving: keep only
   https://open.spotify.com/socialsession/<id>?si=<si> and drop utm_source, utm_medium, sci and any other
   parameters. This makes the QR code much less dense and easier to scan from across the room.
7. Rename the "End Jam" button to "Clear link" (keep the tap-twice confirm, as "Tap again to clear"). It only
   clears the QR here; it does not end the Jam in Spotify.
8. Store when the link was saved. Show "Link added HH:MM" in small muted text under the QR subtitle.
   Auto-clear the link 12 hours after it was saved, and also when night dimming starts.

C. READABILITY FROM 3 METRES (tablet viewport is 1280x800 CSS px)
9. Artist 34px, Up next track title 24px, Up next artist 22px, "UP NEXT" label 18px, elapsed/remaining
   time 20px, QR subtitle 22px. Remove the album line on the main screen.
```

## D. Volume QR (for Jam Helper 1.1.0+)

```
Add a small "Volume" QR to the Jam card:
- Settings: new field "Volume remote URL" (must start with http:// or https://), saved in localStorage.
- Also accept it via URL param ?volume=<url>, save it, then remove the param with history.replaceState.
- If set, show a 96px QR of that URL (white rounded tile) in the Jam card's bottom-left corner, labelled "Volume". It should also appear on the idle screen. Hide it when empty.
```

After Lovable applies it, check on the tablet:
- Settings → **Test helper app** shows the "ready ✓" message once Jam Helper is set up.
- **Start a Jam** opens Spotify, taps through, and comes back with the QR.
