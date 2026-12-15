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

The `Private Fast Connection` page is a latency dashboard only. It makes lightweight TCP port 443
connect checks to public region-specific AWS service endpoints, resolves and displays the tested IP,
and shows a latency-based bar rating. Choosing a row only highlights a test target; it is not a VPN
server selection and does not route traffic. The probes bind to a non-VPN underlying network. See
[AWS's regional S3 endpoint list](https://docs.aws.amazon.com/general/latest/gr/s3.html).

While MONOLABS VPN is active, selected apps use IPv4 DNS endpoints for AdGuard's default
ad/tracker filtering (`94.140.14.14`, `94.140.15.15`) and Control D's Ads & Tracking profile
(`76.76.2.2`, `76.76.10.2`). These shared resolver IPs are shown beneath each dashboard region; they
are not region-specific, and the dashboard's direct latency probes bypass them. The app does not
configure `1.1.1.1` as a MONOLABS VPN resolver. Android may query either provider, so the providers'
separate blocklists are not a guaranteed combined union. These are classic DNS endpoints, separate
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

The Android VPN consent screen is shown before traffic is routed. Android displays its VPN key
indicator automatically; apps cannot write custom text into the system status bar.

## Build

Open the project in Android Studio and build the `app` debug variant, or download the debug APK
from the GitHub Actions artifact. The app targets Android 16 (API 36) and requires Android 10
(API 29) or later.

## License

The app and its adapted local VPN forwarding engine are licensed under GPL-3.0. See `LICENSE` and
`THIRD_PARTY_NOTICES.md`.
