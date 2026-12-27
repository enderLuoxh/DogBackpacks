param([Parameter(Mandatory)][string]$CeData)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$previous='D:\project\DogBackpacks-OfficialOnly-Astra62-20261226\ground-ce26121-20261226\fresh-extension\DogBackpacks.mcpack'
$old='D:\project\CE-audit-b1357-261201\upstream1352.bin'
if((Get-FileHash -LiteralPath $old).Hash -ne '8F680AA87CD4FB4E8F8369584E32709610B0351CDA5D094D71EC9F05A0C77829'){throw 'not the exact official Geyser jar'}
& (Join-Path $PSScriptRoot Verify-WearCedata.ps1) -CeData $CeData
& (Join-Path $root 'gui-recovery-20261226\Verify-GeneratedGui.ps1') -CeData $CeData
$out=Join-Path $PSScriptRoot 'reviewed-native-pack'
[void][IO.Directory]::CreateDirectory("$out\classes")
$ce=[IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $CeData).Path)
try {
 $ms=[IO.MemoryStream]::new();$f=$ce.GetEntry('client.mcpack').Open();try{$f.CopyTo($ms)}finally{$f.Dispose()}
 $pin=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($ms.ToArray()))
 $f=[IO.StreamReader]::new($ce.GetEntry('craftengine/client.sha256').Open());try{if($f.ReadToEnd().Trim() -ne $pin){throw 'client cache integrity mismatch'}} finally{$f.Dispose()}
}finally{$ce.Dispose()}
py -3 (Join-Path $PSScriptRoot 'BuildNativeWear.py') $CeData $previous "$out\DogBackpacks.mcpack"
if($LASTEXITCODE){throw 'no fully evidenced native body / current hand composition; not installing'}
[IO.File]::WriteAllText("$out\pack.sha256",(Get-FileHash -LiteralPath "$out\DogBackpacks.mcpack").Hash)
$source=[IO.File]::ReadAllText("$root\Unified.java")
$known=[regex]::new('(?m)^ static final String KNOWN_BASE="[0-9A-F]{64}";$')
if($known.Matches($source).Count -ne 1 -or $source.Contains('return queued&&!ordinary')) {throw 'bad source: this requires original per-viewer mutually exclusive path'}
$source=$known.Replace($source,' static final String KNOWN_BASE="'+$pin+'";',1)
[IO.File]::WriteAllText("$out\Unified.java",$source,[Text.UTF8Encoding]::new($false))
& 'D:\Java\25\bin\javac.exe' --release 21 -encoding UTF-8 -proc:none -cp $old -d "$out\classes" "$out\Unified.java"
if($LASTEXITCODE){throw 'single extension compile failed'}
$jar=Join-Path $out '[精妙背包]DogBackpacks-Geyser.jar'
& 'D:\Java\25\bin\jar.exe' --create --file $jar --date=2026-12-26T00:00:00Z -C $root extension.yml -C "$out\classes" cn -C $out DogBackpacks.mcpack -C $out pack.sha256
if($LASTEXITCODE){throw 'single extension packaging failed'}
& 'D:\Java\25\bin\java.exe' -Xverify:all -cp "$jar;$root\build\test;$old" cn.bigblackdog.backpacks.unified.Check
if($LASTEXITCODE){throw 'appearance checks failed'}
"Native packet gate checks exact CE resource hash $pin and needs initialized recipient; on true only that viewer suppresses own Paper fallback."
(Get-FileHash -LiteralPath $jar).Hash
