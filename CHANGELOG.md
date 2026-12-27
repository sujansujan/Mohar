# Changelog

All notable changes to **Mohar (मोहर)** are documented in this file.

## [1.0.2] - 2026-12-27

Smooth, snappy native motion polish across navigation, settings, and interactive controls.

### Improved
- **Zappy Screen & Settings Transitions (`MoharMotion`):**
  - Replaced Compose Navigation's slow 700ms default crossfade with crisp ~180–210ms exponential-deceleration transitions (`push`/`pop` horizontal parallax glide for Settings & sub-screens, instant 130ms fade+scale for bottom tabs, and crisp vertical sheet rise for Add/Edit Entry and Bill Scanner).
  - Eliminated the `Scaffold` padding/inset layout jump when navigating into or back from Settings sub-screens; bottom bar and FAB now animate smoothly out and back in without shifting screen coordinates.
- **Tactile Micro-Interactions Everywhere:**
  - Pure GPU micro-scale press feedback (`tactilePressScale`) on Settings rows, clickable ledger cards, and numeric keypad keys.
  - Spring-rotated `+` FAB icon, smooth 175ms expand/collapse on Home Search and Review Inbox (with animated chevron), smooth animated budget progress bars, and animated ledger item placement when filtering by account or search query.

## [1.0.1] - 2026-12-27

A tactile and daily-usability polish release built for faster Nepali transaction entry and ledger triage.

### Added
- **Nepali Auto-Categorizer (Romanized Nepali + Devanagari + Local Brands)**
  - Automatically suggests categories across SMS/notification capture, bank statement imports, and manual entry using everyday Nepali vocabulary (e.g. *khaja, chiya, tarkari, chamal, kotha bhada, batti, bijuli, ausadhi, pathao, kapada, talab, firta*, plus Devanagari equivalents like *खाजा, तरकारी, कोठाभाडा, बिजुली, औषधि, तलब*).
  - Word-boundary-safe matching prevents false positives (e.g., *hotel* won't match *tel*, *coffee* won't match *fee*, *charger* won't match *charge*).
- **Tactile Haptic Feedback Everywhere**
  - Crisp native haptic feedback (`MoharHaptics`) across bottom navigation tabs, FABs, custom numeric keypad, filter/category chips, switches, cards, buttons, and save/approve/delete actions.
- **1-Tap Inline Category Chips in Review Inbox**
  - Pick or change a pending transaction's category right inside the Home Review Inbox card without opening the full edit screen.
- **Ledger Search & Account Filtering**
  - Collapsible search bar on Home to filter by merchant, remark, category, or account name.
  - Horizontal account filter pills on Home, plus tapping any account card in the Accounts tab jumps straight to that account's filtered ledger.

### Fixed
- Added dedicated Edit icon on Account cards so tapping the card opens its filtered ledger cleanly.
- Increased bottom scroll clearance on the Accounts screen so the floating action button never overlaps the Sapati section.

## [1.0.0] - 2026-12-26

Initial public release of Mohar — a completely offline, privacy-first personal ledger and budgeting app for Nepal.

### Added
- **Nepali Calendar & Currency**
  - Offline Bikram Sambat (BS 2070–2095) ↔ Gregorian (AD) converter in Nepal Standard Time (`Asia/Kathmandu`) with $O(1)$ precomputed prefix tables.
  - South Asian Lakh/Crore NPR formatting (`Rs. 1,25,000.00`) with tabular numerals (`tnum`).
- **Lokta Light & Patan Dark Themes**
  - Handmade Lokta paper light theme and carved Sal-wood & Patan brass dark theme.
  - Native Canvas Palpali *Dhaka* weave accent, *Bahi-Khata* hero ledger card, and adaptive octagonal Mohar coin launcher icon.
- **Automatic SMS & Notification Capture**
  - On-device parser registry for eSewa, Khalti, Fonepay, ConnectIPS/NCHL, NepalPay, and 12 major Nepali commercial banks plus a generic fallback and custom regex rules via the **Parser Test Bench**.
  - Human remarks extraction from Nepali bank SMS formats displayed directly on ledger rows and review cards.
  - Smart 3-minute SMS + notification deduplication and 5-minute inter-account transfer pairing that automatically splits ConnectIPS/Fonepay transfer charges into `Bank/Wallet Fees`.
  - Flexible inbox importer supporting **Start of Month** or **Start of Year** in either BS or AD.
  - Live `Avail Bal` drift detection and background capture health checks (including Xiaomi/HyperOS battery & Autostart shortcuts).
- **Fast Bank Statement Importer (PDF & CSV)**
  - Pure-Kotlin FlateDecode PDF text & 2D coordinate extractor for digital bank statements (with automatic `PdfRenderer` + ML Kit 2D OCR fallback for scanned PDFs).
  - Statement Watch Folder (SAF), automatic Opening/Closing Balance verification, and transfer+fee-aware deduplication so only missed SMS transactions are imported.
- **On-Device Receipt Scanner**
  - CameraX capture, gallery import, and Android **Share → Mohar** intent handling with ML Kit OCR tailored for Nepali VAT/PAN bills and digital payment screenshots.
- **Accounts, Budgets, Sapati & Backups**
  - Cash, eSewa, Khalti, and customizable Bank Accounts with per-account 1-tap reconciliation.
  - BS/AD-aligned monthly overall and per-category budgets with a native Canvas donut chart and 80%/100% local alerts.
  - Dedicated **Sapati (Udharo)** tracker for money lent and borrowed with partial/full repayments.
  - Local `WorkManager` recurring bill reminders and optional weekly check-in nudges.
  - Home Screen Quick-Log Widget (`+ Cash`, `Scan Bill`, `+ Digital`) and Quick Settings **Log Cash** tile.
  - Persistent SAF folder sync with RFC 4180 UTF-8 (with BOM) CSV and companion JSONL export/import.
- **Performance & Privacy**
  - Zero `INTERNET` and `ACCESS_NETWORK_STATE` permissions enforced at manifest merge time.
  - SQLite-pushed account balance aggregation, composite Room indices, active-month Flow loading on `Dispatchers.Default`, and lightweight custom vector icons.
