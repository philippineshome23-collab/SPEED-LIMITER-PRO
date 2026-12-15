# MONOLABS

MONOLABS is an Android per-app network speed limiter. It routes selected apps through an
on-device `VpnService` forwarding engine, applies independent download/upload bandwidth buckets
per selected app, and reports live traffic rates in the ongoing VPN notification. The current
forwarding kernel supports IPv4 only; IPv6 traffic is routed into the VPN and blocked to prevent it
from bypassing the configured limits.

Download and upload limits (including their Mb/s or Kb/s units) can be changed while the VPN is
running. MONOLABS hot-applies the new rule without rebuilding the VPN tunnel. The top menu also
contains per-app traffic totals, a chart view, and CSV export. These usage reports show traffic
attributed by MONOLABS during the current VPN session; they are not historical device-wide usage
reports.

The menu includes a real network speed test that measures latency, download, and upload using
short controlled network transfers. It works independently of the VPN mode on Wi-Fi or mobile
data. SIM/carrier and signal-strength details use Android's phone/location data when available,
with TelephonyManager and Wi-Fi RSSI fallbacks when the primary cell-info list is empty. Android
does not expose a reliable cell-tower distance to this app, and Android controls its VPN status
indicator and required foreground notification.

While MONOLABS VPN is active, selected apps use AdGuard DNS's default ad/tracker-filtering IPv4
resolvers (`94.140.14.14` and `94.140.15.15`); Google and Cloudflare fallback resolvers are not
configured. These are classic DNS endpoints, separate from Android's system-wide Private DNS
setting. AdGuard currently documents `dns.adguard-dns.com` as its DNS-over-TLS hostname; this app
uses the IPv4 endpoints because Android's VPN builder accepts resolver IP addresses. Apps that use
their own encrypted DNS (DoH/DoT) may bypass this filtering. DNS filtering cannot remove every ad,
especially ads served from the same domains as app content or embedded directly in video, and may
affect app connectivity. It does not increase mobile radio signal or guarantee faster data, and does
not bypass carrier billing or data-plan limits. See [AdGuard's official DNS endpoint list](https://adguard-dns.io/kb/general/dns-providers/).

The `Block Websites` menu keeps a local domain blocklist and custom explanatory text across screen
navigation and app restarts. Entries are enforced only for apps selected on Home while the MONOLABS
VPN is active; the list is hot-applied to an active session. The custom text appears in the Filters
screen. The app does not intercept HTTPS certificates or replace a browser's encrypted-page error,
so blocked websites show the browser's normal connection/DNS error. Encrypted DNS or encrypted
client-hello features can hide domain information and may limit filtering for those connections.

The Android VPN consent screen is shown before traffic is routed. Android displays its VPN key
indicator automatically; apps cannot write custom text into the system status bar.

## Build

Open the project in Android Studio and build the `app` debug variant, or download the debug APK
from the GitHub Actions artifact. The app targets Android 16 (API 36) and requires Android 10
(API 29) or later.

## License

The app and its adapted local VPN forwarding engine are licensed under GPL-3.0. See `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
