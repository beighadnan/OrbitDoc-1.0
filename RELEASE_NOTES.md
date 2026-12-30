# Release Notes — OrbitScan v1.0.0 (First Official Release)

We are thrilled to announce the initial release of **OrbitScan** — your all-in-one professional document scanner, image/PDF compressor, passport studio, Pro Suite, offline OCR, and Gemini AI assistant companion for Android.

---

## 🚀 What's New in v1.0.0

### 📄 Advanced Document Scanning & Camera Modes
- **9 Specialized Modes**: Capture Documents, ID Cards, ID Photos, Text (OCR), Word (`.docx`), Excel (`.xlsx`), PowerPoint (`.pptx`), Books, and Exam/Quiz Question papers with edge detection and smart alignment guides.
- **Auto-Sharpen & Unsharp Mask**: Automatically detects soft or blurry scans and applies real-time unsharp enhancement.

### 🛠️ Pro Suite & Security Tools
- **Exam & KYC 300 DPI Portal Presets**: Ensure exact pixel density and dimensions for official document uploads.
- **Wet-Ink Signature Extractor**: Isolate and extract signatures with transparent backgrounds from paperwork.
- **1:1 ISO ID-1 A4 Print Sheet Generator**: Easily tile passport and ID photos onto standard 4x6 or A4 sheets.
- **AES-256 PIN Vault**: Secure confidential scans with military-grade local encryption.

### 🗜️ Exact MB ↔ KB Compression & Media Studio
- **Precise Target Compression**: Compress images and scans down to exact byte targets (e.g. 20 KB, 50 KB, 100 KB, 1 MB).
- **Split-Slider Compare Viewer**: Interactive Before vs After visual comparison.
- **FastAPI Compression Backend**: Companion Python service featuring FFmpeg (video compression with CRF & resolution scaling) and Ghostscript (PDF optimization with Light, Balanced, and Strong presets).

### 🤖 Custom Gemini AI Assistant
- **Bring Your Own API Key**: Securely input your personal Gemini API key from Google AI Studio.
- **Intelligent Chat & Document Q&A**: Ask questions, extract insights, and analyze text from your scanned documents on demand.

### ☕ Startup Support Ad & UI Polish
- **"Buy me a coffee" Startup Overlay**: Clean support dialog featuring a PayPal QR code and a prominent **Skip Ad** button.
- **Custom Adaptive Launcher Icon**: Sleek modern icon branding.
- **Tablet & Foldable Optimization**: Centered layout constraints (`widthIn(max = 768.dp)`) ensuring a gorgeous, stretch-free experience on large screens.

---

## ⚙️ System Requirements
- **Android**: API Level 24 (Android 7.0) to API 37+ (Android 15+).
- **Backend API (Optional)**: Python 3.12+ with FastAPI, FFmpeg, and Ghostscript.
- **Dependencies**: Jetpack Compose (M3), Room Database, Kotlin Coroutines, Retrofit, OkHttp, ML Kit OCR.
