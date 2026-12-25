set -e
export JAVA_HOME=$HOME/workspace/tools/amazon-corretto-17.0.21.1.2-linux-x64
export PATH=$JAVA_HOME/bin:$PATH
BT=$HOME/workspace/tools/android-sdk/build-tools/34.0.0
AJAR=$HOME/workspace/tools/android-sdk/platforms/android-34/android.jar
APP=$HOME/workspace/chat-archive/android/app/src/main
WORK=/tmp/apkbuild; rm -rf $WORK; mkdir -p $WORK/gen $WORK/classes
cp ~/workspace/chat-archive/index.html $APP/assets/index.html
sed -e 's|<manifest |<manifest package="com.edri3i.chatarchive" android:versionCode=\"7\" android:versionName=\"1.6\" |' -e 's|</manifest>|<uses-sdk android:minSdkVersion="24" android:targetSdkVersion="34" /></manifest>|' $APP/AndroidManifest.xml > $WORK/AndroidManifest.xml
$BT/aapt2 compile --dir $APP/res -o $WORK/compiled.zip
$BT/aapt2 link -I $AJAR --manifest $WORK/AndroidManifest.xml -A $APP/assets --java $WORK/gen -o $WORK/unsigned.apk $WORK/compiled.zip
javac -encoding UTF-8 -cp $AJAR -d $WORK/classes $(find $APP/java -name '*.java') $(find $WORK/gen -name '*.java' 2>/dev/null) 2>/dev/null
$BT/d8 --lib $AJAR --output $WORK $(find $WORK/classes -name '*.class')
cd $WORK && zip -q unsigned.apk classes.dex
$BT/zipalign -f -p 4 unsigned.apk aligned.apk
$BT/apksigner sign --ks ~/.android/debug.keystore --ks-pass pass:android --key-pass pass:android --out ~/workspace/chat-archive/chat-archive.apk aligned.apk
rm -f $APP/assets/index.html
$BT/apksigner verify ~/workspace/chat-archive/chat-archive.apk && echo "APK signature OK"
$BT/aapt2 dump badging ~/workspace/chat-archive/chat-archive.apk | grep -E "package:|sdkVersion|targetSdk"
ls -lh ~/workspace/chat-archive/chat-archive.apk
