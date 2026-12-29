#!/usr/bin/env bash
set -euo pipefail

current_package=${1:?current AppImage path required}
previous_package=${2:-}
work_directory=${3:?smoke work directory required}

home="$work_directory/home"
isolated="$work_directory/isolated"
installed_package="$work_directory/Fintrax.AppImage"
data_sentinel="$home/.fintrax/data/installation-data-sentinel"
backup_sentinel="$home/.fintrax/backups/installation-backup-sentinel"
configuration_sentinel="$home/.fintrax/fintrax.properties"

mkdir -p "$(dirname "$data_sentinel")" "$(dirname "$backup_sentinel")" "$isolated"
printf 'existing data must survive package lifecycle\n' > "$data_sentinel"
printf 'existing backup must survive package lifecycle\n' > "$backup_sentinel"
printf 'smoke.sentinel=existing configuration must survive package lifecycle\n' > "$configuration_sentinel"

verify_existing_data() {
    grep -Fxq 'existing data must survive package lifecycle' "$data_sentinel"
    grep -Fxq 'existing backup must survive package lifecycle' "$backup_sentinel"
    grep -Fxq 'smoke.sentinel=existing configuration must survive package lifecycle' "$configuration_sentinel"
}

if [[ -n "$previous_package" ]]; then
    cp "$previous_package" "$installed_package"
    chmod +x "$installed_package"
    verify_existing_data
fi

cp "$current_package" "$installed_package"
chmod +x "$installed_package"
verify_existing_data

log_file="$work_directory/launch.log"
set +e
HOME="$home" \
JAVA_TOOL_OPTIONS="-Duser.home=$home" \
APPIMAGE_EXTRACT_AND_RUN=1 \
timeout --kill-after=5s 30s xvfb-run --auto-servernum "$installed_package" \
    "--fintrax.storage.path=$isolated/data" \
    "--fintrax.backup.path=$isolated/backups" \
    "--fintrax.config.path=$isolated/fintrax.properties" \
    > "$log_file" 2>&1
launch_status=$?
set -e

if [[ $launch_status -ne 124 ]]; then
    cat "$log_file" >&2
    echo "Fintrax AppImage did not remain running during smoke launch (exit $launch_status)" >&2
    exit 1
fi

verify_existing_data
rm "$installed_package"
verify_existing_data
echo "Linux x64 AppImage install/replace/launch/remove smoke check passed"
