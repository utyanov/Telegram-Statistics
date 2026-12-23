# Telegram Statistics

A message statistics concept for Telegram on Android. This is an unofficial fork of [Telegram for Android](https://github.com/DrKLO/Telegram) 13.4.6, not affiliated with the Telegram team.

The new screen opens from **Settings → Statistics** and shows what you send, how much, and in which chats.

https://github.com/user-attachments/assets/acd3a203-f055-457e-83d3-5d2333cf94e7

> **Note:** accurate statistics require server support. This concept counts only the messages stored on your device, so history that was never loaded is missing from the numbers.

## Features

- **Chart by message type:** text, photos, videos, voice messages, video messages, stickers, GIFs, music and files, each with its share and count. Tap a type to hide or show it in the chart.
- **Periods:** day, week, month, year and all time. Use the arrows to move between periods or pick a specific day in the calendar.
- **Active chats:** sorted by the number of your messages in the selected period, with filters for all, private chats, groups, channels and bots.
- **Pinning:** long-press to select up to 10 chats, then pin or unpin them within the statistics screen. Telegram’s pin limits apply.
- **Search:** find a chat by name, with the same filters.

## How counting works

- Your outgoing messages and everything in Saved Messages are counted. Service messages are not.
- Data comes from the app’s local database.
- The screen does not request history from the server and does not send the results anywhere.
- Chats pinned in statistics are saved in the app settings on your device.

## Changes from the original

All paths are relative to `TMessagesProj/src/main/java/org/telegram/ui/`.

| File | Change |
| --- | --- |
| `StatisticsActivity.java` | New statistics screen |
| `SettingsActivity.java` | “Statistics” entry in Settings |
| `Components/CacheChart.java` | The chart can show counts, not only file sizes |
| `Components/Premium/LimitReachedBottomSheet.java` | The pin limit sheet accepts a preset value |

## License

Like the original, this project is distributed under the [GNU GPL](LICENSE). If you publish a build, publish its source code too.
