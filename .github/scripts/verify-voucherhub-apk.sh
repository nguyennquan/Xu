#!/usr/bin/env bash
# Kiểm tra APK của Shopee Voucher Hub và tạo checksum <file.apk>.sha256 nằm cạnh nó.
# APK không đạt thì thoát với mã lỗi khác 0, workflow dừng trước bước upload.
#
# Cách dùng: verify-voucherhub-apk.sh <file.apk> <debug|release> <file build.gradle.kts của module app>
# Biến môi trường cần có: ANDROID_HOME, BUILD_TOOLS_VERSION
set -euo pipefail

apk=$1
variant=$2
gradle_file=$3
expected_package=vn.nguyennquan.shopeevoucherhub
build_tools="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"

fail() {
  echo "::error title=APK không đạt kiểm tra::$*"
  exit 1
}

# --- 1. File APK có đủ thành phần ---
[ -s "$apk" ] || fail "$apk không tồn tại hoặc rỗng (0 byte)."
size=$(stat -c %s "$apk")
entries=$(unzip -Z1 "$apk") || fail "$apk không phải file ZIP/APK hợp lệ."
for entry in AndroidManifest.xml classes.dex resources.arsc; do
  grep -qxF "$entry" <<< "$entries" || fail "$apk thiếu $entry."
done

# --- 2. Manifest bên trong APK phải khớp với source code ---
source_version_code=$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' "$gradle_file")
source_version_name=$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$gradle_file")

badging=$("$build_tools/aapt2" dump badging "$apk") || fail "aapt2 không đọc được manifest của $apk."
package_line=$(sed -n '/^package:/p' <<< "$badging")
package_attr() { sed -nE "s/.* $1='([^']*)'.*/\1/p" <<< "$package_line"; }
package=$(package_attr name)
version_code=$(package_attr versionCode)
version_name=$(package_attr versionName)
min_sdk=$(sed -nE "s/^(sdkVersion|minSdkVersion):'([^']*)'.*/\2/p" <<< "$badging")
target_sdk=$(sed -nE "s/^targetSdkVersion:'([^']*)'.*/\1/p" <<< "$badging")
label=$(sed -nE "s/^application-label:'([^']*)'.*/\1/p" <<< "$badging")

[ "$package" = "$expected_package" ] || fail "Package name là '$package', mong đợi '$expected_package'."
[ -n "$source_version_code" ] && [ -n "$source_version_name" ] || fail "Không đọc được version trong $gradle_file."
[ "$version_code" = "$source_version_code" ] \
  || fail "versionCode trong APK là '$version_code', trong source là '$source_version_code'."
[ "$version_name" = "$source_version_name" ] \
  || fail "versionName trong APK là '$version_name', trong source là '$source_version_name'."

# --- 3. Bản Release không được chứa dữ liệu mẫu và không được bật debug ---
if [ "$variant" = release ]; then
  ! grep -q '^application-debuggable' <<< "$badging" || fail "Release APK đang bật debuggable."
  dex_dir=$(mktemp -d)
  trap 'rm -rf "$dex_dir"' EXIT
  unzip -q "$apk" 'classes*.dex' -d "$dex_dir"
  ! grep -qaF 'DEMO-SAN15' "$dex_dir"/*.dex || fail "Release APK chứa voucher mẫu (DATA DEMO)."
fi

# --- 4. Chữ ký APK ---
if ! signature=$("$build_tools/apksigner" verify --verbose --print-certs "$apk"); then
  echo "$signature"
  fail "Chữ ký của $apk không hợp lệ."
fi
schemes=$(sed -nE 's/^Verified using (v[0-9.]+) scheme.*: true$/\1/p' <<< "$signature" | paste -sd ' ')
cert_dn=$(sed -nE 's/^.*certificate DN: (.*)$/\1/p' <<< "$signature" | sort -u | paste -sd ';')
cert_sha256=$(sed -nE 's/^.*certificate SHA-256 digest: ([0-9a-f]+)$/\1/p' <<< "$signature" | sort -u | paste -sd ' ')

# --- 5. SHA-256 (ghi tên file không kèm đường dẫn để "sha256sum -c" chạy được ở mọi nơi) ---
cd "$(dirname "$apk")"
apk_name=$(basename "$apk")
sha256sum "$apk_name" > "$apk_name.sha256"
checksum=$(cut -d ' ' -f 1 "$apk_name.sha256")

# --- Báo cáo: in ra log và ghi vào trang Summary của lần chạy ---
tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" << REPORT
### $apk_name – đạt kiểm tra

| Mục | Giá trị |
| --- | --- |
| Tên ứng dụng | $label |
| Package name | \`$package\` |
| versionName / versionCode | \`$version_name\` / \`$version_code\` |
| minSdk / targetSdk | $min_sdk / $target_sdk |
| Dung lượng | $(numfmt --to=iec-i --suffix=B --format=%.2f "$size") ($size byte) |
| Chữ ký hợp lệ | $schemes – $cert_dn |
| SHA-256 của chứng thư ký | \`$cert_sha256\` |
| SHA-256 của file APK | \`$checksum\` |

REPORT
