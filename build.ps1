param(
    [ValidateSet('arm64-v8a', 'x86_64', 'universal')][string]$Abi = 'arm64-v8a',
    [switch]$PlayBundle,
    [string]$UploadKeystore,
    [string]$UploadAlias
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
function Run($exe, [string[]]$arguments) {
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) { throw "$exe failed ($LASTEXITCODE)" }
}
$sdk = $env:ANDROID_HOME
if (!$sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$java = $env:JAVA_HOME
if (!$java) { $java = 'C:\Program Files\Android\Android Studio\jbr' }
$platform = Get-ChildItem "$sdk\platforms" -Filter android.jar -Recurse | Sort-Object FullName -Descending | Select-Object -First 1
$bt = (Get-ChildItem "$sdk\build-tools" -Directory | Sort-Object Name -Descending | Select-Object -First 1).FullName
if (!$platform -or !$bt) { throw 'Install an Android SDK platform and build tools.' }
New-Item -ItemType Directory -Force .build, dist | Out-Null
$root = (Get-Location).Path
$work = Join-Path $root ('.build\apk-' + [guid]::NewGuid())
New-Item -ItemType Directory -Force "$work\classes", "$work\dex", "$work\ort" | Out-Null
$ort = "$root\.build\ort.aar"
$sha = '67397E4A970E75617F765D2015CEAF911917E1D822276CFB5792744E8085CBCE'
if (!(Test-Path $ort)) {
    Run curl.exe @('-fLsS','https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/1.24.3/onnxruntime-android-1.24.3.aar','-o',"$ort.part")
    Move-Item "$ort.part" $ort
}
if ((Get-FileHash $ort -Algorithm SHA256).Hash -ne $sha) { throw 'ONNX Runtime checksum mismatch.' }
Push-Location "$work\ort"
try { Run "$java\bin\jar.exe" @('xf', $ort) } finally { Pop-Location }
$source = "$root\app\src\main"
if ($PlayBundle) {
    $bundletool = "$root\.build\bundletool-1.18.3.jar"
    if (!(Test-Path $bundletool)) {
        Run curl.exe @('-fLsS','https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar','-o',"$bundletool.part")
        Move-Item "$bundletool.part" $bundletool
    }
    if ((Get-FileHash $bundletool -Algorithm SHA256).Hash -ne 'A099CFA1543F55593BC2ED16A70A7C67FE54B1747BB7301F37FDFD6D91028E29') {
        throw 'Bundletool checksum mismatch.'
    }
    if ($UploadKeystore -and (!$UploadAlias -or !(Test-Path -LiteralPath $UploadKeystore))) {
        throw 'Provide the upload keystore path and alias together.'
    }
}
Run "$bt\aapt2.exe" @('compile','--dir',"$source\res",'-o',"$work\resources.zip")
$link = @('link','-I',$platform.FullName,'--manifest',"$source\AndroidManifest.xml",'-A',"$source\assets",'-o',"$work\base.apk","$work\resources.zip")
if ($PlayBundle) { $link += '--proto-format' }
Run "$bt\aapt2.exe" $link
Copy-Item $platform.FullName "$work\android.jar"
$sources = @(Get-ChildItem "$source\java" -Recurse -Filter '*.java' | ForEach-Object FullName)
Run "$java\bin\javac.exe" (@('--release','8','-encoding','UTF-8','-classpath',"$work\android.jar;$work\ort\classes.jar",'-d',"$work\classes") + $sources)
Run "$java\bin\jar.exe" @('cf',"$work\app.jar",'-C',"$work\classes",'.')
$env:JAVA_HOME = $java
Run "$bt\d8.bat" @('--release','--lib',"$work\android.jar",'--min-api','26','--output',"$work\dex","$work\app.jar","$work\ort\classes.jar")
if ($PlayBundle) {
    Run python @("$root\tools\pack_apk.py",$work,'universal','bundle')
    $bundle = "$root\dist\LocalVoiceKeyboard-play-unsigned.aab"
    Run "$java\bin\java.exe" @('-jar',$bundletool,'build-bundle',"--modules=$work\base.zip","--output=$bundle","--config=$root\tools\BundleConfig.json",'--overwrite')
    Run "$java\bin\java.exe" @('-jar',$bundletool,'validate',"--bundle=$bundle")
    if ($UploadKeystore) {
        $signed = "$root\dist\LocalVoiceKeyboard-play.aab"
        Run "$java\bin\jarsigner.exe" @('-keystore',$UploadKeystore,'-signedjar',$signed,$bundle,$UploadAlias)
        Run "$java\bin\jarsigner.exe" @('-verify',$signed)
    }
    return
}
Run python @("$root\tools\pack_apk.py",$work,$Abi)
Run "$bt\zipalign.exe" @('-P','16','-f','4',"$work\packed.apk","$work\aligned.apk")
$key = "$root\.build\debug.keystore"
if (!(Test-Path $key)) {
    Run "$java\bin\keytool.exe" @('-genkeypair','-keystore',$key,'-storepass','android','-keypass','android','-alias','androiddebugkey','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=Local Debug')
}
$apk = "$root\dist\LocalVoiceKeyboard-$Abi.apk"
Run "$bt\apksigner.bat" @('sign','--v4-signing-enabled','false','--ks',$key,'--ks-pass','pass:android','--out',$apk,"$work\aligned.apk")
Run "$bt\apksigner.bat" @('verify','--verbose',$apk)
Run "$bt\zipalign.exe" @('-c','-P','16','4',$apk)


