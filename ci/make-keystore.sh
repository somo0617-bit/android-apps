#!/usr/bin/env bash
# 릴리스 서명 키를 한 번만 만든다. 결과(release.jks, credentials.txt)는 아티팩트로 올라간다.
set -euo pipefail
cd "$(dirname "$0")/.."

PASSWORD="$(openssl rand -base64 24 | tr -d '\n/+=' | cut -c1-24)"

keytool -genkeypair -v \
  -keystore release.jks \
  -storetype PKCS12 \
  -alias appstudio \
  -keyalg RSA -keysize 4096 -validity 10950 \
  -storepass "$PASSWORD" -keypass "$PASSWORD" \
  -dname "CN=App Studio, OU=Mobile, O=App Studio, L=Seoul, C=KR"

{
  echo "keystore file : release.jks"
  echo "alias         : appstudio"
  echo "store password: $PASSWORD"
  echo "key password  : $PASSWORD"
  echo "validity      : 30 years"
} > credentials.txt

ls -l release.jks credentials.txt
