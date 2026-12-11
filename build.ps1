$ErrorActionPreference = 'Stop'
$taskRoot = $PSScriptRoot
$taskJava = $env:JAVA_HOME
$taskBuildTools = if ($env:VEYLO_BUILD_TOOLS) { $env:VEYLO_BUILD_TOOLS } else { Join-Path $env:ANDROID_HOME 'build-tools/34.0.0' }
$taskAndroidJar = if ($env:VEYLO_ANDROID_JAR) { $env:VEYLO_ANDROID_JAR } else { Join-Path $env:ANDROID_HOME 'platforms/android-34/android.jar' }
$env:JAVA_HOME = $taskJava
$env:Path = "$taskJava/bin;$env:Path"
$taskBuild = Join-Path $taskRoot ('build-local/' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
foreach ($taskDir in @('gen','classes','dex')) {
    New-Item -ItemType Directory -Force -Path (Join-Path $taskBuild $taskDir) | Out-Null
}
function Invoke-BuildTool {
    param([string]$Executable, [string[]]$Arguments)
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Build failed: $Executable ($LASTEXITCODE)" }
}
Push-Location $taskRoot
try {
    Invoke-BuildTool "$taskBuildTools/aapt2.exe" @('compile','--dir','res','-o',"$taskBuild/res.zip")
    Invoke-BuildTool "$taskBuildTools/aapt2.exe" @('link','-o',"$taskBuild/unsigned.apk",'-I',$taskAndroidJar,
        '--manifest','AndroidManifest.xml','-A','assets','--java',"$taskBuild/gen",'--min-sdk-version','26',
        '--target-sdk-version','34','--version-code','2','--version-name','1.0.0-beta.2',"$taskBuild/res.zip")
    $taskSources = @(Get-ChildItem -LiteralPath "$taskRoot/src","$taskBuild/gen" -Filter '*.java' -Recurse |
        ForEach-Object { '"' + $_.FullName.Replace('\','/') + '"' })
    $taskSources | Set-Content -LiteralPath "$taskBuild/sources.txt" -Encoding ascii
    Invoke-BuildTool "$taskJava/bin/javac.exe" @('-encoding','UTF-8','--release','11','-classpath',$taskAndroidJar,
        '-d',"$taskBuild/classes",("@" + "$taskBuild/sources.txt"))
    Invoke-BuildTool "$taskJava/bin/jar.exe" @('--create','--file',"$taskBuild/classes.jar",'-C',"$taskBuild/classes",'.')
    Invoke-BuildTool "$taskBuildTools/d8.bat" @('--release','--min-api','26','--lib',$taskAndroidJar,
        '--output',"$taskBuild/dex", "$taskBuild/classes.jar")
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $taskZip = [IO.Compression.ZipFile]::Open("$taskBuild/unsigned.apk",[IO.Compression.ZipArchiveMode]::Update)
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($taskZip,"$taskBuild/dex/classes.dex",'classes.dex') | Out-Null
        # aapt2 on Windows can store asset paths with backslashes (assets/fonts\x.ttf), which Android
        # cannot open; rewrite them with forward slashes.
        foreach ($taskEntry in @($taskZip.Entries | Where-Object { $_.FullName.Contains('\') })) {
            $taskName = $taskEntry.FullName.Replace('\','/')
            $taskTmp = Join-Path $taskBuild ('asset-' + [IO.Path]::GetRandomFileName())
            [IO.Compression.ZipFileExtensions]::ExtractToFile($taskEntry, $taskTmp, $true)
            $taskEntry.Delete()
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($taskZip, $taskTmp, $taskName) | Out-Null
            Remove-Item -LiteralPath $taskTmp
        }
    } finally { $taskZip.Dispose() }
    Invoke-BuildTool "$taskBuildTools/zipalign.exe" @('-f','4',"$taskBuild/unsigned.apk","$taskBuild/aligned.apk")
    if (!$env:RELEASE_KEYSTORE -or !$env:RELEASE_KEYSTORE_PASS -or !$env:RELEASE_KEY_ALIAS) {
        throw 'Set RELEASE_KEYSTORE, RELEASE_KEY_ALIAS and RELEASE_KEYSTORE_PASS to sign the APK.'
    }
    Invoke-BuildTool "$taskBuildTools/apksigner.bat" @('sign','--ks',$env:RELEASE_KEYSTORE,'--ks-pass','env:RELEASE_KEYSTORE_PASS',
        '--ks-key-alias',$env:RELEASE_KEY_ALIAS,'--out',"$taskBuild/Veylo.apk","$taskBuild/aligned.apk")
    Invoke-BuildTool "$taskBuildTools/apksigner.bat" @('verify',"$taskBuild/Veylo.apk")
    Set-Content -LiteralPath "$taskRoot/latest-build.txt" -Value "$taskBuild/Veylo.apk"
    Write-Output "Built and signature-verified: $taskBuild/Veylo.apk"
} finally { Pop-Location }
