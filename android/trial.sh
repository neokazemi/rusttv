#!/usr/bin/env bash
# Package the v0.4.0 Rust release libraries with this branch's Android bridge.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?Set ANDROID_JAR to platforms/android-35/android.jar}"
: "${TRIAL_KEY:?Set TRIAL_KEY to an absolute path outside the repo}"
: "${TRIAL_PASSWORD:?Set TRIAL_PASSWORD for the local trial signing key}"
src="$PWD/app/src/main"
dest="$PWD/build/trial"
mkdir -p "$dest"
scratch=$(mktemp -d "$dest/tmp.XXXXXXXX")
trap 'rm -rf "$scratch"' EXIT
cd "$scratch"
cat > checksums <<'SUMS'
7152ebf9f3a896e745581a2ada0219f2f9f997ad394505bc67a4649f42b730bb  rusttv-launcher-0.4.0-arm64-v8a.apk
1e40623974a4c7e4dbcd82a939c845e213f4844c49d4e9efe61925eab05f9199  rusttv-launcher-0.4.0-armeabi-v7a.apk
442c08cfe3065b8a19a78d531e95eb8d2434d6ecbc426baeb5161f6ffe14e7be  rusttv-launcher-0.4.0-x86_64.apk
SUMS
while read -r hash apk; do
    if [[ -n "${TRIAL_APKS:-}" ]]; then
        cp "$TRIAL_APKS/$apk" .
    else
        curl -fLsS "https://github.com/damienmiheev/rusttv/releases/download/v0.4.0/$apk" -o "$apk"
    fi
done < checksums
shasum -a 256 -c checksums
for apk in *.apk; do
    apksigner verify "$apk"
    unzip -qo "$apk" 'lib/*/librusttv_launcher.so' 'assets/licenses/*'
done

# Keep upstream's normal manifest intact. The trial only handles HOME with explicit opt-in.
python3 - "$src/AndroidManifest.xml" <<'PY'
import os, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1])
ns = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', ns)
a = '{'+ns+'}'
pkg = 'ai.rusttv.launcher.trial'
root.getroot().set('package', pkg)
app = root.find('application')
app.set(a+'label', 'RustTV Trial')
app.find('activity').set(a+'theme','@android:style/Theme.Material.NoActionBar.Fullscreen')
app.find('profileable').set(a+'shell','false')
app.find('provider').set(a+'authorities',pkg+'.history')
for node in app:
    name = node.get(a+'name','')
    if name.startswith('.'):
        node.set(a+'name','ai.rusttv.launcher'+name)
for activity in ([] if os.getenv('TRIAL_HOME') == '1' else app.findall('activity')):
    for intent in activity.findall('intent-filter'):
        if any(c.get(a+'name') == 'android.intent.category.HOME' for c in intent.findall('category')):
            activity.remove(intent)
native = app.find('activity')
native.set(a+'launchMode','standard')
native.set(a+'exported','false')
grid = ET.SubElement(app, 'activity', {
    a+'name':'ai.rusttv.launcher.GridActivity',a+'theme':native.get(a+'theme'),
    a+'launchMode':'singleTask',a+'exported':'true'})
for intent in native.findall('intent-filter'):
    native.remove(intent)
    grid.append(intent)
for node in root.iter():
    node.attrib.pop('{http://schemas.android.com/tools}ignore', None)
root.write('AndroidManifest.xml',encoding='utf-8',xml_declaration=True)
PY
aapt2 compile --dir "$src/res" -o res.zip
aapt2 link -I "$ANDROID_JAR" --manifest AndroidManifest.xml --min-sdk-version 26 \
    --target-sdk-version 34 --version-code 406 --version-name 0.4.0-trial.7 -A assets -o base.apk res.zip
kotlinc "$src/java" -classpath "$ANDROID_JAR" -jvm-target 17 -d app.jar
stdlib=$(dirname "$(command -v kotlinc)")/../lib/kotlin-stdlib.jar
d8 --release --min-api 26 --lib "$ANDROID_JAR" --output . app.jar "$stdlib"
if [[ "${TRIAL_ABI:-}" == armeabi-v7a ]]; then
    zip -q -0 base.apk classes*.dex lib/armeabi-v7a/*.so
else
    zip -q -0 base.apk classes*.dex lib/*/*.so
fi
zipalign -P 16 -f 4 base.apk aligned.apk
if [[ ! -e "$TRIAL_KEY" ]]; then
    (umask 077; keytool -genkeypair -alias trial -storetype PKCS12 -keystore "$TRIAL_KEY" \
        -storepass:env TRIAL_PASSWORD -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=RustTV Local Trial')
fi
apksigner sign --ks "$TRIAL_KEY" --ks-pass env:TRIAL_PASSWORD --out trial.apk aligned.apk
apksigner verify --verbose trial.apk
zipalign -c -P 16 4 trial.apk
aapt2 dump xmltree trial.apk --file AndroidManifest.xml > manifest.txt
grep -q 'android.intent.category.LEANBACK_LAUNCHER' manifest.txt
grep -q 'ai.rusttv.launcher.trial.history' manifest.txt
grep -q 'ai.rusttv.launcher.AirPlayActivity' manifest.txt
grep -q 'ai.rusttv.launcher.HdmiActivity' manifest.txt
if grep -q BOOT_COMPLETED manifest.txt; then exit 1; fi
if [[ "${TRIAL_HOME:-}" == 1 ]]; then
    grep -q 'category.HOME' manifest.txt
elif grep -q 'category.HOME' manifest.txt; then exit 1; fi
mv trial.apk "$dest/RustTV-Trial.apk"
