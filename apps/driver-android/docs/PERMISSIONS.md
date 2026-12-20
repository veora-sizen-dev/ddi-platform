# Permission inventory mapping (spec §34.3)

Rule: any permission not in this table must not be added without updating
§34.3, the Play Data safety form, and the privacy policy.

| Permission | In manifest | Why | Prompt timing | Fallback if denied |
|---|---|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | ✅ | API + offline sync | Install-time | n/a |
| `POST_NOTIFICATIONS` | ✅ | Assignment offers, alerts | After value is explained, not at first launch | In-app polling; offers visible in Jobs |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | ✅ | Navigation, tracking during active trips | In context at first active trip, after prominent disclosure (§31.7) | Manual status updates (if policy allows) |
| `ACCESS_BACKGROUND_LOCATION` | ❌ deliberately absent | Avoided by foreground-service design (§31.7) | — | Foreground service with persistent notification |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_LOCATION` | ✅ | Active-trip tracking service | At trip start | Tracking disabled with explanation |
| `CAMERA` (+ `uses-feature` not required) | ✅ | Pickup/POD evidence, barcode scan | At first capture | Gallery/photo-picker only if policy allows |
| `USE_BIOMETRIC` | ✅ | Optional app lock (§31.12) | Opt-in | Device credential |
| `RECEIVE_BOOT_COMPLETED` | ❌ deliberately absent | WorkManager reschedules sync without it | — | Periodic + connectivity-triggered sync |
| Broad storage | ❌ deliberately absent | Scoped storage / photo picker only | — | App-private evidence files |

Runtime-permission request flows are **not wired yet** in this scaffold; the
declarations exist so the contract is reviewable. When wiring them, follow
the prompt-timing column exactly and update the Data safety mapping (§34.5)
from the actual SDK/dependency inventory before submission.
