#!/usr/bin/env bash
# Run on a trusted personal machine with JDK 17, openssl and authenticated gh.
set -euo pipefail
umask 077
repo=albynbabu97/daymark
for command in gh openssl keytool base64; do command -v "$command" >/dev/null; done
existing=$(gh secret list -R "$repo" --json name --jq '.[].name')
if grep -q '^DAYMARK_KEY' <<<"$existing"; then
  echo "Signing secrets already exist. Use the original key and the manual README steps." >&2
  exit 1
fi
if gh release list -R "$repo" --exclude-pre-releases --limit 1 | grep -q .; then
  echo "A stable release already exists. Reuse its key." >&2
  exit 1
fi
dir="$HOME/daymark-signing"
mkdir -m 700 "$dir"
cd "$dir"
openssl rand -hex 32 > password
keytool -genkeypair -storetype JKS -keystore daymark.jks -alias daymark \
  -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=Daymark" \
  -storepass:file password -keypass:file password
echo "Back up $dir securely, including password. Never commit this directory."
base64 < daymark.jks | tr -d '\n' | gh secret set DAYMARK_KEYSTORE_BASE64 -R "$repo"
tr -d '\n' < password | gh secret set DAYMARK_KEYSTORE_PASSWORD -R "$repo"
printf daymark | gh secret set DAYMARK_KEY_ALIAS -R "$repo"
tr -d '\n' < password | gh secret set DAYMARK_KEY_PASSWORD -R "$repo"
run=$(gh run list -R "$repo" --workflow android.yml --branch v1.0.0 --event push --limit 1 --json databaseId --jq '.[0].databaseId')
test -n "$run"
gh run rerun "$run" -R "$repo"
gh run watch "$run" -R "$repo" --exit-status
gh release view v1.0.0 -R "$repo" --json url --jq .url
