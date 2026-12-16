# MONOLABS

MONOLABS is an Android per-app network speed limiter. It routes all other installed apps
(automatically included by default; Android excludes the VPN app itself) through an on-device
`VpnService` forwarding engine, applies independent
download/upload bandwidth buckets per app, and reports smoothed live traffic rates in the ongoing
VPN notification. The current
forwarding kernel supports IPv4 only; IPv6 traffic is routed into the VPN and blocked to prevent it
from bypassing the configured limits.

Download and upload limits (including their Mb/s or Kb/s units) can be changed while the VPN is
running. MONOLABS hot-applies the new rule without rebuilding the VPN tunnel. The top menu also
contains per-app traffic totals, a chart view, and CSV export. These usage reports show traffic
attributed by MONOLABS during the current VPN session; they are not historical device-wide usage
reports.

The menu includes a real network speed test that measures latency, download, and upload using
cache-busted transfers through Cloudflare's public `speed.cloudflare.com` endpoints. Download and
upload samples use larger controlled payloads, live progress updates, and HTTP response validation
to reduce cached or incomplete readings. It works independently of the VPN mode on Wi-Fi or mobile
data. SIM/carrier and signal-strength details use Android's phone/location data when available,
with TelephonyManager and Wi-Fi RSSI fallbacks when the primary cell-info list is empty. Android
does not expose a reliable cell-tower distance to this app, and Android controls its VPN status
indicator and required foreground notification.

The `Global Locations` page makes lightweight TCP latency checks to 38 public AWS regional S3
endpoints and 42 public Ookla/Leaseweb test servers: Makati, Philippines, plus locations across
the Americas, Europe, Asia, Africa, and Oceania. It resolves and displays each
tested IP at runtime and shows measured latency with blue (strongest), green, and red tiers. A new
scan starts two seconds after the previous scan completes while the page is open; scans do not
overlap. Choosing a row highlights a test target and labels
the active VPN notification with that location; it does not route traffic through the test endpoint
or boost cellular signal. These are public test endpoints, not MONOLABS VPN servers. The probes bind
to a non-VPN underlying network. The dashboard also includes every ISO country/territory flag, plus
the EU and UN flags. A directory-only row without a verified test endpoint is explicitly marked
`NO VERIFIED PING SERVER`, is not selectable, and does not show a fabricated latency.
See
[AWS's regional S3 endpoint list](https://docs.aws.amazon.com/general/latest/gr/s3.html) and
[Ookla's server directory](https://bench.laset.com/servers.html).

All verified latency-test locations are available without ads or locks. The dashboard shows one flat
location list and a Waiting-for-test state when no measurement is available. Verified endpoint rows
show their measured latency in milliseconds and signal bars derived from that latency. These are TCP
latency indicators, not download-throughput readings or a faster VPN route. Location rows stay in
stable catalog order when measurements refresh; a failed refresh keeps the last successful latency
and marks it as `LAST SUCCESSFUL PING`. Selecting a verified location highlights
the test target and labels the active VPN notification; selection does not automatically advance to
another location or route traffic through the endpoint. These are latency-test targets, not VPN exit
servers.

On app launch, MONOLABS shows a dark branded onboarding screen with the cyan-lit anime mascot,
animated MONOLABS title and three blue loading dots. The mascot points toward a styled feature
card describing the free server trial, faster servers, and no payment. Tapping `CONTINUE` opens
the home screen; the intro does not leave the launch screen automatically.

While MONOLABS VPN is active, selected apps use the shared IPv4 AdGuard DNS resolver
(`94.140.14.14`) across every server profile for AdGuard's default ad/tracker filtering. The resolver
is not region-specific, and the dashboard's direct latency probes to AWS and Ookla test endpoints
bypass it. The app does not configure `1.1.1.1` as a MONOLABS VPN resolver. This is a classic DNS
endpoint, separate
from Android's system-wide Private DNS setting. Apps that use
their own encrypted DNS (DoH/DoT) may bypass this filtering. Cloudflare Families and Quad9 provide
malware/phishing and/or adult-content filtering, not general ad blocking; Mullvad's public DNS
service was discontinued in November 2026, so none is used as an ad-filtering fallback. DNS
filtering cannot remove every ad, especially ads served from the same domains as app content or
embedded directly in video, and may affect app connectivity. It does not increase mobile radio
signal or guarantee faster data, and does not bypass carrier billing or data-plan limits. See the
[AdGuard DNS endpoint list](https://adguard-dns.io/kb/general/dns-providers/),
[Control D free resolver documentation](https://docs.controld.com/docs/free-dns),
[Cloudflare's resolver feature list](https://developers.cloudflare.com/1.1.1.1/ip-addresses/),
[Quad9's service features](https://www.quad9.net/service/service-addresses-and-features), and
[Mullvad's DNS shutdown notice](https://mullvad.net/en/blog/shutting-down-our-public-encrypted-dns-servers-and-sponsoring-quad9-instead).

The Android VPN consent screen is shown before traffic is routed. The notification content title
uses the selected test location; Android still controls its app attribution line and VPN key
indicator, and apps cannot write custom text into the system status bar.

MONOLABS also schedules a high-priority `MONOLABS WHAT'S NEW` notification after a random delay
between 3 seconds and 15 minutes, rescheduling after each reminder and after device restart. Android
may defer alarms while the device is idle, and the user must allow MONOLABS notifications for banners
to appear.

## Build

Open the project in Android Studio and build the `app` debug variant, or download the debug APK
from the GitHub Actions artifact. The app targets Android 16 (API 36) and requires Android 10
(API 29) or later.

## License

The app and its adapted local VPN forwarding engine are licensed under GPL-3.0. See `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
