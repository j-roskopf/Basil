# iOS TestFlight Distribution

Basil's iOS app (`com.joetr.basil`, Apple Developer Team `LVCF4PVSY3`) is configured for automated TestFlight uploads from GitHub Actions (`release.yml`) as well as local uploads from Xcode or `./scripts/upload-ios-testflight.sh`.

## What's already configured in the repo

- `iosApp/iosApp/Info.plist`:
  - `ITSAppUsesNonExemptEncryption = false` (avoids "Missing Compliance" stalls on every TestFlight build)
  - `NSCameraUsageDescription` and `NSPhotoLibraryUsageDescription`
  - `CFBundleDisplayName = Basil`
  - Universal iPhone + iPad `UISupportedInterfaceOrientations` (satisfies App Store Connect iPad multitasking validation)
  - Uses `$(PRODUCT_BUNDLE_IDENTIFIER)`, `$(MARKETING_VERSION)`, and `$(CURRENT_PROJECT_VERSION)` build settings
- `iosApp/iosApp/PrivacyInfo.xcprivacy`:
  - Declares Required Reason APIs used by the app and Kotlin/Compose runtime (`UserDefaults`, `FileTimestamp`, `SystemBootTime`)
- `.github/workflows/release.yml` (`ios` job):
  - Injects Firebase and Google OAuth config into the Kotlin framework build
  - Normalizes `CFBundleShortVersionString` (strips leading zeros from `YYYY.MMDD.HHMM` date segments) and uses `basil.versionCode` for `CFBundleVersion`
  - Signs for `app-store-connect`, includes dSYMs (`uploadSymbols = true`), and uploads directly to TestFlight

---

## One-time setup on your end

### 1. Register the App ID & create the app in App Store Connect

1. **Apple Developer Portal** → [Certificates, Identifiers & Profiles → Identifiers](https://developer.apple.com/account/resources/identifiers/list):
   - Ensure an **Explicit App ID** exists for `com.joetr.basil`.
2. **App Store Connect** → [Apps](https://appstoreconnect.apple.com/apps) → **+** → **New App**:
   - **Platforms**: iOS
   - **Name**: `Basil` (or another available App Store name if `Basil` is taken)
   - **Primary Language**: English (U.S.)
   - **Bundle ID**: `com.joetr.basil`
   - **SKU**: e.g. `com.joetr.basil`

### 2. Create an App Store Connect API Key

1. Go to **App Store Connect** → **Users and Access** → **Integrations** → **App Store Connect API** → **Team Keys** → **+**.
2. Name it e.g. `Basil GitHub Actions`.
3. Choose role:
   - **Admin** (recommended — allows **Cloud Managed Signing**, so you never have to export or renew `.p12` certificates or `.mobileprovision` profiles in GitHub Secrets).
   - Or **App Manager** (if you prefer manual signing with your own `.p12` + `.mobileprovision` secrets below).
4. Download the `.p8` file (`AuthKey_XXXXXXXXXX.p8` — Apple only lets you download it once).
5. Note the **Issuer ID** (top of the page) and the **Key ID**.

### 3. Add GitHub Repository Secrets

Go to **GitHub repo → Settings → Secrets and variables → Actions**.

#### Required for TestFlight upload (and sufficient on its own with an Admin key)

| Secret | Value |
|--------|-------|
| `APP_STORE_CONNECT_API_KEY_BASE64` | Base64 of your `.p8` file: `base64 -i AuthKey_XXXXXXXXXX.p8 \| pbcopy` |
| `APP_STORE_CONNECT_API_KEY_ID` | Key ID (e.g. `ABC123DEF4`) |
| `APP_STORE_CONNECT_API_ISSUER_ID` | Issuer ID UUID from App Store Connect |

Optional (only needed if you switch Apple Developer teams away from `LVCF4PVSY3`):

| Secret | Value |
|--------|-------|
| `APPLE_TEAM_ID` | 10-character Apple Developer Team ID (defaults to `LVCF4PVSY3`) |

#### Optional: Manual distribution signing (for an App Manager key or signed IPA in GitHub Releases)

If you prefer manual signing instead of Cloud Managed Signing, also add:

| Secret | Value |
|--------|-------|
| `IOS_CERTIFICATE_BASE64` | Base64 of an **Apple Distribution** `.p12` exported from Keychain Access |
| `IOS_CERTIFICATE_PASSWORD` | Password set when exporting the `.p12` |
| `IOS_PROVISIONING_PROFILE_BASE64` | Base64 of an **App Store Connect** (Distribution) `.mobileprovision` for `com.joetr.basil` |

Manual signing secrets take precedence over cloud signing when present. If you previously configured these secrets for development or Ad Hoc builds (an Apple Development certificate or a profile with `get-task-allow` / provisioned devices), remove them or replace them with the distribution values above. When the App Store Connect API key is also configured, the release workflow will warn and fall back to Cloud Managed Signing for TestFlight instead of failing; Cloud Managed Signing requires an Admin API key.

#### Verify existing Firebase/Google iOS secrets

Make sure these secrets are also set in GitHub Actions so login/sync work in TestFlight builds:

- `GOOGLE_SERVICE_INFO_PLIST_BASE64` (base64 of `iosApp/iosApp/GoogleService-Info.plist`) or `BASIL_GOOGLE_IOS_CLIENT_ID`
- `FIREBASE_WEB_API_KEY`, `FIREBASE_PROJECT_ID`, `FIREBASE_AUTH_DOMAIN`, `FIREBASE_STORAGE_BUCKET`, `FIREBASE_FUNCTIONS_REGION`

### 4. Set up TestFlight testers in App Store Connect

1. Open **App Store Connect → Basil → TestFlight**.
2. Create an **Internal Testing** group (up to 100 App Store Connect team members; builds become available immediately after processing with no Apple review).
3. *(Optional)* Create an **External Testing** group (up to 10,000 testers via email or public link; the first build of each version goes through Beta App Review, and you'll fill out **Test Information** + beta app description/contact email).
4. Once your first build finishes processing (~5–15 minutes after upload), enable automatic distribution to your internal group so every future release goes straight to testers' TestFlight app.

---

## Uploading locally from your Mac (optional)

You can upload directly from Xcode (**Product → Archive → Distribute App → TestFlight & App Store**) or via the CLI script:

```bash
./scripts/upload-ios-testflight.sh
```

To export a signed IPA locally without uploading:

```bash
./scripts/upload-ios-testflight.sh --export-only
```

Make sure each TestFlight upload has a higher build number (`basil.versionCode` in `gradle.properties`, or pass `--build N`).
