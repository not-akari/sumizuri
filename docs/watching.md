---
title: Watching
description: Watch anime and video, pick quality, subtitles and audio, and set the player the way you like.
eyebrow: Using Sumizuri
heading: Watching
lead: A player for episodes and movies, with subtitles, skip buttons and a mini player.
---

Video sources show under the **Video** tab of Browse. Their titles have episodes instead of chapters.

## The player

Tap an episode to play it. Tap the video to show the controls:

- Play, pause, and the time bar to seek.
- **Previous episode** and **Next episode**, and **Episodes** for the whole list.
- **Quality** and **Server**, when the source offers several.
- **Subtitles**, **Audio** and **Speed**.
- **Aspect ratio**: **Fit**, **Fill** or **Stretch**.
- **Lock** keeps the controls from being touched by mistake. **Unlock** brings them back.
- **Full screen** and **Mini**, which keeps the video playing in a small window while you use the rest of the app.

**Skip intro** and **Skip ending** show when the source knows where they are.

## Touch and mouse

- Double tap the left or right side to go back or forward. The middle pauses.
- Drag sideways to seek, and drag on the right side to change the volume.
- Hold to play faster for a moment.

**Swipe gestures** in the player settings turns the drags off, leaving taps only.

## Subtitles and audio

- **Subtitles** picks a track, or **Load a subtitle file** from your device.
- **Audio** picks a track, and **Sub or dub** picks which you prefer when a source has both.
- **Subtitle size**, **Color**, **Style** and **Position** change how they look, with a preview.

## Player settings

**Settings**, **Player**:

- **Default speed** and **Default quality**.
- **Resume where I left off**.
- **Autoplay next episode**, a few seconds after one ends.
- **Mark as watched at**, how far in an episode counts as watched.
- **Seek step for arrows and double tap** and the **Skip forward button**.
- **Speed while holding**.
- **Show subtitles** and **Subtitle language**.
- **Hide controls after**.
- **Ambient light** makes the bars around a video glow in its colors.
- **Try the next server by itself** when a video does not load.

## When a video does not play

The player says what went wrong and offers **Try again** or **Try another source**.

- **Pass the bot check** opens the site so you can pass it. The source then uses it too.
- **Show video log** shows what the player is doing, with a copy button for a bug report.
- If the connection to a video server is cut as it starts, a filter on your network may block that server. A proxy or WireGuard in [Network](/network) can get around it.
- Video on a computer needs libmpv. It comes with the app on Windows. On a Mac install mpv with Homebrew (`brew install mpv`), and on Linux install the `libmpv2` package, then open the app again.
