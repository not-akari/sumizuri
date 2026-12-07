---
title: Sync your devices
description: Keep your library, progress, shelves and sources the same on every device, through a server of your own.
eyebrow: Using Sumizuri
heading: Sync your devices
lead: Your library on every device, on a server you own.
---

Sync needs a Sumizuri sync server. We do not run one for you. To host your own, see [Run a sync server](/sync-server).

What you sync is locked on your device with your password before it is sent, so the server cannot read it.

## Connect

Open **Profile** and tap **Sync**.

1. Type the **Server address**, such as `sync.example.com`, or `192.168.1.20:8080` for a server on your home network, and tap **Connect**.
2. Sign in, or make an account:
   - A new server has no owner yet. Type the **Setup code** from the log of the server to become its owner.
   - To join someone else's server, you need an **Invite code** from them.
3. Save your **Recovery key**. It is the only way back into your account if you forget your password and have no other device signed in.
4. Pick a profile on the server, or make one, to sync this profile with.

On a new device, the first start offers **Sync from another device**, which does the same.

## What syncs

**What syncs** picks what this device sends and takes:

- **Library and progress**: titles, read marks, where you stopped, bookmarks, favorites and history.
- **Shelves**: which title is on which, and their order.
- **Sources**: installed sources, repos and their settings.
- **Reading settings**: how you read and watch.

Downloaded chapters, and settings that belong to one device such as the look and layout, never sync.

Each profile on a device syncs with one profile on the server. Another profile on the same device can sync with another one.

## When it syncs

**When to sync** sets how often, up to every six hours, or **Only when I ask**. **Sync now** syncs right away.

When something changed on two devices before they synced, the app keeps the sensible side: a title stays in the library, the further place wins, and shelves from both are kept.

**Sync history** lists past syncs. **Sync again from scratch** joins this device and the server again as on the first sync, without removing anything.

If the server cannot be reached, your library keeps working, and your changes sync once it is back.

## Your account

- **Two-step sign in** asks a new device for a code from an authenticator app after the password.
- **Devices** lists the devices signed in. **Sign out** ends one of them.
- **Sign out** on this device stops it syncing. Its library stays as it is.
- Forgot your password? **Use your recovery key** sets a new one, and your synced data stays readable.

The owner and admins of a server also see **Server admin**, to make invite codes and manage users and settings.
