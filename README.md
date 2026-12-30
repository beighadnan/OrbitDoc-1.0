# OrbitScan 🚀📄

<p align="center">
  <img src="public/assets/aistudio/1798538978190_ec1a1723.png" width="120" alt="OrbitScan Logo">
</p>

<p align="center">
  <b>Professional Android Document Scanner, Sharpen Handler, Exact MB/KB Compressor, Multi-Page PDF Studio, ID/Passport Photo Studio, AES-256 Vault, Offline ML Kit OCR, and Custom Gemini AI Assistant.</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android" alt="Platform">
  <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=flat-square&logo=kotlin" alt="Language">
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20(M3)-4285F4?style=flat-square&logo=jetpackcompose" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/License-Apache%202.0-blue.svg?style=flat-square" alt="License">
</p>

---

## 🌟 Key Features

1. **Intelligent Document Scanner & Camera Studio**
   - 9 specialized camera modes: *Docs, ID Card, ID Photo, To Text (OCR), To Word, To Excel, PPT, Book, and Question*.
   - Auto-sharpening for blurry captures with local Unsharp Mask algorithms.

2. **Pro Suite & 300 DPI Security Vault**
   - Exam & KYC portal strict 300 DPI presets.
   - Wet-ink signature extractor & background removal.
   - 1:1 ISO ID-1 A4 print sheet generator.
   - AES-256 encrypted PIN vault for sensitive personal records.

3. **Exact MB ↔ KB Compressor & Media Studio**
   - Precise target file size compression (e.g. exact 20KB, 50KB, 100KB, 1MB targets).
   - Side-by-side & interactive split-slider comparison view (Before vs After).
   - Companion FastAPI backend service supporting real FFmpeg video compression and Ghostscript PDF optimization with Light, Balanced, and Strong presets.

4. **Multi-Page PDF & Office Studio**
   - Combine multiple photos into a custom A4 or US Letter PDF with page reordering and deletion.
   - Export structured data into real Microsoft Office formats (`.docx`, `.xlsx`, `.pptx`) and PDF slide decks.

5. **Custom Gemini AI Assistant**
   - Bring your own Gemini API key (from Google AI Studio) to power an intelligent assistant that chats, answers questions about your scans, and summarizes text.

6. **"Buy me a coffee" Startup Support Ad**
   - Startup support overlay featuring a PayPal QR code and a clean **Skip Ad** button.

---

## 📸 Screenshots & UI Previews

| App Logo & Branding | Scanner Interface | Support QR Overlay |
| :---: | :---: | :---: |
| <img src="public/assets/aistudio/1798538978190_ec1a1723.png" width="200" alt="Logo"> | <img src="public/assets/aistudio/IMG-20261229-WA0006_bf49374a.jpg" width="200" alt="Scanner"> | <img src="public/assets/aistudio/Screenshot_2026-12-29-22-21-26-972_com.paypal.android.p2pmobile_9e366151.jpg" width="200" alt="Support QR"> |

| Pro Document Editor | Multi-Page PDF Maker | Document Details |
| :---: | :---: | :---: |
| <img src="public/assets/aistudio/IMG-20261229-WA0007_2de73f00.jpg" width="200" alt="Editor"> | <img src="public/assets/aistudio/Screenshot_2026-12-29-21-47-57-810_com.intsig.camscanner_7b54b94c.jpg" width="200" alt="PDF Maker"> | <img src="public/assets/aistudio/IMG-20261229-WA0005_6fe36469.jpg" width="200" alt="Details"> |

---

## 🛠️ Architecture & Tech Stack

- **UI Framework**: Jetpack Compose with Material Design 3 (M3) and dynamic color styling.
- **Architecture**: MVVM (Model-View-ViewModel) with Kotlin Coroutines and StateFlow.
- **Local Storage**: Room Database & DataStore Preferences for zero-loss offline document persistence.
- **OCR Engine**: Google ML Kit Text Recognition.
- **Backend Service**: FastAPI (Python 3.12) with FFmpeg and Ghostscript for robust video and PDF compression.

---

## 🚀 Getting Started

1. Clone the repository.
2. Open the project in **Android Studio** (Koala / Ladybug or newer).
3. Ensure `ANDROID_SDK_ROOT` is configured.
4. Build and run on an Android Emulator or physical device (API 24 to 37+).

---

## 📄 License

Licensed under the **Apache License 2.0**. See [LICENSE](LICENSE) for details.
