#!/usr/bin/env bash
# 외장 디스크에 APK를 두고, 연결된 Android 폰에 설치한다.
# 디스크 이미지가 아니다. debug APK를 만들고 adb install 로 실기기에 넣는다.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
DEST_NAME="poketdogam-phone"
APK_REL="android/app/build/outputs/apk/debug/app-arm64-v8a-debug.apk"

volume=""
for candidate in /Volumes/*; do
  name="$(basename "$candidate")"
  if [[ "$name" == "Macintosh HD" || ! -d "$candidate" || ! -w "$candidate" ]]; then
    continue
  fi
  volume="$candidate"
  break
done

device_state="$(adb devices | awk 'NR>1 && $1 !~ /^$/ {print $2; exit}')"
ready=1
if [[ -z "$volume" ]]; then
  echo "외장 디스크가 /Volumes 에 없습니다. USB 저장장치를 연결한 뒤 다시 실행하세요." >&2
  ready=0
fi
if [[ "$device_state" != "device" ]]; then
  echo "폰 상태가 '${device_state:-없음}' 입니다. 폰에서 USB 디버깅 허용을 누른 뒤 다시 실행하세요." >&2
  adb devices -l >&2 || true
  ready=0
fi
if [[ "$ready" -ne 1 ]]; then
  exit 2
fi

dest="$volume/$DEST_NAME"
mkdir -p "$dest"
echo "설치 묶음 위치: $dest"

(
  cd "$ROOT/android"
  ./gradlew :app:assembleDebug
)

install -m 0644 "$ROOT/$APK_REL" "$dest/poketdogam-debug.apk"
cp "$0" "$dest/install_phone_from_external.sh"
adb install -r "$dest/poketdogam-debug.apk"
adb shell am start -n com.twentyflags.poketdogam/.MainActivity
echo "실기기 설치 완료: $dest/poketdogam-debug.apk"
