$ErrorActionPreference='Stop'
$here=$PSScriptRoot
$sdk=$env:ANDROID_HOME
if(!$sdk){$sdk="$env:LOCALAPPDATA\Android\Sdk"}
$bt="$sdk\build-tools\37.0.0"
$android="$sdk\platforms\android-37.0\android.jar"
if (!(Test-Path -LiteralPath $android)) {$android="$sdk\platforms\android-37\android.jar"}
$main="$here\app\src\main"
$out="$here\build\manual"
$key="$out\goyo-local.p12"
if(!$env:GOYO_LOCAL_STORE_PASSWORD){throw "Set GOYO_LOCAL_STORE_PASSWORD to your own development keystore password first."}
if (!(Test-Path -LiteralPath $android)) {throw 'Install SDK platform 37 first.'}
function Assert-ToolSuccess($phase){if($LASTEXITCODE -ne 0){throw "Failed during $phase"}}
New-Item -ItemType Directory -Force -Path "$out\gen","$out\classes","$out\dex" | Out-Null
$xml=[IO.File]::ReadAllText("$main\AndroidManifest.xml").Replace('<manifest ','<manifest package="kr.smsm.goyo" android:versionName="0.1.2" android:versionCode="3" ')
[IO.File]::WriteAllText("$out\AndroidManifest.xml",$xml)
& "$bt\aapt2.exe" compile --dir "$main\res" -o "$out\resources.zip"
Assert-ToolSuccess 'aapt2 compile'
& "$bt\aapt2.exe" link -I $android --manifest "$out\AndroidManifest.xml" --min-sdk-version 31 --target-sdk-version 37 --java "$out\gen" -o "$out\resources.apk" "$out\resources.zip"
Assert-ToolSuccess 'aapt2 link'
$source=Get-ChildItem -Path "$main\java","$out\gen","$here\app\src\local\java" -File -Recurse -Filter '*.java'
& javac -encoding UTF-8 -source 17 -target 17 -classpath $android -d "$out\classes" $source.FullName
Assert-ToolSuccess 'javac'
& jar cf "$out\main.jar" -C "$out\classes" .
Assert-ToolSuccess 'jar'
& java -Xmx1024m -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 31 --lib $android --release --output "$out\dex" "$out\main.jar"
Assert-ToolSuccess 'D8'
Copy-Item -LiteralPath "$out\resources.apk" -Destination "$out\unsigned.apk" -Force
& jar uf "$out\unsigned.apk" -C "$out\dex" classes.dex
Assert-ToolSuccess 'dex packaging'
& "$bt\zipalign.exe" -f -p 4 "$out\unsigned.apk" "$out\aligned.apk"
Assert-ToolSuccess 'zipalign'
if(!(Test-Path -LiteralPath $key)) {
    & keytool -genkeypair -noprompt -storetype PKCS12 -keystore $key -storepass:env GOYO_LOCAL_STORE_PASSWORD -alias goyo-test -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=SMSM'
    Assert-ToolSuccess 'development key'
}
$apk="$out\Goyo-0.1.2.apk"
& java -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-key-alias goyo-test --ks-pass env:GOYO_LOCAL_STORE_PASSWORD --v4-signing-enabled false --out $apk "$out\aligned.apk"
Assert-ToolSuccess 'apksigner'
& java -jar "$bt\lib\apksigner.jar" verify --verbose --print-certs $apk
Assert-ToolSuccess 'signing verification'
& "$bt\zipalign.exe" -c 4 $apk
Assert-ToolSuccess 'zip verification'
Get-FileHash -Algorithm SHA256 -LiteralPath $apk
