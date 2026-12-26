#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

PROJECT="${IOS_PROJECT:-iosApp/iosApp.xcodeproj}"
SCHEME="${IOS_SCHEME:-iosApp}"
TEAM_ID="${APPLE_TEAM_ID:-LVCF4PVSY3}"
BUILD_DIR="${IOS_TESTFLIGHT_BUILD_DIR:-$ROOT_DIR/build/ios-testflight}"
ARCHIVE_PATH="$BUILD_DIR/iosApp.xcarchive"
EXPORT_PATH="$BUILD_DIR/export"
EXPORT_OPTIONS_PLIST="$BUILD_DIR/ExportOptions.plist"
DESTINATION_MODE="upload"

usage() {
  cat <<'EOF'
Archive Basil for iOS and upload to TestFlight (or export an App Store Connect IPA).

Usage:
  ./scripts/upload-ios-testflight.sh [--export-only] [--version X.Y.Z] [--build N]

Options:
  --export-only      Export a signed IPA locally instead of uploading to TestFlight.
  --version X.Y.Z    Override CFBundleShortVersionString (defaults to gradle.properties).
  --build N          Override CFBundleVersion (defaults to gradle.properties).
  -h, --help         Show this help message.

Authentication (optional for local Xcode-signed accounts):
  If you prefer App Store Connect API Key auth instead of your signed-in Xcode account, set:
    APP_STORE_CONNECT_API_KEY_PATH=/path/to/AuthKey_XXXXXXXXXX.p8
    APP_STORE_CONNECT_API_KEY_ID=XXXXXXXXXX
    APP_STORE_CONNECT_API_ISSUER_ID=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx
EOF
}

VERSION_OVERRIDE=""
BUILD_OVERRIDE=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --export-only)
      DESTINATION_MODE="export"
      shift
      ;;
    --version)
      VERSION_OVERRIDE="$2"
      shift 2
      ;;
    --build)
      BUILD_OVERRIDE="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

if ! command -v xcodebuild >/dev/null 2>&1; then
  echo "error: xcodebuild was not found. Install Xcode and select it with xcode-select." >&2
  exit 1
fi

raw_version="${VERSION_OVERRIDE:-$(grep '^basil.versionName=' gradle.properties | cut -d'=' -f2- | tr -d '[:space:]')}"
build_number="${BUILD_OVERRIDE:-$(grep '^basil.versionCode=' gradle.properties | cut -d'=' -f2- | tr -d '[:space:]')}"

if [[ -z "${raw_version}" || -z "${build_number}" ]]; then
  echo "error: Could not read basil.versionName / basil.versionCode from gradle.properties." >&2
  exit 1
fi

IFS='.' read -r v_major v_minor v_patch <<< "${raw_version}"
marketing_version="$((10#${v_major})).$((10#${v_minor})).$((10#${v_patch}))"

if [[ ! -f "iosApp/iosApp/GoogleService-Info.plist" && ! -f "local.properties" ]]; then
  echo "warning: Neither iosApp/iosApp/GoogleService-Info.plist nor local.properties found. Ensure FIREBASE_* env vars are set." >&2
fi

mkdir -p "$BUILD_DIR"
rm -rf "$ARCHIVE_PATH" "$EXPORT_PATH"

cat > "$EXPORT_OPTIONS_PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>destination</key>
  <string>${DESTINATION_MODE}</string>
  <key>manageAppVersionAndBuildNumber</key>
  <false/>
  <key>method</key>
  <string>app-store-connect</string>
  <key>signingStyle</key>
  <string>automatic</string>
  <key>stripSwiftSymbols</key>
  <true/>
  <key>teamID</key>
  <string>${TEAM_ID}</string>
  <key>uploadSymbols</key>
  <true/>
</dict>
</plist>
EOF

echo "Archiving Basil ${marketing_version} (build ${build_number}) for iOS..."
xcodebuild \
  -project "$PROJECT" \
  -scheme "$SCHEME" \
  -configuration Release \
  -sdk iphoneos \
  -destination "generic/platform=iOS" \
  -archivePath "$ARCHIVE_PATH" \
  MARKETING_VERSION="$marketing_version" \
  CURRENT_PROJECT_VERSION="$build_number" \
  DEVELOPMENT_TEAM="$TEAM_ID" \
  -allowProvisioningUpdates \
  archive

if [[ -n "${APP_STORE_CONNECT_API_KEY_PATH:-}" ]]; then
  if [[ -z "${APP_STORE_CONNECT_API_KEY_ID:-}" || -z "${APP_STORE_CONNECT_API_ISSUER_ID:-}" ]]; then
    echo "error: APP_STORE_CONNECT_API_KEY_ID and APP_STORE_CONNECT_API_ISSUER_ID must be set when APP_STORE_CONNECT_API_KEY_PATH is set." >&2
    exit 1
  fi
  if [[ "$DESTINATION_MODE" == "upload" ]]; then
    echo "Uploading archive to TestFlight using App Store Connect API Key..."
    xcodebuild -exportArchive \
      -archivePath "$ARCHIVE_PATH" \
      -exportOptionsPlist "$EXPORT_OPTIONS_PLIST" \
      -allowProvisioningUpdates \
      -authenticationKeyPath "$APP_STORE_CONNECT_API_KEY_PATH" \
      -authenticationKeyID "$APP_STORE_CONNECT_API_KEY_ID" \
      -authenticationKeyIssuerID "$APP_STORE_CONNECT_API_ISSUER_ID"
  else
    echo "Exporting App Store Connect IPA..."
    xcodebuild -exportArchive \
      -archivePath "$ARCHIVE_PATH" \
      -exportPath "$EXPORT_PATH" \
      -exportOptionsPlist "$EXPORT_OPTIONS_PLIST" \
      -allowProvisioningUpdates \
      -authenticationKeyPath "$APP_STORE_CONNECT_API_KEY_PATH" \
      -authenticationKeyID "$APP_STORE_CONNECT_API_KEY_ID" \
      -authenticationKeyIssuerID "$APP_STORE_CONNECT_API_ISSUER_ID"
    echo "Exported IPA to: $EXPORT_PATH"
  fi
else
  if [[ "$DESTINATION_MODE" == "upload" ]]; then
    echo "Uploading archive to TestFlight using your signed-in Xcode account..."
    xcodebuild -exportArchive \
      -archivePath "$ARCHIVE_PATH" \
      -exportOptionsPlist "$EXPORT_OPTIONS_PLIST" \
      -allowProvisioningUpdates
  else
    echo "Exporting App Store Connect IPA..."
    xcodebuild -exportArchive \
      -archivePath "$ARCHIVE_PATH" \
      -exportPath "$EXPORT_PATH" \
      -exportOptionsPlist "$EXPORT_OPTIONS_PLIST" \
      -allowProvisioningUpdates
    echo "Exported IPA to: $EXPORT_PATH"
  fi
fi

echo "Done! Basil ${marketing_version} (build ${build_number})."
