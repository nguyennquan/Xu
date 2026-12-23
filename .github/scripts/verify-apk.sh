#!/usr/bin/env bash
# Kiểm tra một file APK và tạo checksum <file.apk>.sha256 nằm cạnh nó.
# APK không đạt thì thoát với mã lỗi khác 0, workflow dừng trước bước upload.
#
# Cách dùng: verify-apk.sh <file.apk> <package name mong đợi>
# Biến môi trường cần có: ANDROID_HOME, BUILD_TOOLS_VERSION
set -euo pipefail

apk=$1
expected_package=$2
build_tools="$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION"

fail() {
  echo "::error title=APK không đạt kiểm tra::$*"
  exit 1
}

# --- 1. File tồn tại, có dung lượng, đủ thành phần của một APK thật ---
[ -s "$apk" ] || fail "$apk không tồn tại hoặc rỗng (0 byte)."
size=$(stat -c %s "$apk")
entries=$(unzip -Z1 "$apk") || fail "$apk không phải file ZIP/APK hợp lệ."
for entry in AndroidManifest.xml classes.dex resources.arsc; do
  grep -qxF "$entry" <<< "$entries" || fail "$apk thiếu $entry."
done

# --- 2. Package name, versionName, versionCode đọc từ manifest bên trong APK ---
badging=$("$build_tools/aapt2" dump badging "$apk") || fail "aapt2 không đọc được manifest của $apk."
package_line=$(sed -n '/^package:/p' <<< "$badging")
package_attr() { sed -nE "s/.* $1='([^']*)'.*/\1/p" <<< "$package_line"; }
package=$(package_attr name)
version_code=$(package_attr versionCode)
version_name=$(package_attr versionName)
min_sdk=$(sed -nE "s/^(sdkVersion|minSdkVersion):'([^']*)'.*/\2/p" <<< "$badging")
target_sdk=$(sed -nE "s/^targetSdkVersion:'([^']*)'.*/\1/p" <<< "$badging")

[ "$package" = "$expected_package" ] || fail "Package name là '$package', mong đợi '$expected_package'."
[[ $version_code =~ ^[1-9][0-9]*$ ]] || fail "versionCode không hợp lệ: '$version_code'."
[ -n "$version_name" ] || fail "versionName đang trống."

# --- 3. Chữ ký APK ---
if ! signature=$("$build_tools/apksigner" verify --verbose --print-certs "$apk"); then
  echo "$signature"
  fail "Chữ ký của $apk không hợp lệ."
fi
schemes=$(sed -nE 's/^Verified using (v[0-9.]+) scheme.*: true$/\1/p' <<< "$signature" | paste -sd ' ')
cert_dn=$(sed -nE 's/^.*certificate DN: (.*)$/\1/p' <<< "$signature" | sort -u | paste -sd ';')
cert_sha256=$(sed -nE 's/^.*certificate SHA-256 digest: ([0-9a-f]+)$/\1/p' <<< "$signature" | sort -u | paste -sd ' ')

# --- 4. SHA-256 checksum (ghi tên file không kèm đường dẫn để "sha256sum -c" chạy được ở mọi nơi) ---
cd "$(dirname "$apk")"
apk_name=$(basename "$apk")
sha256sum "$apk_name" > "$apk_name.sha256"
checksum=$(cut -d ' ' -f 1 "$apk_name.sha256")

# --- Báo cáo: in ra log và ghi vào trang Summary của lần chạy ---
tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}" << EOF
### $apk_name – đạt kiểm tra

| Mục | Giá trị |
| --- | --- |
| Package name | \`$package\` |
| versionName | \`$version_name\` |
| versionCode | \`$version_code\` |
| minSdk / targetSdk | $min_sdk / $target_sdk |
| Dung lượng | $(numfmt --to=iec-i --suffix=B --format=%.2f "$size") ($size byte) |
| Chữ ký hợp lệ | $schemes – $cert_dn |
| SHA-256 của chứng thư ký | \`$cert_sha256\` |
| SHA-256 của file APK | \`$checksum\` |

EOF
