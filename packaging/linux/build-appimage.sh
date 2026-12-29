#!/usr/bin/env bash
set -euo pipefail

application_image=${1:?jpackage application image directory required}
version=${2:?semantic version required}
output=${3:?AppImage output path required}
icon=${4:?Fintrax icon path required}

if [[ $(uname -m) != x86_64 ]]; then
    echo "AppImage packaging requires Linux x86_64" >&2
    exit 1
fi

if [[ ! -x "$application_image/bin/Fintrax" ]]; then
    echo "jpackage application launcher not found: $application_image/bin/Fintrax" >&2
    exit 1
fi

tool_version=1.9.1
runtime_version=20251108
tool_sha256=ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0
runtime_sha256=2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d
tool_url="https://github.com/AppImage/appimagetool/releases/download/$tool_version/appimagetool-x86_64.AppImage"
runtime_url="https://github.com/AppImage/type2-runtime/releases/download/$runtime_version/runtime-x86_64"

work_directory=$(mktemp -d)
trap 'rm -rf "$work_directory"' EXIT
app_directory="$work_directory/Fintrax.AppDir"
tool="$work_directory/appimagetool.AppImage"
runtime="$work_directory/runtime-x86_64"

curl --fail --location --silent --show-error "$tool_url" --output "$tool"
curl --fail --location --silent --show-error "$runtime_url" --output "$runtime"
printf '%s  %s\n' "$tool_sha256" "$tool" | sha256sum --check --status
printf '%s  %s\n' "$runtime_sha256" "$runtime" | sha256sum --check --status
chmod +x "$tool"

mkdir -p "$app_directory"
cp -a "$application_image/." "$app_directory/"
cp "$icon" "$app_directory/fintrax.png"

cat > "$app_directory/AppRun" <<'APP_RUN'
#!/usr/bin/env bash
set -euo pipefail
app_directory=$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")
exec "$app_directory/bin/Fintrax" "$@"
APP_RUN
chmod +x "$app_directory/AppRun"

cat > "$app_directory/fintrax.desktop" <<'DESKTOP_ENTRY'
[Desktop Entry]
Name=Fintrax
Exec=Fintrax
Icon=fintrax
Type=Application
Categories=Office;Finance;
Terminal=false
DESKTOP_ENTRY

mkdir -p "$(dirname "$output")"
ARCH=x86_64 APPIMAGE_EXTRACT_AND_RUN=1 APPIMAGETOOL_RUNTIME_FILE="$runtime" \
    "$tool" "$app_directory" "$output"
chmod +x "$output"
echo "Created Fintrax $version AppImage: $output"
