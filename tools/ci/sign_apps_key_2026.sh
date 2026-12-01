#!/bin/bash
# Copyright (C) 2026 LibreHU
# SPDX-License-Identifier: AGPL-3.0-or-later
#
# Signs LibreHU APKs with the LibreHU apps key 2026 by APK key rotation (APK Signature Scheme v3, Android 9 and later):
# the first LibreHU key (keystore/librehu.jks, public, SHA-256 91a1e7a1...) hands over to the 2026 key (private,
# alias librehu-apps, SHA-256 a6953f51...; secrets LIBREHU_APPS_KEYSTORE_B64 + LIBREHU_APPS_KEYSTORE_PASSWORD).
#
#   tools/ci/sign_apps_key_2026.sh <apk>...      (each APK is signed again in place)
#
# - An app installed with the first key updates to the rotated APK and keeps its data (lineage: installed data of
#   the first key trusted).
# - No rollback: an APK signed with the first key alone (public key) can no longer update a rotated app
#   (PackageManagerService: "New package has a different signature").
# - The first key keeps its other capabilities (apksigner defaults): installed data, permission, shared uid, auth.
#   The permission one is required on Android 9: an update that declares a permission already owned (by itself or by
#   another LibreHU app) is refused with INSTALL_FAILED_DUPLICATE_PERMISSION unless the old certificate has it
#   (PackageManagerService, pie-release, "attempting to redeclare permission"), and it keeps the signature
#   permissions working between rotated apps and apps still on the first key, whatever the update order. It can be
#   dropped later, once every unit runs rotated apps (same lineage with --set-permission false).
#   Every LibreHU app gives these same capabilities (a different set for the same signer in two apps hits a platform
#   bug, apksigner rotate --help).
# - Rotation from API 28 (--rotation-min-sdk-version 28; the apksigner default, 33, would keep the first key on
#   Android 9 to 12). Older platforms (phone apps) verify v1 / v2, signed with the first key.
# - The result is checked: certificate seen by Android 9+ = 2026 key, lineage = first key then 2026 key.
# Without the two secrets nothing changes: the APKs keep the first key (warning), as before.
set -euo pipefail

OLD_SHA256=91a1e7a1ca2c51dacbfd638a1507187b40d9400394d2902a3215f610d3fc00dc
NEW_SHA256=${LIBREHU_APPS_KEY_SHA256:-a6953f51d21979450cfe38729eb0b71b7642a3a2536f5fa806eed5fd7c42afc4}

[ $# -ge 1 ] || { echo "usage: $0 <apk>..." >&2; exit 2; }
if [ -z "${LIBREHU_APPS_KEYSTORE_B64:-}" ] || [ -z "${LIBREHU_APPS_KEYSTORE_PASSWORD:-}" ]; then
	echo "::warning::no LIBREHU_APPS_KEYSTORE_B64 / LIBREHU_APPS_KEYSTORE_PASSWORD secret: the APKs keep the first LibreHU key"
	exit 0
fi

# Secrets pasted with a new line or a CRLF (PowerShell pipe) still work: no blank or line break in either value.
export LIBREHU_APPS_KEYSTORE_PASSWORD="$(printf '%s' "$LIBREHU_APPS_KEYSTORE_PASSWORD" | tr -d '\r\n')"

OLD_KS=${LIBREHU_OLD_KEYSTORE:-keystore/librehu.jks}
OLD_ALIAS=${LIBREHU_OLD_KEY_ALIAS:-librehu}
export LIBREHU_OLD_KS_PASS=${LIBREHU_OLD_KEYSTORE_PASSWORD:-librehu}
[ -f "$OLD_KS" ] || { echo "sign_apps_key_2026: first key $OLD_KS not found" >&2; exit 1; }
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
AS=$(ls "$SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n 1)
[ -n "$AS" ] && [ -x "$AS" ] || { echo "sign_apps_key_2026: no apksigner in $SDK/build-tools" >&2; exit 1; }

T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
tr -d ' \r\n' <<<"$LIBREHU_APPS_KEYSTORE_B64" | base64 -d > "$T/new.p12"
OLD=(--ks "$OLD_KS" --ks-key-alias "$OLD_ALIAS" --ks-pass env:LIBREHU_OLD_KS_PASS)
NEW=(--ks "$T/new.p12" --ks-type PKCS12 --ks-key-alias librehu-apps --ks-pass env:LIBREHU_APPS_KEYSTORE_PASSWORD)

"$AS" rotate --out "$T/lineage" \
	--old-signer "${OLD[@]}" --set-installed-data true --set-shared-uid true --set-permission true \
	--set-rollback false --set-auth true \
	--new-signer "${NEW[@]}"

# SHA-256 digests printed by apksigner for one view (lines "...certificate SHA-256 digest: <hex>")
digests() { grep -o 'SHA-256 digest: [0-9a-f]*' | cut -d' ' -f3; }
for apk in "$@"; do
	[ -f "$apk" ] || { echo "sign_apps_key_2026: $apk not found" >&2; exit 1; }
	"$AS" sign "${OLD[@]}" --next-signer "${NEW[@]}" --lineage "$T/lineage" --rotation-min-sdk-version 28 \
		--v4-signing-enabled false --out "$T/signed.apk" "$apk"
	SEEN=$("$AS" verify --min-sdk-version 28 --print-certs "$T/signed.apk" 2>/dev/null | digests | sort -u | tr '\n' ' ')
	LINE=$("$AS" lineage --in "$T/signed.apk" --print-certs 2>/dev/null | digests | tr '\n' ' ')
	[ "$SEEN" = "$NEW_SHA256 " ] || { echo "sign_apps_key_2026: $apk: Android 9+ would see '$SEEN', not the 2026 key" >&2; exit 1; }
	[ "$LINE" = "$OLD_SHA256 $NEW_SHA256 " ] || { echo "sign_apps_key_2026: $apk: lineage '$LINE'" >&2; exit 1; }
	mv -f "$T/signed.apk" "$apk"
	echo "$apk: LibreHU apps key 2026 (rotation from the first key, Android 9+)"
done
