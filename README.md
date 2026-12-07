# IndiaPost MIS Daily

An open-source Android application (Kotlin + Jetpack Compose + WorkManager + Room) and automated daily extraction pipeline that extracts, caches, and updates India Post operational data every day at **09:00 AM IST** (`Asia/Kolkata`) without manual intervention.

## Reference Sources Integrated

1. **India Post CEPT MIS Portal** (`https://mis.cept.gov.in/Default.aspx` & `/CBS/...`)
   - Automated ASP.NET WebForms (`__VIEWSTATE` / `__EVENTVALIDATION`) extractor for all 20 CBS reports including Product Wise A/C Report (`CBSTrans3.aspx`), Transaction Summary (`CBSReports.aspx`), DBT (`CBSTrans1.aspx`), APY/PMSBY/PMJJY (`CBSTrans10.aspx`), e-KYC (`CBSTrans21.aspx`), and more.
   - Configurable across all 23 Postal Circles (defaults to **Andhra Pradesh Circle**) with dynamic Region breakdown and `ACO` / `ACC` / `NET` modes.
2. **India Post TD Incentive Bill Generator** (`https://script.google.com/macros/s/AKfycbyO9-CFCTrbzVA9XP_K3nUNO8YVUFUpZ0bSl6_Kmh650a0TYXHRb4VbCsogJdNNKeQm/exec`)
   - Automated live WebView/Playwright snapshot extraction for Top B.Os & status, plus an offline Kotlin **BPM TD Incentive Calculator** (`TD1 0.5%`, `TD2 1.0%`, `TD3 1.0%`, `TD5 2.0%`).
3. **India Post BO-Wise PLI / RPLI Premium Viewer** (`https://script.google.com/macros/s/AKfycbxE-_Amx7604E-BVtka0tn-ApiwYUNsE0rUsbFKcwJky7XomPVoH8zrtNSpQ8UxzvkD4Q/exec`)
   - Automated live WebView/Playwright snapshot extraction for Due Policies alerts, Top B.Os, Sub-Office directory, and embedded full portal viewer.

## Architecture

- **On-Device Daily Automation (`WorkManager`)**:
  - `SyncScheduler` schedules a 24-hour `PeriodicWorkRequest` aligned to **09:00 AM IST** (`Asia/Kolkata`), resilient across reboots (`BootRescheduleReceiver`).
  - `DailySyncWorker` extracts live CEPT MIS tables (`CeptMisScraper` via OkHttp + Jsoup), fetches the latest GitHub daily JSON bundle (`GitHubFeedClient`), persists everything to **Room SQLite** (`AppDatabase`), and records every run in `sync_logs`.
- **GitHub Actions Templates (`docs/workflows/`)**:
  - Ready-to-enable CI (`android-ci.yml`) and daily 09:00 AM IST Playwright/Python extractor (`daily-extract.yml`) workflows. Copy them to `.github/workflows/` once your GitHub token has the `workflow` scope (`gh auth refresh -s workflow`).

## Project Setup & Build

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

## License

MIT License — see [LICENSE](LICENSE).
