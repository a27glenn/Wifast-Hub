# WiFast Repair Hub — Windows Desktop Application

Cross-platform Windows desktop companion for **WiFast Repair Hub**. Customers can sign in with the **exact same Google account** on either **Android** or **Windows** using the exact same sign-in and role-selection process, with live-synced repair requests, quotations, customer invoices, marketplace orders, technician arrival alerts, affiliate links/commissions, and help FAQs.

## How Cross-Platform Sync Works
- **Firebase Project:** `gen-lang-client-0101998663`
- **Firebase Auth:** Google Sign-In (`signInWithCredential` via system browser loopback bridge in Desktop mode, or `signInWithPopup` when opened directly in Microsoft Edge / Chrome)
- **Named Firestore Database:** `ai-studio-android-wifastre-e80bcfbd-4fdf-4d3d-a776-5c66dd291b89`
- **Matching App Logo & Workflow:** Uses the exact WiFast Repair Hub Android icon (`assets/icon.ico` & `renderer/icon.png`), hero illustration, **Sign in with Google → Post-Sign-In Role Picker (Customer / Technician / Manager / Admin)**, and **Create User (Register)** flow.

## Quick Start & Windows Setup
1. Install **Node.js 18+** (includes `npm`) from <https://nodejs.org/>.
2. Double-click **`Setup-WiFast-Windows.bat`** (one-click Windows Setup) to verify Node.js 18+, install Electron dependencies if needed, verify `assets/icon.ico`, preserve existing session storage in `%APPDATA%\WiFastRepairHub`, and create the **`WiFast Repair Hub`** Desktop & Start Menu shortcuts (without auto-relaunching duplicates).
3. Double-click the **`WiFast Repair Hub`** icon on your Desktop to launch, click **Sign in with Google** (or **Create User (Register)**), pick your role (**Customer / Technician / Manager / Admin**), and start using WiFast synced in real time with Android.

## Key Desktop Capabilities
- **My Repairs Progress Visualizer**: Color-coded status badges tracking `Pending`, `In-Transit`, `Repairing`, and `Completed` alongside schedule & delay remarks.
- **Marketplace Promo Banners & Product Details**: Clickable promo banners managed by Managers/Admins plus product detail popups before checkout and Online/Offline courier dispatch badges.
- **Customizable Notification Beeps & Real-Time Alerts**: Web Audio synthesized alerts triggered immediately on unread Firestore notifications, configurable by Managers & Admins.

## Build a Standalone Windows Installer (`.exe`)
Double-click **`Build-Windows-Installer.bat`** (or run `npm run build:win`) to package:
- `dist\WiFast Repair Hub Setup 1.0.0.exe` (NSIS installer with Desktop & Start Menu shortcuts using the WiFast icon)
- `dist\WiFast Repair Hub 1.0.0.exe` (Portable executable)
