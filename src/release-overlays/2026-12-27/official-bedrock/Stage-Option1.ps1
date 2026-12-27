$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$Audit='D:\project\CE-audit-b1357-261201'
$Prepared=Join-Path $PSScriptRoot 'option1\inputs'
if(Test-Path -LiteralPath $Prepared){throw "inputs already exist; avoid replacing staged files"}
$Items=@(
 @("$Audit\upstream1352.bin",'plugins\[基岩互通]Geyser-Spigot.jar','8F680AA87CD4FB4E8F8369584E32709610B0351CDA5D094D71EC9F05A0C77829'),
 @("$Audit\craft-engine-paper-plugin-26.12.1.jar",'plugins\[自定义内容引擎]craft-engine-paper-plugin-26.12.1.jar','3E222F3A9C1E16CBA98C77B09E905097CFABE98E4648A81FAAAAF9D677D19C60'),
 @("$Audit\craft-engine-geyser-extension-26.12.1.jar",'plugins\Geyser-Spigot\extensions\[自定义内容互通]craft-engine-geyser-extension-26.12.1.jar','C12DC6DF13244B427908552132A1E5BF46A7A08C2C36712B821ECD14432DB5BF'),
 @("$Audit\PapersDelight-1.3.4.jar",'plugins\[农夫乐事]PapersDelight-1.3.4.jar','7112C25F4FB1AF67C1480CBF7CDF5AD3CFBB3E9279EE97E1F99F02D087C7AFBF'),
 @("$PSScriptRoot\out\plugins\[精妙背包]DogBackpacks-1.0.jar",'plugins\[精妙背包]DogBackpacks-1.0.jar','ACA3E8B0B0D07F974AFBD42825E1887A02BF574814BF841CDAD76D8D335B051B'),
 @("$PSScriptRoot\out\plugins\Geyser-Spigot\extensions\[精妙背包]DogBackpacks-Geyser.jar",'plugins\Geyser-Spigot\extensions\[精妙背包]DogBackpacks-Geyser.jar','9FFBB3350730AEA7B4CF81A1E82F85F0943711C72DA796010D5D6EB26D9CB264')
)
$archive="$Audit\[内容包] 农夫乐事 1.3.4.zip"
$archiveSha='600DEB07D77FE3281E83BE7BD6DF1DB758268A2F9350B0DC4A2C86F22D2E404D'
if((Get-FileHash -LiteralPath $archive).Hash -cne $archiveSha){throw 'PapersDelight content ZIP SHA mismatch'}
foreach($row in $Items){if((Get-FileHash -LiteralPath $row[0]).Hash -cne $row[2]){throw "source SHA mismatch: $($row[1])"}}
$farmer=Join-Path $Prepared 'plugins\CraftEngine\resources\farmersdelight'
[IO.Directory]::CreateDirectory($farmer)|Out-Null
$z=[IO.Compression.ZipFile]::OpenRead($archive)
$files=@{}
try{
 foreach($e in $z.Entries){
  if(!$e.Name){continue}
  if($e.FullName -notmatch '^(?:LICENSE|pack\.yml|(?:configuration|resourcepack)/[^:]+)$' -or $e.FullName -match '(^|/)(\.\.|\.)(/|$)|[\\<>|?*]'){throw "unexpected archive member $($e.FullName)"}
  $to=[IO.Path]::GetFullPath([IO.Path]::Combine($farmer,$e.FullName))
  if(!$to.StartsWith($farmer+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase) -or $files.ContainsKey($to)){throw 'untrusted or duplicate archive path'}
  [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($to))|Out-Null
  [IO.Compression.ZipFileExtensions]::ExtractToFile($e,$to,$false)
  $files[$to]=(Get-FileHash -LiteralPath $to).Hash
 }
}finally{$z.Dispose()}
$pack=Get-Content -Raw -LiteralPath (Join-Path $farmer 'pack.yml')
if($pack -notmatch '(?m)^version: 1\.3\.4\s*$' -or $pack -notmatch '(?m)^namespace: farmersdelight\s*$'){throw 'unexpected PapersDelight identity'}
$manifest=foreach($row in $Items){
 $dest=Join-Path $Prepared $row[1];[IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($dest))|Out-Null
 Copy-Item -LiteralPath $row[0] -Destination $dest
 if((Get-FileHash -LiteralPath $dest).Hash -cne $row[2]){throw "copy SHA mismatch: $($row[1])"}
 "$($row[2])  $($row[1])"
}
$manifest|Set-Content "$PSScriptRoot\option1\bundle-sha256.txt"
$files.Keys|Sort-Object|ForEach-Object {"$($files[$_])  $($_.Substring($Prepared.Length+1))"}|Set-Content "$PSScriptRoot\option1\farmersdelight-sha256.txt"
"6 pinned JARs; $($files.Count) PapersDelight contents; no CEDATA generated or copied."
