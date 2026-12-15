$ErrorActionPreference='Stop'
$base="$PSScriptRoot\app\src\main\java\kr\smsm\goyo"
$out="$PSScriptRoot\build\core-tests"
New-Item -ItemType Directory -Force -Path $out | Out-Null
& javac -encoding UTF-8 -d $out "$base\LinkStatus.java" "$base\Transport.java" "$base\Pairing.java" "$base\Shutter.java" "$PSScriptRoot\CoreTest.java"
if($LASTEXITCODE -ne 0){throw "Compilation failed"}
& java -cp $out kr.smsm.goyo.CoreTest
if($LASTEXITCODE -ne 0){throw "Tests failed"}
