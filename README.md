# Mohar (मोहर)

A privacy-first, completely offline Android expense tracker and personal ledger built for Nepal.

Mohar has **zero `INTERNET` permission** — SMS parsing, notification capture, bill OCR, PDF bank statement parsing, and CSV/JSONL backups all run strictly on your device.

## Highlights

- **Bikram Sambat (BS) & Gregorian (AD) Calendars**
  - Fast offline BS ↔ AD conversion (BS 2070–2095) anchored to Nepal Standard Time (`Asia/Kathmandu`).
  - Toggle between BS and AD across your dashboard, transaction list, budgets, and SMS imports.
  - South Asian Lakh/Crore currency formatting (`Rs. 1,25,000.00`) with tabular numerals.
- **Nepali Craft Design — Lokta Light & Patan Dark**
  - Warm handmade Lokta parchment light theme and carved Sal-wood & Patan brass dark theme.
  - Traditional *Bahi-Khata* hero ledger card with a native Canvas-drawn Palpali *Dhaka* geometric weave strip.
- **Automatic Bank & Wallet Capture**
  - Reads push notifications (`NotificationListenerService`) and optional SMS alerts from eSewa, Khalti, Fonepay, ConnectIPS/NCHL, NepalPay, and 12 major Nepali banks (Global IME, Nabil, NIC Asia, Everest, Standard Chartered, NIMB, Siddhartha, Sanima, Kumari, Prabhu, Himalayan, Laxmi Sunrise) plus a generic fallback and custom regex rules.
  - Extracts human **remarks** from bank SMS (e.g., `MOS/.../food`, `For: ...,rent/`) and displays them directly on your ledger.
  - **Smart Deduplication & Inter-Account Transfer Pairing**: Merges duplicate SMS + push alerts within 3 minutes, pairs transfers between any two of your saved accounts (even when ConnectIPS/Fonepay adds an `Rs. 8`–`Rs. 10` fee), and splits transfer fees automatically into `Bank/Wallet Fees`.
  - **Import Past SMS**: Pull bank/wallet SMS from the start of the current month or year in either BS or AD.
- **Never Miss a Transaction (Even When Banks Skip SMS)**
  - **Fast Digital PDF & CSV Bank Statement Importer**: Extracts rows and opening/closing balances directly from digital bank PDF statements in milliseconds (with on-device ML Kit 2D OCR fallback for scanned PDFs), skipping already-logged SMS entries so only missed transactions are added.
  - **Statement Watch Folder**: Link your Downloads folder via SAF for 1-tap statement imports.
  - **Live `Avail Bal` Drift Detection**: Flags when a bank SMS reports a balance that differs from your ledger.
  - **Per-Account Reconciliation**: Reconcile Cash, Banks, or Wallets in 1 tap.
  - **Home Screen Widget & Quick Settings Tile**: Log physical cash (`+ Cash`, `Log Cash` tile) or scan a bill in seconds.
- **On-Device Bill & Receipt Scanner**
  - CameraX viewfinder, gallery picker, and Android **Share → Mohar** support for VAT/PAN bills and eSewa/Fonepay/bank payment screenshots using on-device ML Kit Text Recognition.
  - Extracts Merchant, BS/AD Date, 9-digit PAN/VAT number, and Grand Total / Net Payable while ignoring Subtotal, 13% VAT, Discount, Tender, and Change.
- **Budgets, Sapati (Udharo) & Recurring Bills**
  - Monthly overall and per-category budgets aligned to BS or AD months with a native Canvas spending breakdown chart and local 80% / 100% alerts.
  - Dedicated **Sapati** ledger for money lent or borrowed (with partial/full repayments) that never distorts Income/Expense totals.
  - Local `WorkManager` reminders for recurring bills (Rent, NEA, Khanepani, ISP, SIP) and optional weekly check-ins.
- **Portable Backups (CSV & JSONL)**
  - Pick a persistent local folder via Android Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`).
  - Exports RFC 4180 **UTF-8 with BOM CSV** (Devanagari opens cleanly in Excel) and companion **JSONL** with debounced auto-sync and duplicate-skipping import.

## Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material 3 (zero WebViews)
- **Architecture**: MVVM + Repository, Kotlin Coroutines & Flow
- **Storage**: Room (SQLite) + DataStore Preferences + Storage Access Framework (SAF)
- **OCR & Camera**: Google ML Kit Text Recognition v2 (bundled offline model) + CameraX
- **Background Jobs**: Android `WorkManager`, `NotificationListenerService`, `TileService`, `AppWidgetProvider`
- **Minimum SDK**: Android 8.0 (API 26) · **Target SDK**: Android 35

## Building from Source

### Prerequisites
- Android SDK (compileSdk 36 / build-tools 35+)
- JDK 17+ (tested on OpenJDK 21 & 25 with Gradle 9.3.1)

### Build & Test
```bash
git clone https://github.com/sujansujan/Mohar.git
cd Mohar

# Run all unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build minified release APK
./gradlew assembleRelease
```

### Optional Release Signing via Environment Variables
To sign a release build with your own keystore without committing secrets:
```bash
export MOHAR_KEYSTORE_FILE=/path/to/release.jks
export MOHAR_KEYSTORE_PASSWORD=your_store_password
export MOHAR_KEY_ALIAS=your_key_alias
export MOHAR_KEY_PASSWORD=your_key_password
./gradlew assembleRelease
```

## Privacy Guarantee

Mohar explicitly removes `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` from its merged `AndroidManifest.xml` using `tools:node="remove"`. No analytics, no telemetry, no cloud sync — your financial ledger never leaves your phone.

## License

Licensed under the [MIT License](LICENSE).
