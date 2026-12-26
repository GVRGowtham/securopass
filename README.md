# SecuroPass

**Offline-first, fingerprint-protected Android password manager with opaque AES-256-GCM backup to your own Google Drive (`appDataFolder`).**

> Zero proprietary servers. Zero master passwords to remember. Zero telemetry. Licensed under **GNU GPL-3.0**.

---

## Core Security & Privacy Architecture

1. **Offline-First Local Vault (Room + AES-256-GCM)**
   - Every credential's sensitive payload (`username`, `password`, `url`, `notes`) is individually encrypted on-device with **AES-256-GCM** using a random **256-bit Data Encryption Key (DEK)** bound to the entry ID via AAD.
   - Browsing your entry list requires no unlock so you can quickly find accounts; revealing, copying, editing, adding, or autofilling passwords requires fingerprint verification.

2. **Hardware-Backed Fingerprint Gate + 5-Minute Multi-Login Session**
   - The 256-bit DEK is sealed locally inside **Android Keystore** with `AUTH_BIOMETRIC_STRONG` (`0`-second validity window) via `BiometricPrompt.CryptoObject`.
   - After unlocking your first password, SecuroPass holds a volatile in-memory session for **5 minutes** (configurable: *Every time*, *1 min*, *5 min*, *15 min*) so multi-login workflows don't nag you repeatedly.
   - The key is immediately wiped from memory when the timer expires, when you tap **Lock**, or automatically whenever your **screen turns off** (`ACTION_SCREEN_OFF`).
   - Screenshots and Android Recents previews are blocked (`FLAG_SECURE`), and copied passwords are marked `EXTRA_IS_SENSITIVE` (Android 13+) and auto-cleared from the clipboard after 30 seconds.

3. **Zero-Master-Password E2EE Key Recovery + Two Built-In Guardrails**
   - The 256-bit DEK is backed up via **Android Block Store** (`shouldBackupToCloud = true`), which Google Play Services encrypts end-to-end under your **device screen lock (PIN/pattern/password)**.
   - **Guardrail #1 — Live Cloud Key Status:** Settings continuously checks `isEndToEndEncryptionAvailable()` and alerts you if Screen Lock or Android Backup is disabled.
   - **Guardrail #2 — Emergency Transfer Key QR:** Settings includes a biometric-gated **Show / Scan Transfer Key QR** (`securopass://key/v1/<base64url>#<sha256-check8>`) so you can manually transfer your key between devices even without Android OS cloud restore.

4. **Opaque, Unformatted Google Drive `appDataFolder` Backup**
   - Every save, edit, or delete serializes the full vault (including tombstones for conflict-free Last-Write-Wins merges), pads the plaintext to **4 KiB block buckets** (hiding entry count), encrypts it with **AES-256-GCM**, and enqueues a `WorkManager` upload to your own Google Drive hidden **`appDataFolder`** (`securopass_vault.bin`).
   - Requests **only** the narrow `https://www.googleapis.com/auth/drive.appdata` scope—SecuroPass can never read or see your regular Google Drive files.
   - Works completely offline and uploads automatically the moment network connectivity returns.

5. **Native Android `AutofillService` (v1)**
   - Matches native Android app package names and mobile browser web domains (Chrome, Firefox, Brave, Edge, etc.).
   - Supports Android 11+ **Inline Keyboard Suggestions**, API 28–29 dropdowns, biometric-gated unlock trampoline (`AutofillAuthActivity`), and **Save-on-submit**.

---

## Building & Configuring Google Drive OAuth

### 1. Build locally
```bash
./gradlew testDebugUnitTest assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

### 2. Enable Google Drive `appDataFolder` Backup (for your own signing key)
Because SecuroPass has no central server, anyone building from source connects their own Google Cloud OAuth Android client ID:

1. In [Google Cloud Console](https://console.cloud.google.com/), create or select a project and enable the **Google Drive API**.
2. Configure the **OAuth consent screen** (External / Testing) and add the non-restricted scope:
   - `https://www.googleapis.com/auth/drive.appdata`
3. Under **Credentials → Create Credentials → OAuth client ID → Android**:
   - **Package name:** `io.github.gvrgowtham.securopass`
   - **SHA-1 certificate fingerprint:** output of:
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
     ```
4. Install the APK on a device with Google Play Services and tap **Settings → Connect Google Drive (appDataFolder)**.

---

## Project Layout

```text
app/src/main/java/io/github/gvrgowtham/securopass/
├── security/      # AES-256-GCM, OpaqueVaultCodec (4 KiB padding), KeystoreBiometricKeyManager,
│                  # UnlockSessionManager (5-min countdown), TransferKeyQrCodec, PasswordGenerator
├── data/
│   ├── local/     # Room DB (VaultEntryEntity, DAO), DataStore preferences
│   ├── model/     # Domain & backup snapshot models
│   └── sync/      # BlockStoreKeyBackup, DriveAuthManager, DriveAppDataClient, VaultSyncWorker, VaultMerger
├── autofill/      # SecuroAutofillService, AutofillAuthActivity, AutofillStructureParser, CredentialMatcher
└── ui/            # Material 3 Compose screens (VaultList, EntryDetail, EntryEditor, Settings, QR Scanner)
```

---

## License

SecuroPass is free software licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE).
