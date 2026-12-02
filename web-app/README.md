# WiFast Repair Hub — Web App

The standalone browser and installable Progressive Web App (PWA) for **WiFast Repair Hub**, sharing real-time Firestore sync, Firebase Authentication, and full 4-role workflow parity (**Customer**, **Technician**, **Manager**, **Admin**) with the Android and Windows applications.

## Firebase Target
- **Project ID:** `gen-lang-client-0101998663`
- **Firestore Database ID:** `ai-studio-android-wifastre-e80bcfbd-4fdf-4d3d-a776-5c66dd291b89`
- **Primary Admin:** `a27glenn@gmail.com`

## Quick Start (Local)
1. Ensure **Node.js 18+** is installed.
2. Start the local server:
   - **CLI:** `npm start` inside `web-app/`
   - **Windows:** Double-click `Start-WiFast-Web.bat`
   - **macOS / Linux:** Run `./Start-WiFast-Web.sh`
3. Open `http://127.0.0.1:4173` in Chrome, Edge, or any modern browser.
4. Click your browser's **Install** icon (or **Install Web App** inside Alerts / Account & Sync) to install as a standalone desktop/mobile web app.

## Deploy to Firebase Hosting
```bash
firebase deploy --only hosting
```
Both `web-app/firebase.json` and the root `firebase.json` serve `web-app/public` with SPA rewrites so affiliate links (`/product?id=...&ref=...&type=product` and `/?ref=...&type=repair`) work in any browser.

## Run Tests
```bash
npm test
```
