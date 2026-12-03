#!/usr/bin/env bash
set -euo pipefail
umask 077
if [[ $# != 5 ]]; then
  echo 'Usage: bash tools/orion/sign-verified-apk.sh INSTALLED.apk UNSIGNED.apk RELEASE.p12 ALIAS OUTPUT.apk' >&2; exit 64
fi
old=$1; unsigned=$2; key=$3; alias=$4; output=$5
for f in "$old" "$unsigned" "$key"; do [[ -r "$f" ]] || { echo 'Required input is not readable.' >&2; exit 66; }; done
[[ ! -e "$output" && ! -L "$output" ]] || { echo 'Output already exists; choose a fresh name.' >&2; exit 73; }
command -v apksigner >/dev/null; command -v aapt >/dev/null
cert() { apksigner verify --print-certs --verbose "$1" | awk '/^Number of signers:/{count=$NF} /certificate SHA-256 digest:/{print tolower($NF); n++} END{if(count!=1||n!=1)exit 1}'; }
prior_digest=$(cert "$old")
[[ "$prior_digest" == '774f43d3e970ed973fe8bceb82c7459928831a127c1255b1a15c212f401430c1' ]] || { echo 'Reference APK does not have the verified SB Radar signing certificate.' >&2; exit 65; }
package_line() { aapt dump badging "$1" | awk '/^package: /{print; n++} END{if(n!=1)exit 1}'; }
old_line=$(package_line "$old"); new_line=$(package_line "$unsigned")
field() { sed -n "s/.*[[:space:]]$1='\([^']*\)'.*/\1/p" <<< "$2"; }
old_pkg=$(field name "$old_line"); new_pkg=$(field name "$new_line")
old_code=$(field versionCode "$old_line"); new_code=$(field versionCode "$new_line")
[[ -n "$old_pkg" && "$new_pkg" == "$old_pkg" && "$old_code" =~ ^[0-9]{1,9}$ && "$new_code" =~ ^[0-9]{1,9}$ ]] || { echo 'APK manifest identity validation failed.' >&2; exit 65; }
(( 10#$new_code > 10#$old_code )) || { echo 'Update versionCode is not greater than installed versionCode.' >&2; exit 65; }
tmp=$(mktemp -d); trap 'rm -rf -- "$tmp"' EXIT
echo 'Enter the keystore password at the local apksigner prompt. It does not belong in chat, the command line, or logs.' >&2
apksigner sign --ks "$key" --ks-type PKCS12 --ks-key-alias "$alias" --out "$tmp/release.apk" "$unsigned"
[[ "$(cert "$tmp/release.apk")" == "$prior_digest" && "$(package_line "$tmp/release.apk")" == "$new_line" ]] || { echo 'Signed APK rejected: certificate or manifest mismatch.' >&2; exit 65; }
( set -o noclobber; cat "$tmp/release.apk" > "$output" )
sha256sum -- "$output"
