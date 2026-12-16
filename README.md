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

The menu includes a provider-selectable speed test: Cloudflare uses cache-busted transfers through
`speed.cloudflare.com`; M-Lab uses the nearest server returned by its Locate API and the NDT7 secure
WebSocket download/upload protocol; LibreSpeed discovers its public backend list, selects the fastest
responding server, measures ping/jitter with `empty.php`, downloads `garbage.php?ckSize=10`, and
uploads a 10 MiB payload to `empty.php`. Cloudflare retains the original circular live-Mbps gauge;
M-Lab and LibreSpeed use separate progress and metric-card layouts. The first M-Lab run asks the user
to acknowledge M-Lab's data policy before sending a test. Tests work independently of the VPN mode on
Wi-Fi or mobile data. SIM/carrier and signal-strength details use Android's phone/location data when available,
with TelephonyManager and Wi-Fi RSSI fallbacks when the primary cell-info list is empty. Android
does not expose a reliable cell-tower distance to this app, and Android controls its VPN status
indicator and required foreground notification.

The `Global Locations` page makes lightweight TCP latency checks to 38 public AWS regional S3
endpoints and 42 public Ookla/Leaseweb test servers: Makati, Philippines, plus locations across
the Americas, Europe, Asia, Africa, and Oceania. It resolves and displays each
tested IP at runtime and shows measured latency with blue (strongest), green, and red tiers. The
dashboard also probes the real Cloudflare Edge endpoint with a custom MONOLABS `M` badge (instead
of a cloud logo) and the explicit Cloudflare target
`103.21.244.0` labeled `America/Los_Angeles (PST)`, accepting only addresses in the supplied
Cloudflare ranges. A scan
runs only when the user taps the lightning button; scans do not overlap, and the last successful IP
is retained when a later probe temporarily fails. Choosing a row highlights a test target and labels
the active VPN notification with that location; it does not route traffic through the test endpoint
or boost cellular signal. These are public test endpoints, not MONOLABS VPN servers. The probes bind
to a non-VPN underlying network. The dashboard also includes every ISO country/territory flag, plus
the EU and UN flags. A directory-only row without a verified test endpoint is explicitly marked
`NO VERIFIED PING SERVER`, is not selectable, and does not show a fabricated latency.
See
[AWS's regional S3 endpoint list](https://docs.aws.amazon.com/general/latest/gr/s3.html) and
[Ookla's server directory](https://bench.laset.com/servers.html).

Opening the What's New notification first shows a branded update card with EXIT and CONTINUE
actions. CONTINUE opens the latency dashboard, which includes Excellent Performance, Slow Latency
(slow server response, separate from the speed limiter), and Ultra Speed Latency using
`one.one.one.one`.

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

While MONOLABS VPN is active, the menu's VPN DNS picker defaults to AdGuard DNS
(`94.140.14.14`, `94.140.15.15`) for ad/tracker-domain filtering. Google Public DNS
(`8.8.8.8`, `8.8.4.4`), Cloudflare (`1.1.1.1`, `1.0.0.1`), and Quad9
(`9.9.9.9`, `149.112.112.112`) are optional alternatives; choosing one resolver profile replaces
the other rather than mixing providers. Mullvad DNS is also available as a privacy-focused resolver.
Google, Cloudflare, Quad9, and Mullvad do not provide general ad
blocking. AdGuard can filter many app ad domains, but DNS filtering cannot reliably block YouTube
ads or ads served from the same domains as app content. Apps that use their own encrypted DNS
(DoH/DoT) may bypass filtering. Resolver selection affects domain lookups, not raw connection
throughput or mobile radio signal, and does not bypass carrier billing or data-plan limits. See the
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
to appear. The What's New page is intentionally omitted from the menu; tapping its reminder
notification opens the page.

## Build

Open the project in Android Studio and build the `app` debug variant, or download the debug APK
from the GitHub Actions artifact. The app targets Android 16 (API 36) and requires Android 10
(API 29) or later.

## License

The app and its adapted local VPN forwarding engine are licensed under GPL-3.0. See `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
