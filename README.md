# MONOLABS

MONOLABS is an Android global network speed limiter. It routes all other installed apps
(automatically included by default; Android excludes the VPN app itself) through an on-device
`VpnService` forwarding engine, applies download/upload bandwidth buckets globally, and reports
smoothed live traffic rates in the ongoing VPN notification. The current
forwarding kernel supports IPv4 only; IPv6 traffic is routed into the VPN and blocked to prevent it
from bypassing the configured limits.

Download and upload limits (including their Mb/s or Kb/s units) can be changed while the VPN is
running. MONOLABS hot-applies the new rule without rebuilding the VPN tunnel. The top menu contains navigation to usage, speed testing, connection logs, and app updates. IP
Locations is available in the bottom navigation, while the adjacent 3D-style VIP button opens the
public-server access panel. These usage reports show traffic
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

The server page now puts the selectable VPN DNS profiles first, then shows only the three verified
Cloudflare latency targets. It resolves and displays each tested IP at runtime and shows measured
latency with blue (strongest), green, and red tiers. The dashboard also probes the real Cloudflare
Edge endpoint with a custom MONOLABS `M` badge (instead of a cloud logo) and the explicit Cloudflare target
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

The bottom navigation includes a 3D-styled Settings page. Background Theme offers Default, Basic,
and Classic 3D choices with one green radio selection and SAVE. DNS Provider offers connected
VPN resolver profiles including Cloudflare, Google, Quad9, AdGuard, OpenDNS, DNS.SB, Yandex DNS,
Control D, dns0.eu, DNS.Watch Germany, NextDNS, and AdGuard Family; selecting and confirming a
profile applies it to the VPN without changing the app package. Clear App Data removes MONOLABS
preferences and public-server access but does not uninstall the app. Update App downloads the
latest signed APK with visible progress and opens Android's installer confirmation.

All verified latency-test locations are available without ads or locks. The dashboard shows one flat
location list and a Waiting-for-test state when no measurement is available. Verified endpoint rows
show their measured latency in milliseconds and signal bars derived from that latency. These are TCP
latency indicators, not download-throughput readings or a faster VPN route. Location rows stay in
stable catalog order when measurements refresh; a failed refresh keeps the last successful latency
and marks it as `LAST SUCCESSFUL PING`. Selecting a verified location highlights
the test target and labels the active VPN notification; selection does not automatically advance to
another location or route traffic through the endpoint. These are latency-test targets, not VPN exit
servers.

### Public Server access

The VIP button beside MENU opens an English 3D-style **PUBLIC SERVER / HIGH-SPEED / FREE ACCESS**
panel with ten verified public test locations. The panel intentionally does not show live latency;
latency and the resolved IP are measured only after activation in IP Locations. `GET FREE` rotates
to a different catalog location on each activation, selects it in IP Locations, and displays the
active public-access card above the circular Start button when the user returns Home.

Each free activation lasts 30 days and expires at 11:29 PM local time on the expiry date. When the
pass expires, its public location is removed from the available IP Location rows and the saved
access state is cleared. These are public latency-test endpoints, not paid VPN exit servers, and
selection does not claim to change the user's public IP or cellular signal.

On app launch, MONOLABS shows a dark branded onboarding screen with the cyan-lit anime mascot,
animated MONOLABS title and three blue loading dots. The mascot points toward a styled feature
card describing the free server trial, faster servers, and no payment. Tapping `CONTINUE` opens
the home screen; the intro does not leave the launch screen automatically.

While MONOLABS VPN is active, the hidden global resolver set uses Cloudflare (`1.1.1.1`,
`1.0.0.1`), Google Public DNS (`8.8.8.8`, `8.8.4.4`), and Quad9 (`9.9.9.9`,
`149.112.112.112`). These addresses are not shown as selectable rows in IP Location. The bundled
public DNS IP/country directory is sourced from [public-dns.info](https://public-dns.info/), while
latency endpoint IPs are resolved at runtime over the non-VPN network. Apps using their own
encrypted DNS (DoH/DoT) may bypass this resolver set. Resolver choice affects domain lookups, not
raw connection throughput or mobile radio signal, and does not bypass carrier billing or data-plan
limits.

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
