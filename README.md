# MONOLABS

MONOLABS is an Android global network speed limiter. It routes all device IPv4 traffic through an
on-device `VpnService` forwarding engine, applies download/upload bandwidth buckets globally, and
reports live traffic rates in the ongoing VPN notification. The current forwarding kernel supports
IPv4 only; IPv6 traffic is routed into the VPN and blocked to prevent it from bypassing the limits.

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
endpoints and 24 public Ookla/Leaseweb test servers: Makati, Philippines, plus locations across
the Americas, Europe, Asia, Africa, and Oceania. It resolves and displays each
tested IP at runtime and shows measured latency with blue (strongest), green, and red tiers. A new
scan starts after the previous scan completes while the page is open; scans do not
overlap. Choosing a row highlights a test target and labels
the active VPN notification with that location; it does not route traffic through the test endpoint
or boost cellular signal. These are public test endpoints, not MONOLABS VPN servers. The probes bind
to a non-VPN underlying network.
See
[AWS's regional S3 endpoint list](https://docs.aws.amazon.com/general/latest/gr/s3.html) and
[Ookla's server directory](https://bench.laset.com/servers.html).

All 77 listed latency-test locations are available without ads or locks. The dashboard shows one flat
location list and a Waiting-for-test state when no measurement is available. Every location row shows
its measured latency in milliseconds and signal bars derived from that latency. These are TCP latency
indicators, not download-throughput readings or a faster VPN route. Location rows stay in stable
catalog order when measurements refresh, and a small drawn failure mark appears for a probe with no
response; the two-second scan can clear it if the next probe succeeds. Selecting a location highlights
the test target and labels the active VPN notification; selection does not automatically advance to
another location or route traffic through the endpoint. These are latency-test targets, not VPN exit
servers.

On app launch, MONOLABS shows a dark branded onboarding screen with the cyan-lit anime mascot,
animated MONOLABS title and three blue loading dots. The mascot points toward a styled feature
card describing the free server trial, faster servers, and no payment. Tapping `CONTINUE` opens
the home screen; the intro does not leave the launch screen automatically.

While MONOLABS VPN is active, global traffic uses the shared IPv4 public resolver set: Cloudflare
(`1.1.1.1`, `1.0.0.1`), Google (`8.8.8.8`, `8.8.4.4`), and Quad9 (`9.9.9.9`,
`149.112.112.112`). These resolver addresses are intentionally not repeated in each IP Location
row. The IP/location probes resolve their endpoint IPs at runtime over the non-VPN network; the
public DNS directory is documented at [public-dns.info](https://public-dns.info/). Apps using their
own encrypted DNS (DoH/DoT) may bypass the VPN resolver set. DNS choice does not increase mobile
radio signal, guarantee faster data, or bypass carrier billing and data-plan limits.

The Android VPN consent screen is shown before traffic is routed. The notification content title
uses the selected test location; Android still controls its app attribution line and VPN key
indicator, and apps cannot write custom text into the system status bar.

## Build

Open the project in Android Studio and build the `app` debug variant, or download the debug APK
from the GitHub Actions artifact. The app targets Android 16 (API 36) and requires Android 10
(API 29) or later.

## License

The app and its adapted local VPN forwarding engine are licensed under GPL-3.0. See `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
