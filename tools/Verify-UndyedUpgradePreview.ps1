param(
 [Parameter(Mandatory)][string]$JavaHome,
 [Parameter(Mandatory)][string]$BaseJar,
 [ValidatePattern('^[0-9a-fA-F]{64}$')][string]$ExpectedBaseSha='6993B3428D75E0D72FB92B80B1ADD29C46CF0030531FA0A75A3DA8C7E0665CB2',
 [Parameter(Mandatory)][string]$GeyserRuntimeClasspath,
 [Parameter(Mandatory)][string]$AsmClasspath,
 [Parameter(Mandatory)][string]$Output
)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
$base=(Resolve-Path -LiteralPath $BaseJar).Path
$out=[IO.Path]::GetFullPath($Output)
if ((Get-FileHash -LiteralPath $base).Hash -ne $ExpectedBaseSha -or (Test-Path -LiteralPath $out)) {
    throw 'Expected exact paired 6993 Geyser and a new offline output directory'
}
New-Item -ItemType Directory -Path $out,"$out/classes","$out/tests" -Force | Out-Null
function Invoke-Tool([string]$bin, [string[]]$cli) {
    $argsFile=Join-Path $out 'argv.txt'
    $cli | ForEach-Object { '"'+$_.Replace('\','/')+'"' } | Set-Content -LiteralPath $argsFile -Encoding utf8
    & (Join-Path $JavaHome "bin/$bin.exe") "@$argsFile"
    if ($LASTEXITCODE) { throw "$bin exited with $LASTEXITCODE" }
}
$package='org/geysermc/geyser/inventory/recipe'
$testRoot="$repo/src/test/bedrock"
$source="$repo/src/bedrock/java/$package/DogBackpackFusionPreview.java"
$releaseFixture="$repo/src/bedrock/release149/tests/source/$package/OfflineFusionPreviewChecks.java"
Invoke-Tool javac @('-encoding','UTF-8','-cp',"$base;$GeyserRuntimeClasspath",'-d',"$out/classes",$source)
Invoke-Tool javac @('-encoding','UTF-8','-cp',"$base;$GeyserRuntimeClasspath",'-d',"$out/tests",$releaseFixture,"$testRoot/DyePreviewChecks.java","$testRoot/UndyedUpgradePreviewChecks.java")
Invoke-Tool java @('-cp',$AsmClasspath,"$testRoot/StageRecipeFixture.java",$base,"$out/fixture")
Add-Type -AssemblyName System.IO.Compression.FileSystem
function EntryHash($e){$s=$e.Open();try {[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($s))} finally {$s.Dispose()}}
$jar="$out/Geyser-6993-UndyedUpgradePreview-OFFLINE.jar"
Copy-Item -LiteralPath $base -Destination $jar
$key="$package/DogBackpackFusionPreview.class"
$zip=[IO.Compression.ZipFile]::Open($jar,[IO.Compression.ZipArchiveMode]::Update)
try {
    $e=$zip.GetEntry($key)
    if (!$e -or (EntryHash $e) -ne '94E81BF280677C71ED109A473764C1F0392CA5ADA0BF9D50D0325C96D3E620BB') { throw 'Preview class preimage mismatch' }
    $stamp=$e.LastWriteTime; $e.Delete()
    $r=$zip.CreateEntry($key,[IO.Compression.CompressionLevel]::Optimal)
    $r.LastWriteTime=$stamp
    $s=$r.Open();try {$s.Write([IO.File]::ReadAllBytes("$out/classes/$key"))} finally {$s.Dispose()}
} finally {$zip.Dispose()}
$old=[IO.Compression.ZipFile]::OpenRead($base)
$new=[IO.Compression.ZipFile]::OpenRead($jar)
try {
    if ($old.Entries.Count -ne $new.Entries.Count) { throw 'Entry count changed' }
    $diff=@(foreach($e in $old.Entries){$f=$new.GetEntry($e.FullName); if(!$f){throw "Entry lost: $($e.FullName)"}; if((EntryHash $e) -ne (EntryHash $f)){$e.FullName}})
    if ($diff.Count -ne 1 -or $diff[0] -cne $key) { throw "Unexpected changes: $diff" }
} finally {$old.Dispose();$new.Dispose()}
$name='org.geysermc.geyser.inventory.recipe.UndyedUpgradePreviewChecks'
Invoke-Tool java @('-Xverify:all','-cp',"$out/fixture;$out/tests;$base;$GeyserRuntimeClasspath",$name,'--baseline')
Invoke-Tool java @('-Xverify:all','-cp',"$out/fixture;$out/tests;$jar;$GeyserRuntimeClasspath",$name)
Get-FileHash -LiteralPath $jar