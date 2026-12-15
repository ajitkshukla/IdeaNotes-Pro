# IdeaNotes Pro — Android Tablet Note-Taking App

Built specifically for the **Lenovo Idea Tab Pro Gen 2** (13-inch 3.5K 16:10 display, Android 16, Lenovo Tab Pen Plus).

## Included Features
1. **Keyboard Input**: Full-featured note title & body editor with local Room database persistence and search.
2. **Handwriting Input**: Low-latency Compose ink canvas with pressure sensitivity, pen/highlighter colors, undo/clear, ruled paper lines, and **Stylus-Only Palm Rejection** for the Lenovo Tab Pen Plus.
3. **Handwriting to Text**: On-device offline recognition via **Google ML Kit Digital Ink Recognition** (`en-US` model auto-downloads on first use).
4. **Images, Videos, Links & Audio**: Attach photos/videos via Android Photo Picker, attach or record `.m4a` voice memos directly in the app, and save clickable web links.
5. **Speech to Text**: One-tap voice dictation via Android `RecognizerIntent` that appends directly into the active note.
6. **Google Drive Backup & Restore**: Uploads and restores `IdeaNotesPro_Backup.json` (notes, serialized ink strokes, and attachment metadata) using Google Drive REST API v3 (`drive.file` scope).
7. **AI Assistant**: Collapsible right-hand panel powered by **Gemini 2.5 Flash** with one-tap Summarize, Fix OCR / Polish, Action Items, Expand, and custom Q&A over the active note.

## Setup & Installation on Your Lenovo Idea Tab Pro Gen 2

### 1. Open in Android Studio
1. Unzip `IdeaNotesPro_Android.zip` on your Mac or Windows machine.
2. Open the `IdeaNotesPro` folder in **Android Studio** (Ladybug / Meerkat or newer) and let Gradle sync.

### 2. Add Your Gemini API Key (for the AI Assistant)
1. Get a free API key from [Google AI Studio](https://aistudio.google.com/apikey).
2. Open `local.properties` in the project root and add:
   ```properties
   GEMINI_API_KEY=your_actual_gemini_api_key_here
   ```

### 3. Configure Google Drive Backup (OAuth Client ID)
Because Google Drive API requires a verified Android OAuth client for your debug/release signing key:
1. Open [Google Cloud Console](https://console.cloud.google.com/), create a project, and enable the **Google Drive API**.
2. Configure the **OAuth consent screen** (External, add your Google account as a Test User, and add scope `https://www.googleapis.com/auth/drive.file`).
3. Create an **OAuth 2.0 Client ID → Android** with:
   - Package name: `com.ideanotes.pro`
   - SHA-1 fingerprint: run `./gradlew signingReport` in Android Studio Terminal and copy the `debug` SHA-1.

### 4. Install onto Your Lenovo Idea Tab Pro Gen 2
1. On your tablet, go to **Settings → About tablet** and tap **Build number** 7 times to enable Developer Options.
2. Go to **Settings → System → Developer options** and enable **USB debugging**.
3. Connect the tablet via USB-C, select it in Android Studio's device dropdown, and click **Run** (or build a debug APK via **Build → Build Bundle(s) / APK(s) → Build APK(s)** and sideload it).
