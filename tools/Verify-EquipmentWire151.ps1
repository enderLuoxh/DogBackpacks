param(
  [Parameter(Mandatory)][string]$JavaHome,
  [Parameter(Mandatory)][string]$BaseJar,
  [ValidatePattern('^[0-9a-fA-F]{64}$')][string]$ExpectedBaseSha='1EF25144E94FD1A4F7C71CE40BCDE6A85F1E1E5961FA68953FF2C09449880DE6',
  [Parameter(Mandatory)][string]$GeyserRuntimeClasspath,
  [Parameter(Mandatory)][string]$AsmClasspath,
  [Parameter(Mandatory)][string]$Output,
  [switch]$Bedrock2259
)
$ErrorActionPreference='Stop'
$repo=Split-Path -Parent $PSScriptRoot
$base=(Resolve-Path -LiteralPath $BaseJar).Path
$out=[IO.Path]::GetFullPath($Output)
if ((Get-FileHash -LiteralPath $base).Hash -ne $ExpectedBaseSha -or (Test-Path -LiteralPath $out)) {
    throw 'Provide a Geyser artifact matching the expected offline digest and a fresh output directory'
}
New-Item -ItemType Directory -Path "$out/classes","$out/fixture" -Force | Out-Null
function Invoke-Offline([string]$bin,[string[]]$cli){
    $file=Join-Path $out 'argv.txt'
    $cli | ForEach-Object {'"'+$_.Replace('\','/')+'"'} | Set-Content -LiteralPath $file -Encoding UTF8
    & (Join-Path $JavaHome "bin/$bin.exe") "@$file"
    if($LASTEXITCODE){throw "$bin returned $LASTEXITCODE"}
}
$cp="$base;$GeyserRuntimeClasspath;$AsmClasspath"
Invoke-Offline javac @('--release','25','-proc:none','-encoding','UTF-8','-cp',$cp,'-d',"$out/classes","$repo/src/test/bedrock/EquipmentWire151Checks.java")
Push-Location "$out/fixture"
try {
    $verifyArgs=@("-Djava.io.tmpdir=$out",'-Xverify:all','-cp',"$out/classes;$cp",'org.geysermc.geyser.translator.inventory.EquipmentWire151Checks')
    if($Bedrock2259){$verifyArgs += '--bedrock2259'}
    Invoke-Offline java $verifyArgs
} finally {Pop-Location}
