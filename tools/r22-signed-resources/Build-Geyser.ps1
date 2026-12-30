param(
    [Parameter(Mandatory)][string]$InputJar,
    [Parameter(Mandatory)][string]$GeyserJar,
    [Parameter(Mandatory)][string]$AsmJar,
    [Parameter(Mandatory)][string]$AsmTreeJar,
    [Parameter(Mandatory)][string]$JavaHome,
    [Parameter(Mandatory)][string]$OutputJar
)
$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$InputJar=(Resolve-Path -LiteralPath $InputJar).Path
$GeyserJar=(Resolve-Path -LiteralPath $GeyserJar).Path
$AsmJar=(Resolve-Path -LiteralPath $AsmJar).Path
$AsmTreeJar=(Resolve-Path -LiteralPath $AsmTreeJar).Path
$JavaHome=(Resolve-Path -LiteralPath $JavaHome).Path
$OutputJar=$ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputJar)
if(Test-Path -LiteralPath $OutputJar){throw 'Output must not exist'}
if((Get-FileHash -LiteralPath $InputJar).Hash -ne '87CFED998AB9AF4015FE3A2871099D76ACB890A76380DD61E48DE710F3CD7F3C'){
    throw 'Wrong r22 input extension'
}
$work=Join-Path ([IO.Path]::GetTempPath()) ("dogbackpacks-signed-"+[guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $work|Out-Null
$javac=Join-Path $JavaHome 'bin/javac.exe'
$java=Join-Path $JavaHome 'bin/java.exe'
$jar=Join-Path $JavaHome 'bin/jar.exe'
$cp="$AsmJar;$AsmTreeJar"
& $javac --release 25 -proc:none -cp "$InputJar;$GeyserJar" -d "$work/classes" "$PSScriptRoot/Release.java" "$PSScriptRoot/ApprovedPair.java" "$PSScriptRoot/UnifiedAttachables.java"
& $javac --release 25 -proc:none -cp $cp -d "$work/tools" "$PSScriptRoot/OfferPatch.java"
& $java -cp "$work/tools;$cp" OfferPatch $InputJar "$work/classes"
& $javac --release 25 -proc:none -cp "$work/classes;$InputJar;$GeyserJar" -d "$work/tests" "$PSScriptRoot/ManifestRewriteChecks.java"
& $java -cp "$work/tests;$work/classes;$InputJar;$GeyserJar" cn.bigblackdog.backpacks.unified.ManifestRewriteChecks
Copy-Item -LiteralPath $InputJar -Destination $OutputJar
& $jar --update --file $OutputJar --date=2026-12-29T10:00:00Z -C "$work/classes" cn/bigblackdog/backpacks/unified -C "$work/classes" cn/bigblackdog/backpacks/release/Release.class
Get-FileHash -LiteralPath $OutputJar
Write-Host "Build workspace: $work"
