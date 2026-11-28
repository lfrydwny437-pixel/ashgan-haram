# Prayer times and Qibla

## Algorithm source
Use `adhan@4.4.6` from https://github.com/batoulapps/adhan-js (MIT). It provides established astronomical calculations and Qibla bearing; do not replace it with guessed time offsets.

## Required user choices
- Location: explicit permission or manual city/coordinates. Never request GPS at first launch.
- Timezone: pass an explicit IANA timezone when formatting calculation results. Device timezone may not match the selected prayer location.
- Calculation method: user-selectable. The library includes `Tehran()` (Institute of Geophysics, University of Tehran) and other methods. Do not label it as universally correct for all Shia communities or local authorities.
- Asr school/madhhab: expose the library's supported options and explain the difference; do not silently assume.
- Adjustments: allow user-entered minute corrections, store the chosen configuration, and show the method name with each result.

## Safety and accuracy
- Check `prayerTimes.isValid` before displaying any result.
- Handle high-latitude/polar-resolution cases using a documented setting.
- Compare output against the user's chosen local religious authority calendar before production.
- Clearly label calculated results as calculations; do not imply official verification.
- Qibla output is a true-north bearing. A phone compass needs sensor permission/calibration and may need magnetic declination; always show a static bearing fallback.

## Candidate method IDs
- `tehran`: Tehran Institute of Geophysics method. User may choose it where locally appropriate.
- `muslim-world-league`, `egyptian`, `karachi`, `umm-al-qura`, `dubai`, `qatar`, `kuwait`, `moonsighting-committee`, `singapore`, `turkey`: other presets supplied by upstream Adhan JS.

No prayer calculation package has been installed into Lovable yet. See `docs/package-plan.md`.
