#!/usr/bin/env bash
# Cài Trợ lý Xem Xu và Shopee Voucher Hub lên cùng một emulator, kiểm tra cả hai cùng chạy và không đụng dữ liệu nhau.
#
# Cách dùng: test-voucherhub-side-by-side.sh <Xu.apk> <VoucherHub.apk> <thư mục kết quả>
# Biến môi trường cần có: ANDROID_HOME. Emulator phải đang chạy và đã khởi động xong.
set -euo pipefail

xu_apk=$1
hub_apk=$2
out=$3
xu=vn.trolyxem.app
hub=vn.nguyennquan.shopeevoucherhub
adb="$ANDROID_HOME/platform-tools/adb"
mkdir -p "$out"

fail() {
  echo "::error title=Test cài song song thất bại::$*"
  exit 1
}
installed() { "$adb" shell pm list packages "$1" | tr -d '\r' | grep -qxF "package:$1"; }
# "-U" in kèm UID; Android cấp mỗi ứng dụng một UID và một thư mục dữ liệu riêng.
uid_of() { "$adb" shell pm list packages -U "$1" | tr -d '\r' | sed -nE "s/^package:$1 uid:([0-9]+).*/\1/p"; }
running() { "$adb" shell pidof "$1" > /dev/null; }
crashes() { "$adb" logcat -d -b crash | grep -E "Process: ($xu|$hub)" || true; }
shot() { "$adb" exec-out screencap -p > "$out/$1.png"; }
launch() {
  "$adb" shell monkey -p "$1" -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1 || fail "Không mở được $1."
  sleep 8
  running "$1" || fail "$1 đã dừng sau khi mở."
  "$adb" shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -qF "$1/" || fail "$1 không hiện trên màn hình."
}

"$adb" logcat -c || true

# 1. Cài app cũ trước, rồi app mới: đúng tình huống người dùng đang có sẵn Trợ lý Xem Xu.
"$adb" install "$xu_apk"
launch "$xu"
shot 1-xu
"$adb" install "$hub_apk"
installed "$xu" || fail "Cài Voucher Hub làm mất $xu."
installed "$hub" || fail "$hub chưa được cài."
launch "$hub"
shot 2-voucher-hub
xu_uid=$(uid_of "$xu")
hub_uid=$(uid_of "$hub")
if [ -z "$xu_uid" ] || [ -z "$hub_uid" ] || [ "$xu_uid" = "$hub_uid" ]; then
  fail "UID không tách biệt: '$xu_uid' và '$hub_uid'."
fi

# 2. Chia sẻ văn bản vào Voucher Hub trên thiết bị thật (emulator).
"$adb" shell "am start -W -a android.intent.action.SEND -t text/plain -n $hub/.MainActivity --es android.intent.extra.TEXT 'Giam 15% toi da 100K don tu 500K ma KIEMTHU15'" > /dev/null
sleep 4
"$adb" shell uiautomator dump /sdcard/ui.xml > /dev/null
"$adb" shell cat /sdcard/ui.xml > "$out/share.xml"
grep -q 'KIEMTHU15' "$out/share.xml" || fail "Màn hình nhập không hiện mã voucher được chia sẻ."
shot 3-share

# 3. Mở lại app cũ khi app mới còn chạy, rồi gỡ app mới: app cũ phải còn nguyên.
launch "$xu"
"$adb" uninstall "$hub" > /dev/null
installed "$xu" || fail "Gỡ Voucher Hub làm mất $xu."
launch "$xu"

crash=$(crashes)
if [ -n "$crash" ]; then
  "$adb" logcat -d -b crash > "$out/crash.log"
  fail "Có ứng dụng bị crash: $crash"
fi

tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" << REPORT
### Cài song song – đạt

| Kiểm tra trên Android $("$adb" shell getprop ro.build.version.release | tr -d '\r') (API $("$adb" shell getprop ro.build.version.sdk | tr -d '\r')) | Kết quả |
| --- | --- |
| \`$xu\` và \`$hub\` cùng được cài | đạt |
| Cả hai mở được, không crash | đạt |
| UID riêng, dữ liệu tách biệt | $xu_uid và $hub_uid |
| Chia sẻ văn bản vào Voucher Hub | đạt |
| Gỡ Voucher Hub, Trợ lý Xem Xu vẫn chạy | đạt |

REPORT
