<p align="center">
  <img src="store-listing/en-US/readme/hero.jpg" width="100%" alt="QuietGuard">
</p>

<p align="center"><strong>Decide which apps reach the internet.</strong></p>

<p align="center">A private firewall for Android. No root or account required. Firewall rules run on your phone.</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.bernaferrari.quietguard"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="80" alt="Get it on Google Play"></a>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.bernaferrari.quietguard%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fbernaferrari%2FQuietGuard%22%2C%22author%22%3A%22bernaferrari%22%2C%22name%22%3A%22QuietGuard%22%7D"><img src="assets/obtainium-badge.png" height="80" alt="Get it on Obtainium"></a>
</p>

<p align="center"><a href="https://quietguard.vercel.app/"><strong>Try the web demo</strong></a></p>

## Quiet by default

<p align="center">
  <img src="store-listing/en-US/readme/rules.jpg" width="100%" alt="Set it once, stay quiet: control every app (Camera blocked on Wi-Fi and mobile data), the log filtered to blocked connections grouped by app, and the rules for roaming, screen and lockdown">
</p>

- **Wi-Fi and mobile, separately.** Video can wait for Wi-Fi while the camera never connects at all.
- **See who tried.** Each connection shows the app, the server and whether it got through. Filter to the blocked ones, grouped by app.
- **Screen, roaming, lockdown.** Allow an app only while the screen is on, block roaming, lock everything down, and choose what new apps get.

## On a bigger screen

<p align="center">
  <img src="store-listing/en-US/readme/big-screen.jpg" width="100%" alt="Room for every rule: QuietGuard on a landscape tablet with the app list beside Camera's rules, and the firewall in dark mode on a phone in front">
</p>

## From NetGuard to QuietGuard

NetGuard and QuietGuard side by side. Every screen is redrawn with Material 3.

<p align="center">
  <img src="store-listing/en-US/readme/before-after.jpg" width="100%" alt="NetGuard, redrawn: NetGuard's app list and settings beside QuietGuard's">
</p>

QuietGuard is a fork of [NetGuard](https://github.com/M66B/NetGuard), Marcel Bokhorst's no-root firewall, and stays under the GPLv3. The interface and app logic are rewritten in Kotlin Multiplatform and Compose, with a packet engine in Rust. [What I wrote and what I inherited](docs/PROVENANCE.md).

## Private by design

QuietGuard filters on the device through Android's `VpnService`. Traffic never goes through a QuietGuard server, and there is no account, tracking or analytics. Update checks stay off unless you turn them on.

It is a local firewall, not an anonymity tool. The [threat model](docs/THREAT-MODEL.md) spells out what it protects and what it doesn't.

<sub>Building from source or contributing? See [DEVELOPMENT.md](docs/DEVELOPMENT.md) and [ARCHITECTURE.md](docs/ARCHITECTURE.md).</sub>
