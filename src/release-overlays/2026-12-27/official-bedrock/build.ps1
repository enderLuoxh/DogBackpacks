$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
[Console]::OutputEncoding=[Text.Encoding]::UTF8
[Console]::InputEncoding=[Text.Encoding]::UTF8
$A='D:\project\CE-audit-b1357-261201'
$S='D:\project\PaperGeyserSurvival'
$G="$A\upstream1352.bin"
$G2="$A\Geyser-Spigot.jar"
$P='D:\project\DogBackpacks-1.0\artifacts\production-r14-paired-20261226\dye-settings-pair-zh-20261226\plugins\[精妙背包]DogBackpacks-1.0.jar'
$env:PATH="D:\Java\25\bin;"+$env:PATH
function Check {if($LASTEXITCODE -ne 0){throw "native exit $LASTEXITCODE"}}
foreach($row in Get-Content inputs.sha256){if((Get-FileHash -LiteralPath $row.Substring(66)).Hash -ne $row.Substring(0,64)){throw 'input hash mismatch'}}
foreach($d in @('build/ext','build/paper','out/plugins/Geyser-Spigot/extensions')){[IO.Directory]::CreateDirectory((Join-Path $PSScriptRoot $d))|Out-Null}
$pack=[IO.Compression.ZipFile]::OpenRead("$A\BigDog-Bedrock-Common-1.0.mcpack")
$CE=[IO.Compression.ZipFile]::OpenRead("$A\craftengine.cedata")
$baseStream=[IO.MemoryStream]::new()
$CE.GetEntry('client.mcpack').Open().CopyTo($baseStream)
$base=[IO.Compression.ZipArchive]::new($baseStream)
$dest="$PSScriptRoot\build\DogBackpacks.mcpack"
$buffer=[IO.MemoryStream]::new()
$out=[IO.Compression.ZipArchive]::new($buffer,[IO.Compression.ZipArchiveMode]::Create,$true)
function Json($archive,$p){([IO.StreamReader]::new($archive.GetEntry($p).Open())).ReadToEnd()|ConvertFrom-Json -AsHashtable}
function Eq($a,$b){return (ConvertTo-Json -Depth 100 -Compress -InputObject $a) -ceq (ConvertTo-Json -Depth 100 -Compress -InputObject $b)}
function Entry($p){$e=$out.CreateEntry($p,[IO.Compression.CompressionLevel]::Optimal);$e.LastWriteTime=[DateTimeOffset]'2026-12-26T00:00:00Z';$e.Open()}
$paths=Get-Content resource-plan.txt | Where-Object {$_ -match '^dbpnativemodel |^dbpnativeordinary |^dbpordinaryshell |^dbpnativefused '}
$report=@()
try {
 $manifest='{"format_version":2,"header":{"name":"DogBackpacks","description":"DogBackpacks standalone wear resources","uuid":"3c944b4f-2d48-44bb-bdf8-a4a1b43ca05b","version":[1,0,1],"min_engine_version":[1,21,0]},"modules":[{"type":"resources","uuid":"73e6733e-7bfb-4cd6-8800-23e46d67b151","version":[1,0,1]}]}'
 $to=Entry 'manifest.json';$to.Write([Text.Encoding]::UTF8.GetBytes($manifest));$to.Close()
 $seen=@{}
 foreach($row in $paths){
  $id,$crc,$path=$row -split ' ',3
  if($seen.ContainsKey($path) -or $path -match '(^/|\.\.|^entity/|^animations/|^render_controllers/dbporiginal/)'){throw "invalid or common scope: $path"}
  $seen[$path]=1
  $source=$pack.GetEntry($path);if(!$source -or "$($source.Crc32)" -ne $crc){throw "source digest mismatch $path"}
  $match=$base.GetEntry($path);$status='add'
  if($match){
   if($path -notmatch '^attachables/ce/external/[a-f0-9-]{36}\.attachable\.json$'){throw "unexpected CraftEngine overlap: $path"}
   $x=(Json $base $path)['minecraft:attachable'].description;$y=(Json $pack $path)['minecraft:attachable'].description
   if($x.identifier -cne $y.identifier -or @($x.geometry.Keys|? {$_ -like 'native_back_*'}).Count -ne 3){throw "not exact DogBackpacks CE identity $path"}
   foreach($k in @($x.Keys+$y.Keys|Sort-Object -Unique)){
    if($k -notin @('geometry','textures','render_controllers') -and !(Eq $x[$k] $y[$k])){throw "nonrender change $k in $path"}
   }
   foreach($field in 'textures','geometry'){
    foreach($k in $x[$field].Keys){if(!(Eq $x[$field][$k] $y[$field][$k])){throw "existing $field entry changed $k in $path"}}
   }
   $status="owned-backpack-attachable $($x.identifier)"
  }
  $from=$source.Open();$to=Entry $path;try{$from.CopyTo($to)}finally{$from.Dispose();$to.Dispose()}
  $report+="$status $path"
 }
 $overlaps=@($report|Where-Object {$_ -like 'owned-backpack*'})
 if($overlaps.Count -ne 6){throw 'unexpected overlap count'}
}finally{$out.Dispose();$base.Dispose();$CE.Dispose();$pack.Dispose()}
[IO.File]::WriteAllBytes($dest,$buffer.ToArray())
[IO.File]::WriteAllText("$PSScriptRoot\build\pack.sha256",(Get-FileHash -LiteralPath $dest).Hash)
$report|Set-Content resource-overlap.txt
$jar='out\plugins\Geyser-Spigot\extensions\[精妙背包]DogBackpacks-Geyser.jar'
javac --release 21 -proc:none -cp $G -d build/ext Unified.java; Check
jar --create --file $jar --date=2026-12-26T00:00:00Z extension.yml -C build/ext cn -C build DogBackpacks.mcpack -C build pack.sha256; Check
$libs=(Get-ChildItem "$S\libraries" -Recurse -Filter '*.jar'|Where-Object Name -match '^adventure-(api|key)-5.2.0.jar$|^bungeecord-chat-|^paper-api-26.3'|Select-Object -Expand FullName)-join ';'
$extra=(Get-ChildItem "$HOME\.gradle\caches\modules-2\files-2.1\io.papermc.paper\paper-api" -Recurse -Filter 'paper-api-26.3.build.246-stable.jar'|Select-Object -First 1 -Expand FullName)
$native="$S\versions\26.3\paper-26.3.jar"
if(!(Test-Path $native)){throw 'missing local Paper compile classpath'}
javac -proc:none -cp "$G;$P;$extra;$libs;$native" -d build/paper OfficialBedrockProjection.java; Check
$asm="$S\libraries\org\ow2\asm\asm\9.11.1\asm-9.11.1.jar;$S\libraries\org\ow2\asm\asm-tree\9.11.1\asm-tree-9.11.1.jar"
java --class-path $asm Wire.java $P 'out\plugins\[精妙背包]DogBackpacks-1.0.jar' build/paper; Check
java "-Dstdout.encoding=UTF-8" PublicLinks.java $jar $A | Tee-Object links.txt; Check
Get-ChildItem out -File -Recurse|ForEach-Object {(Get-FileHash -LiteralPath $_.FullName).Hash+'  '+$_.FullName.Substring($PSScriptRoot.Length+1)}|Set-Content output.sha256
Get-Content output.sha256

[IO.Directory]::CreateDirectory("$PSScriptRoot\build\test")|Out-Null
javac --release 21 -proc:none -cp "$jar;$G" -d build/test Check.java; Check
foreach($official in $G,$G2){java -Xverify:all -cp "build/test;$jar;$official" cn.bigblackdog.backpacks.unified.Check; Check}
$paper='out\plugins\[精妙背包]DogBackpacks-1.0.jar'
$runtime=(Get-ChildItem "$S\libraries" -Recurse -Filter '*.jar'|Select-Object -Expand FullName) -join ';'
java -Xverify:all --class-path "$asm;$runtime;$extra;$native;$G;$jar;$paper" Verify.java $P $paper $jar; Check
foreach($row in Get-Content inputs.sha256){if((Get-FileHash -LiteralPath $row.Substring(66)).Hash -ne $row.Substring(0,64)){throw 'post-build input mismatch'}}
