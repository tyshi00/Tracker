# Tracker

A small health tracker for the Light Phone III. Keep tabs on water, sleep, movement, and optionally your cycle, weight, mood, and notes, without distractions.

This is the app module. See the [main README](../README.md) for the full repo overview.

## Features

- **Water**: log how much you drink each day, in whatever unit you prefer.
- **Sleep**: log the date and time you fell asleep and woke up (e.g. sleep 07/07/26 11:30 PM, wake 07/08/26 7:00 AM), and the hours are calculated for you. Bedtime and wake time can be saved separately, so you can add your wake time the next morning.
- **Movement**: track Steps, Laps, Distance, or Time independently, each with its own weekly and monthly totals. Pick which one shows on Home and turn off any you don't use.
- **Cycle** *(optional)*: log period start/end dates, plus Flow, Energy, and Mood for each day of the cycle, since flow often varies day to day. Home shows your next expected date. Off by default; turn it on in Settings.
- **Weight** *(optional)*: log a starting weight and your current weight over time. Shows your average change per week as one neutral number, with no "loss" or "gain" framing. Off by default.
- **Mood** *(optional)*: pick up to 5 feelings from a categorized list and add a short note. Off by default. The form clears after each save, so logging another mood later the same day is easy. If Cycle is on, its mood field links here so you don't log twice.
- **Notes** *(optional)*: a freeform space for anything the other trackers don't cover, up to 370 characters per entry, with multiple entries per day. Off by default. The Home tile shows only when your last entry was, not what it says.
- **Quick backup**: the Back up button on the Home screen saves your data with one tap and confirms when it's done. Each backup replaces the previous one. Tracker keeps a single backup file active.
- **Backdating**: every entry screen has a calendar date picker, so a missed day can still be logged.
- **History, review and edit**: Water, Movement, and Sleep show last month's total and a yearly average, and each has a **Review entries** list. Cycle, Weight, Mood, and Notes keep a list of past entries. Tap any entry to correct it or delete it. Cycle days can be edited or added from a cycle's edit screen. Water and Movement entries are one total per day; editing replaces that day's total.
- **Settings**: switch between dark and light themes; turn Water, Movement (with a Movement Type submenu for Steps/Laps/Distance/Time), Sleep, Cycle, Weight, Mood, or Notes on or off; or manage your data. **Data Management** exports a backup on demand, restores from the last backup, or resets all data (a backup is also exported automatically whenever the app goes to the background and backed up by Light's Tool Manager). **Units & Formats** sets your default water unit, distance unit, date format (mm/dd/yyyy, dd/mm/yyyy, or yyyy/mm/dd, used everywhere a date appears), and time format (AM/PM or 24-hour, used for Sleep).

## Screenshots

<table>
<tr>
<td><img src="screenshots/home_screen.png" width="200" alt="Home screen"><br><sub>Home</sub></td>
<td><img src="screenshots/home_screen_2.png" width="200" alt="Home screen with Cycle tile"><br><sub>Home (Cycle enabled)</sub></td>
<td><img src="screenshots/water_screen.png" width="200" alt="Water screen"><br><sub>Water</sub></td>
</tr>
<tr>
<td><img src="screenshots/water_history.png" width="200" alt="Water history screen"><br><sub>Water history</sub></td>
<td><img src="screenshots/mood_screen.png" width="200" alt="Mood screen"><br><sub>Mood</sub></td>
<td><img src="screenshots/sleep_screen.png" width="200" alt="Sleep screen"><br><sub>Sleep</sub></td>
</tr>
<tr>
<td><img src="screenshots/cycle_screen.png" width="200" alt="Cycle screen"><br><sub>Cycle</sub></td>
<td><img src="screenshots/cycle_screen_2.png" width="200" alt="Cycle screen scrolled down"><br><sub>Cycle (scrolled)</sub></td>
<td><img src="screenshots/settings_screen.png" width="200" alt="Settings screen"><br><sub>Settings</sub></td>
</tr>
</table>

## Installation

See [Installation](../README.md#installation) in the main README.

## Credits

Built on the [Light SDK](https://github.com/lightphone/light-sdk) by The Light Phone (MIT). The original copyright notice is kept in [LICENSE](../LICENSE), and the SDK's own README is kept in [README.light-sdk.md](../README.light-sdk.md).

## License

MIT. See [LICENSE](../LICENSE).

## Disclaimer

Unofficial, independent open-source project — not affiliated with or endorsed by The Light Phone, Inc. Light Phone and Light OS are trademarks of The Light Phone, Inc.
