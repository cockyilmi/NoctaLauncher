#!/usr/bin/env bash
# BlockLauncher -> Nocta Launcher (nama + ikon). Jalan di GitHub Actions.
set -e
NAME="Nocta Launcher"
APK="${1:-BlockLauncher.apk}"
AT="java -jar apktool.jar"
W=work; rm -rf $W out; mkdir -p $W out

$AT d -f "$APK" -o $W/src
M=$W/src/AndroidManifest.xml
APPTAG=$(tr '\n' ' ' < "$M" | grep -o '<application[^>]*>')
LBL=$(echo "$APPTAG" | grep -o 'android:label="[^"]*"' | head -1 | cut -d'"' -f2)
ICN=$(echo "$APPTAG" | grep -o 'android:icon="[^"]*"' | head -1 | cut -d'"' -f2 || true)
RND=$(echo "$APPTAG" | grep -o 'android:roundIcon="[^"]*"' | head -1 | cut -d'"' -f2 || true)

# 1) Nama app
if [[ "$LBL" == @string/* ]]; then
  KEY="${LBL#@string/}"
  for f in $W/src/res/values*/strings.xml; do
    sed -i "s|\(<string name=\"$KEY\"[^>]*>\)[^<]*|\1$NAME|" "$f"
  done
else
  sed -i "s|android:label=\"$LBL\"|android:label=\"$NAME\"|g" "$M"
fi


# 1b) Lobby: aset, manifest, dex
mkdir -p $W/src/assets && cp lobby/lobby.html $W/src/assets/lobby.html
python3 - <<'PY'
import re,sys
p='work/src/AndroidManifest.xml'; s=open(p,encoding='utf-8').read()
m=re.search(r'<activity\b[^>]*android:name="net\.zhuoweizhang\.mcpelauncher\.pro\.LauncherProActivity".*?</activity>',s,re.S)
if not m: sys.exit('LauncherProActivity tidak ketemu di manifest')
blk=m.group(0)
nb=re.sub(r'\s*<category android:name="android\.intent\.category\.(MULTIWINDOW_)?LAUNCHER"\s*/>','',blk)
act=('<activity android:name="net.nocta.LobbyActivity" android:label="Nocta Launcher" '
 'android:screenOrientation="sensorLandscape" android:theme="@android:style/Theme.NoTitleBar.Fullscreen" '
 'android:configChanges="orientation|screenSize|keyboardHidden" android:exported="true">'
 '<intent-filter><action android:name="android.intent.action.MAIN"/>'
 '<category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>')
s=s.replace(blk,nb).replace('</application>',act+'</application>')
open(p,'w',encoding='utf-8').write(s); print('manifest OK')
PY
AJ=$(ls -d "$ANDROID_HOME"/platforms/android-* | sort -V | tail -1)/android.jar
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
mkdir -p $W/cls $W/dex
javac -Xlint:-options -source 8 -target 8 -bootclasspath "$AJ" -d $W/cls lobby/LobbyActivity.java
$BT/d8 --release --min-api 21 --lib "$AJ" --output $W/dex $(find $W/cls -name '*.class')

# 2) Ikon
for REF in "$ICN" "$RND"; do
  [ -n "$REF" ] || continue
  TYPE="${REF#@}"; TYPE="${TYPE%%/*}"; BASE="${REF##*/}"
  find $W/src/res -type f \( -name "$BASE.xml" -o -name "$BASE.webp" -o -name "$BASE.png" \) -delete
  for D in mdpi hdpi xhdpi xxhdpi xxxhdpi; do
    mkdir -p $W/src/res/$TYPE-$D
    cp icons/$D.png $W/src/res/$TYPE-$D/$BASE.png
  done
done

# 3) Build (otomatis menambah atribut style yang hilang)
ATTRS=""
for i in $(seq 1 20); do
  { echo '<resources>'
    for a in $ATTRS; do echo "<attr name=\"$a\" format=\"reference|string|integer|boolean|color|dimension|float|fraction\" />"; done
    echo '</resources>'; } > $W/src/res/values/nocta_attrs.xml
  if $AT b $W/src -o $W/unsigned.apk > $W/log.txt 2>&1; then break; fi
  MISS=$(grep -o "style attribute '[A-Za-z0-9_]*" $W/log.txt | cut -d"'" -f2 | sort -u || true)
  if [ -z "$MISS" ]; then tail -40 $W/log.txt; exit 1; fi
  echo "tambah attr: $MISS"; ATTRS="$ATTRS $MISS"
done
[ -f $W/unsigned.apk ] || { tail -40 $W/log.txt; exit 1; }

# 3b) Tambah dex lobby
python3 -c "import zipfile;z=zipfile.ZipFile('work/unsigned.apk','a',zipfile.ZIP_DEFLATED);z.write('work/dex/classes.dex','classes2.dex');z.close()"

# 4) Align + sign
BT=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
$BT/zipalign -f -p 4 $W/unsigned.apk $W/aligned.apk
$BT/apksigner sign --ks nocta.keystore --ks-pass pass:nocta123 --key-pass pass:nocta123 --out out/NoctaLauncher.apk $W/aligned.apk
ls -la out
