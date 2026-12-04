---
title: Network
description: Send the app, or part of it, through a proxy, an SSH server or WireGuard.
eyebrow: Using Sumizuri
heading: Network
lead: Reach sites your network blocks, without a VPN for the whole device.
facts:
  - Proxy
  - SSH server
  - WireGuard
---

Some networks block or cut the connection to certain sites, such as video servers. Sumizuri can send its own traffic another way, without changing the rest of your device.

This is in **Settings**, **Network**. It is on Android and on computers.

## Add a connection

Tap **Add a connection** and pick its kind:

- **Proxy**: a SOCKS or HTTP proxy, with its **Server**, **Port**, and a **User name** and **Password** when it asks for them.
- **SSH server**: a server you can sign in to with SSH, such as a small cloud machine. Give its **User name on the server** and your **Private key**, with its passphrase if it has one. The fingerprint of the server is trusted the first time, and a server that answers with another one after that is refused.
- **WireGuard**: the `.conf` file from your WireGuard server or VPN provider, or a QR image of it. It runs inside the app, beside any VPN of the system.

**Test** checks that a connection works.

Passwords, keys and configs are encrypted on your device and never synced.

## Use it for

**Use it for** picks the way for each kind of title:

- **Video**
- **Manga**
- **Novels**
- **Everything else**, which is sync, updates, trackers and any site the app cannot place.

Each one goes **Straight**, or through one of your connections. For example, send only video through WireGuard and leave the rest straight.

**Add a rule for a source** gives one source a way of its own.

A change counts from the next site the app opens.
