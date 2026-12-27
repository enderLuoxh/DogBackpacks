# Source-only check on exact r13 components: makes no JAR and never uses a live player or world folder.
$ErrorActionPreference='Stop'
$repo=(Resolve-Path "$PSScriptRoot\..\..\..").Path
$q="$repo\artifacts\v159-settings-stand-qa-20261225"
$s='D:\project\PaperGeyserSurvival'
$p="$q\r13\Paper-r13-offline.jar"
if ((Get-FileHash $p).Hash -ne '9CB9E7D0A7A20B2A37E8D6952790D47685808A2DB08F66CD276C9919581FD1FB'){ throw 'r13 input mismatch' }
$z=[IO.Compression.ZipFile]::OpenRead("$s\paper.jar")
try {
    $rd=[IO.StreamReader]::new($z.GetEntry('META-INF/libraries.list').Open())
    $libs=$rd.ReadToEnd().Trim().Split([char]10) | ForEach-Object {"$s\libraries\"+$_.Trim().Split([char]9)[-1]}
    $rd.Dispose()
} finally {$z.Dispose()}
$war=@(Get-ChildItem "$s\plugins" -Filter '*Warzone*.jar'|Where-Object {(Get-FileHash -LiteralPath $_.FullName).Hash -eq '3ADFD257229E4534807BD62386F873412339A3F3DBC4044D42DBEDEE8D488469'})
if($war.Count -ne 1){throw 'exact local Warzone API missing'}
$auth=@(Get-ChildItem "$s\plugins" -Filter '*AuthMe*.jar'|Where-Object {(Get-FileHash -LiteralPath $_.FullName).Hash -eq '7704335E9E73A634D9D926344F77897F4C74F78F82453A59F5AA0F8D2722450A'})
if($auth.Count -ne 1){throw 'exact local AuthMe API missing'}
$cp="$($auth[0].FullName);$($war[0].FullName);$p;$s\versions\26.3\paper-26.3.jar;"+($libs -join ';')
$out="$q\native-boundary-$(Get-Date -Format yyyyMMddHHmmssfff)"
New-Item -ItemType Directory "$out\classes","$out\fixture" | Out-Null
$jdk='D:\Java\25\bin'
Push-Location $out
try {
& "$jdk\java.exe" "$PSScriptRoot\WirePrinterSource.java" "$repo\src\printer\server\src\main\java\cn\bigblackdog\backpacks\integration\PrinterMaterialBridge.java" "$out\PrinterMaterialBridge.java"
if($LASTEXITCODE){throw 'printer source mismatch'}
& "$jdk\javac.exe" -proc:none -encoding UTF-8 -cp $cp -d classes "$repo\src\paper\cn\bigblackdog\backpacks\integration\InventoryCommit.java" "$PSScriptRoot\WireNativeHopper.java" "$PSScriptRoot\NativeHopperBoundary.java" "$PSScriptRoot\Conservation.java" "$PSScriptRoot\Bench.java" "$PSScriptRoot\CrossPath.java" "$PSScriptRoot\LegacyBoundaryChecks.java" "$PSScriptRoot\NativePlayerCutChecks.java" "$PSScriptRoot\LegacySnapshotAdmission.java" "$PSScriptRoot\FirstUseReferences.java" "$PSScriptRoot\NativeCuts.java" "$PSScriptRoot\PendingRecoveryChecks.java" "$PSScriptRoot\FirstUseChecks.java" "$PSScriptRoot\ReferencedRoot.java" "$PSScriptRoot\ArmorRefHooks.java" "$PSScriptRoot\WireNativeReferences.java" "$PSScriptRoot\WireNativeRange.java" "$PSScriptRoot\NativeRangeBoundary.java" "$PSScriptRoot\RangeBoundaryChecks.java" "$out\PrinterMaterialBridge.java" "$PSScriptRoot\PrinterNativeChecks.java" "$repo\src\test\paper\public-beta\TrimPaper150Checks.java" "$PSScriptRoot\NativeBoundaryChecks.java"
if($LASTEXITCODE){throw 'compile failed'}
& "$jdk\java.exe" -cp "classes;$cp" WireNativeHopper $p classes
if($LASTEXITCODE){throw 'hook mismatch'}
& "$jdk\java.exe" -cp "classes;$cp" WireNativeReferences $p classes
if($LASTEXITCODE){throw 'reference hook mismatch'}
& "$jdk\java.exe" -cp "classes;$cp" WireNativeRange $p classes
if($LASTEXITCODE){throw 'range hook mismatch'}
foreach($phase in 'prepare','resume','reopen') {
    & "$jdk\java.exe" -Xverify:all -Xmx800m -cp "classes;$cp" cn.bigblackdog.backpacks.integration.NativeBoundaryChecks $phase "$out\fixture" 2>&1 | Tee-Object "$phase.log"
    if($LASTEXITCODE -or !(Select-String "$phase.log" -Pattern "PASS $phase checks=" -Quiet)){throw "phase $phase failed: $out"}
}
"Verified: $out"
} finally {Pop-Location}
