#!/bin/bash
# Copyright (C) 2026 LibreHU
# SPDX-License-Identifier: AGPL-3.0-or-later
#
# Signs LibreHU APKs with the LibreHU apps key 2026 (alias librehu-apps, SHA-256 a6953f51...; secrets
# LIBREHU_APPS_KEYSTORE_B64 + LIBREHU_APPS_KEYSTORE_PASSWORD), APK Signature Scheme v3 only (Android 9 and later),
# with the proof of rotation tools/ci/librehu-2026.lineage: the first LibreHU key (91a1e7a1..., retired from the
# repositories on 01/12/2026) handed over to the 2026 key. The repositories no longer hold the first key: the lineage
# file, made once with both keys, carries the rotation.
#
#   tools/ci/sign_apps_key_2026.sh <apk>...      (each APK, signed or not by Gradle, is signed again in place)
#
# Lineage capabilities of the first key (same in every LibreHU app, apksigner rotate --help): installed data,
# permission, shared uid and auth kept, rollback dropped. Installed apps update over the rotated APK and keep their
# data; an APK signed with the first key alone can no longer update them. The permission capability is required on
# Android 9: without it an update that declares a permission already owned is refused
# (INSTALL_FAILED_DUPLICATE_PERMISSION, PackageManagerService pie-release).
# No v1 / v2 signature: they would need the first key (apksigner: "the oldest signer in the SigningCertificateLineage
# is missing"); every LibreHU app has minSdk 28.
# Without the secrets: a pull request build keeps its unsigned (or debug) APK and is not published; any other build
# stops here, so that nothing unsigned is ever published.
set -euo pipefail

OLD_SHA256=91a1e7a1ca2c51dacbfd638a1507187b40d9400394d2902a3215f610d3fc00dc
NEW_SHA256=${LIBREHU_APPS_KEY_SHA256:-a6953f51d21979450cfe38729eb0b71b7642a3a2536f5fa806eed5fd7c42afc4}
LINEAGE=${LIBREHU_LINEAGE:-$(dirname "$0")/librehu-2026.lineage}

[ $# -ge 1 ] || { echo "usage: $0 <apk>..." >&2; exit 2; }
if [ -z "${LIBREHU_APPS_KEYSTORE_B64:-}" ] || [ -z "${LIBREHU_APPS_KEYSTORE_PASSWORD:-}" ]; then
	if [ "${GITHUB_EVENT_NAME:-}" = pull_request ]; then
		echo "::warning::no LIBREHU_APPS_KEYSTORE_B64 / _PASSWORD secret (pull request): APK left unsigned, not published"
		exit 0
	fi
	echo "::error::no LIBREHU_APPS_KEYSTORE_B64 / LIBREHU_APPS_KEYSTORE_PASSWORD secret: the APK cannot be signed"
	exit 1
fi
[ -f "$LINEAGE" ] || { echo "sign_apps_key_2026: lineage $LINEAGE not found" >&2; exit 1; }
# Secrets pasted with a new line or a CRLF (PowerShell pipe) still work: no blank or line break in either value.
export LIBREHU_APPS_KEYSTORE_PASSWORD="$(printf '%s' "$LIBREHU_APPS_KEYSTORE_PASSWORD" | tr -d '\r\n')"

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
AS=$(ls "$SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n 1)
[ -n "$AS" ] && [ -x "$AS" ] || { echo "sign_apps_key_2026: no apksigner in $SDK/build-tools" >&2; exit 1; }

T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
tr -d ' \r\n' <<<"$LIBREHU_APPS_KEYSTORE_B64" | base64 -d > "$T/new.p12"

digests() { grep -o 'SHA-256 digest: [0-9a-f]*' | cut -d' ' -f3; }
for apk in "$@"; do
	[ -f "$apk" ] || { echo "sign_apps_key_2026: $apk not found" >&2; exit 1; }
	"$AS" sign --ks "$T/new.p12" --ks-type PKCS12 --ks-key-alias librehu-apps --ks-pass env:LIBREHU_APPS_KEYSTORE_PASSWORD \
		--lineage "$LINEAGE" --rotation-min-sdk-version 28 \
		--v1-signing-enabled false --v2-signing-enabled false --v4-signing-enabled false \
		--out "$T/signed.apk" "$apk"
	SEEN=$("$AS" verify --min-sdk-version 28 --print-certs "$T/signed.apk" 2>/dev/null | digests | sort -u | tr '\n' ' ')
	LINE=$("$AS" lineage --in "$T/signed.apk" --print-certs 2>/dev/null | digests | tr '\n' ' ')
	[ "$SEEN" = "$NEW_SHA256 " ] || { echo "sign_apps_key_2026: $apk: Android 9+ would see '$SEEN', not the 2026 key" >&2; exit 1; }
	[ "$LINE" = "$OLD_SHA256 $NEW_SHA256 " ] || { echo "sign_apps_key_2026: $apk: lineage '$LINE'" >&2; exit 1; }
	mv -f "$T/signed.apk" "$apk"
	echo "$apk: LibreHU apps key 2026 (v3, rotation from the first key)"
done
