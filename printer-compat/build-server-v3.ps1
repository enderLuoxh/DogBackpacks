param(
  [Parameter(Mandatory)][string]$ServerRoot,
  [Parameter(Mandatory)][string]$BaselineJar,
  [string]$JavaRoot="D:\Java\25",
  [string]$LauncherLibraries="D:\Axolotl_MC_Data\meta\libraries"
)
$ErrorActionPreference="Stop"
Set-Location -LiteralPath $PSScriptRoot
$baseline=(Resolve-Path -LiteralPath $BaselineJar).Path
$java=Join-Path $JavaRoot "bin\java.exe"
$javac=Join-Path $JavaRoot "bin\javac.exe"
$jar=Join-Path $JavaRoot "bin\jar.exe"
function Pin([string]$Path,[string]$Hash,[string]$Algorithm="SHA256"){
  if((Get-FileHash -LiteralPath $Path -Algorithm $Algorithm).Hash -ne $Hash){throw "Input does not match pin: $Path"}
  return $Path
}
$null=Pin $baseline 81008A6DC8ABD874F70E8E919582EC5B9A8DD2AC1C490E3D3739A00F395D7A27
$warzone=@(Get-ChildItem -LiteralPath "$ServerRoot\plugins" -File -Filter "*DogWarzone.jar")
$authme=@(Get-ChildItem -LiteralPath "$ServerRoot\plugins" -File -Filter "*AuthMe.jar")
if($warzone.Count -ne 1 -or $authme.Count -ne 1){throw "Expected one installed DogWarzone/API and AuthMe/API each"}
$warzone=Pin $warzone[0].FullName 4F9E8D1AADEE7834570AEA0B6CD1405D4BCCF8CC854F0CAA2ACE780F3D0C746C
$authme=Pin $authme[0].FullName 7704335E9E73A634D9D926344F77897F4C74F78F82453A59F5AA0F8D2722450A
Add-Type -AssemblyName System.IO.Compression.FileSystem
function ReadEntry([IO.Compression.ZipArchive]$Zip,[string]$Name){
  $sr=[IO.StreamReader]::new($Zip.GetEntry($Name).Open())
  try{$sr.ReadToEnd()}finally{$sr.Dispose()}
}
$zip=[IO.Compression.ZipFile]::OpenRead("$ServerRoot\paper.jar")
try{
  $lines=(ReadEntry $zip "META-INF/libraries.list") -split "\r?\n" | Where-Object {$_.Trim()}
  $version=@((ReadEntry $zip "META-INF/versions.list") -split "\r?\n" | Where-Object {$_.Trim()})
}finally{$zip.Dispose()}
function PinnedListEntry([string]$Line,[string]$Root){
  $parts=$Line.Split([char]9)
  if($parts.Count -ne 3){throw "Malformed Paper library list"}
  $rootPath=[IO.Path]::GetFullPath($Root).TrimEnd("\")+"\"
  $p=[IO.Path]::GetFullPath((Join-Path $rootPath $parts[2]))
  if(!$p.StartsWith($rootPath,[StringComparison]::OrdinalIgnoreCase)){throw "Paper library path escaped"}
  Pin $p $parts[0]
}
$libs=@($lines | ForEach-Object {PinnedListEntry $_ "$ServerRoot\libraries"})
if($version.Count -ne 1 -or $version[0].Split([char]9)[1] -ne "26.3"){throw "Expected Paper 26.3"}
$paper=PinnedListEntry $version[0] "$ServerRoot\versions"
$asm=@($libs | Where-Object {$_ -match "\\asm\\\d[^\\]*\\asm-[\d.]+\.jar$"})
if($asm.Count -ne 1){throw "Expected one pinned ASM runtime"}
$build=Join-Path $PSScriptRoot ("build\"+[guid]::NewGuid().ToString("N"))
$serverOut="$build\server";$clientOut="$build\client";$toolOut="$build\tools";$testOut="$build\tests"
New-Item -ItemType Directory -Path $serverOut,$clientOut,$toolOut,$testOut -Force | Out-Null
function Quote([string]$s){'"'+$s.Replace('\','/')+'"'}
function ArgFile([string]$name,[string[]]$argsList){
  $p="$build\$name.args"
  [IO.File]::WriteAllLines($p,$argsList)
  "@$p"
}
function Compile([string]$name,[string[]]$path,[string]$output,[string]$sources){
  $files=@(Get-ChildItem -LiteralPath $sources -File -Recurse -Filter '*.java' | Sort-Object FullName | ForEach-Object {Quote $_.FullName})
  if(!$files.Count){throw "No sources for $name"}
  $arg=ArgFile $name (@('--release','25','-proc:none','-encoding','UTF-8','-classpath',(Quote ($path -join ';')),'-d',(Quote $output))+$files)
  & $javac $arg
  if($LASTEXITCODE){throw "$name compile failed"}
}
$serverCp=@($baseline,$paper,$warzone,$authme)+$libs
Compile server $serverCp $serverOut "$PSScriptRoot\server\src\main\java"
Compile tests (@($serverOut)+$serverCp) $testOut "$PSScriptRoot\server\src\test\java"
$serverJar=Join-Path $build 'DogBackpacks-125-PRINTER-AUDIT-V3-OFFLINE.jar'
Copy-Item -LiteralPath $baseline -Destination $serverJar
$relRoot=[IO.Path]::GetFullPath($serverOut)
$changes=@{}
foreach($file in Get-ChildItem -LiteralPath $serverOut -Recurse -File){
  $rel=[IO.Path]::GetRelativePath($relRoot,$file.FullName).Replace('\','/')
  if($rel -notmatch '^cn/bigblackdog/backpacks/integration/PrinterMaterialBridge(\$[A-Za-z]+)?\.class$'){throw "Unapproved overlay entry $rel"}
  $changes[$rel]=$file.FullName
}
if($changes.Count -lt 3){throw "Missing bridge classes"}
$zip=[IO.Compression.ZipFile]::Open($serverJar,[IO.Compression.ZipArchiveMode]::Update)
try{
  foreach($e in ($changes.Keys | Sort-Object)){
    $old=$zip.GetEntry($e)
    if($old){$old.Delete()}
    $created=[IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$changes[$e],$e,[IO.Compression.CompressionLevel]::Optimal)
    $created.LastWriteTime=[DateTimeOffset]::Parse('2026-12-23T00:00:00Z')
  }
}finally{$zip.Dispose()}
function EntryHash($entry){
  $s=$entry.Open()
  try{[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($s))}finally{$s.Dispose()}
}
$before=[IO.Compression.ZipFile]::OpenRead($baseline)
$after=[IO.Compression.ZipFile]::OpenRead($serverJar)
try{
  foreach($e in $before.Entries){
    if($changes.ContainsKey($e.FullName)){continue}
    $other=$after.GetEntry($e.FullName)
    if(!$other -or (EntryHash $e) -ne (EntryHash $other)){throw "Unrelated server entry changed: $($e.FullName)"}
  }
  foreach($e in $after.Entries){
    if(!$changes.ContainsKey($e.FullName)-and !$before.GetEntry($e.FullName)){throw "Unapproved new server entry: $($e.FullName)"}
  }
}finally{$after.Dispose();$before.Dispose()}
$testRun=ArgFile verify @('-Xverify:all','--enable-native-access=ALL-UNNAMED','-Xmx768m','-cp',(Quote ((@($testOut,$serverJar)+$serverCp) -join ';')),'cn.bigblackdog.backpacks.integration.PrinterChecks')
& $java $testRun
if($LASTEXITCODE){throw "Offline Paper verification failed"}

$dist=Join-Path $PSScriptRoot 'dist/server'
New-Item -ItemType Directory -Force $dist | Out-Null
Copy-Item -LiteralPath $serverJar -Destination $dist -Force
Get-FileHash -LiteralPath (Join-Path $dist (Split-Path $serverJar -Leaf))
