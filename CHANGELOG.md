# Changelog

All notable changes to **Mohar (मोहर)** are documented in this file.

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
