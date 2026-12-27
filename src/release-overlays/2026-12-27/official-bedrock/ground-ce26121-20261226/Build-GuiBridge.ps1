param([Parameter(Mandatory)][string]$CeData)
$ErrorActionPreference='Stop'
& "$PSScriptRoot\Verify-GeneratedGui.ps1" -CeData $CeData
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
[Console]::OutputEncoding=[Text.Encoding]::UTF8
$s=Split-Path $PSScriptRoot -Parent
$src='D:\project\DogBackpacks-1.0\artifacts\c-drive-work-archive-20261224-160013\DogBackpacks-ground-dye-staging\bedrock-pair140\resources\textures\dbp_body'
$ce=[IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $CeData).Path)
$legacy=[IO.Compression.ZipFile]::OpenRead("$s\build\DogBackpacks.mcpack")
$oldProof=[IO.Compression.ZipFile]::OpenRead('D:\project\CE-audit-b1357-261201\BigDog-Bedrock-Common-1.0.mcpack')
$ms=[IO.MemoryStream]::new()
$ce.GetEntry('client.mcpack').Open().CopyTo($ms)
$sha=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($ms.ToArray()))
$expected=([IO.StreamReader]::new($ce.GetEntry('craftengine/client.sha256').Open())).ReadToEnd().Trim()
if($sha -ne $expected -or $sha -eq 'B7F5AED5F29224D7488AEB28E8D27FF75A0B411B08B8EB907DDDCAF26E9D50D4'){throw 'wrong regenerated client pack'}
$base=[IO.Compression.ZipArchive]::new($ms)
$items=([IO.StreamReader]::new($ce.GetEntry('craftengine/items.json').Open())).ReadToEnd()|ConvertFrom-Json -AsHashtable
if($items.source_version -notmatch '26\.3'){throw "generation target not original test Java version"}
if(!($items.entries.bedrock_identifier -like 'ce:farmersdelight/*')){throw 'new FarmersDelight registrations not included'}
$dir="$PSScriptRoot\fresh-extension"
[IO.Directory]::CreateDirectory("$dir\classes")|Out-Null
$mem=[IO.MemoryStream]::new()
$zip=[IO.Compression.ZipArchive]::new($mem,[IO.Compression.ZipArchiveMode]::Create,$true)
$names=[Collections.Generic.HashSet[string]]::new([StringComparer]::OrdinalIgnoreCase)
function Add-Entry($name,$data){
 if(!$names.Add($name) -or ($name -ne 'manifest.json' -and $base.GetEntry($name))){throw "unexpected generic/other resource collision: $name"}
 $e=$zip.CreateEntry($name,[IO.Compression.CompressionLevel]::Optimal);$e.LastWriteTime=[DateTimeOffset]'2026-12-26T00:00:00Z'
 $to=$e.Open();try{$to.Write($data,0,$data.Length)}finally{$to.Dispose()}
}
function Read-Zip($archive,$name){$e=$archive.GetEntry($name);if(!$e){throw "missing archive resource $name"};$m=[IO.MemoryStream]::new();$io=$e.Open();try{$io.CopyTo($m);,$m.ToArray()}finally{$io.Dispose();$m.Dispose()}}
$map=[ordered]@{leather='a82dd59c-0381-31ca-b1c2-1d88f008b461';copper='e3c22e68-2d44-31e6-b2c4-823e92860f18';iron='38abbf6e-afd7-3e1a-9c73-bb42425b6ca5';gold='5330cc08-edc5-39c4-95fe-70ef1c33d1d3';diamond='2acf8fc5-aec2-3ee7-9680-59faac9e0cd1';netherite='95e48c2a-a444-321e-9448-74580cbab740'}
$report=@()
try{
 $j='{"format_version":2,"header":{"name":"DogBackpacks","description":"Standalone fused wear assets; ordinary uses official CE","uuid":"3c944b4f-2d48-44bb-bdf8-a4a1b43ca05b","version":[1,0,2],"min_engine_version":[1,21,0]},"modules":[{"type":"resources","uuid":"73e6733e-7bfb-4cd6-8800-23e46d67b151","version":[1,0,2]}]}'
 Add-Entry 'manifest.json' ([Text.Encoding]::UTF8.GetBytes($j))
 foreach($path in @('models/entity/dbp/native138.geo.json','render_controllers/dbp/fused142.json')){Add-Entry $path (Read-Zip $legacy $path)}
 foreach($tier in $map.Keys){
  $id="ce:external/$($map[$tier])";$idpath="ce/external/$($map[$tier])"
  $row=@($items.entries|Where-Object { $_.model -eq "dogbackpacks:backpack/$tier" })
  if($row.Count -ne 1 -or $row[0].bedrock_identifier -ne $id -or !($row[0].variants|? { $_.bedrock_identifier -eq $id -and $_.resources.display_block -eq $idpath -and $_.resources.generated })){throw "new official $tier identity or default rendering not verified"}
  $armor=if($tier -eq 'gold'){'golden'}else{$tier}
  $p="attachables/${armor}_chestplate.player.json"
  $data=Read-Zip $legacy $p
  $a=([Text.Encoding]::UTF8.GetString($data)|ConvertFrom-Json -AsHashtable)['minecraft:attachable'].description
  if($a.identifier -ne "minecraft:${armor}_chestplate.player"){throw "bad own fused binding $tier"}
  Add-Entry $p $data
  Add-Entry "textures/dbp/native140_${tier}_trim.png" (Read-Zip $legacy "textures/dbp/native140_${tier}_trim.png")
  foreach($layer in 'layer0_default','layer0','layer1','layer2'){
   $image="textures/dbp_body/$tier/$layer.png";$b=[IO.File]::ReadAllBytes("$src\$tier\$layer.png")
   $original=$oldProof.GetEntry($image)
   if(!$original -or [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($b)) -ne [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([byte[]](Read-Zip $oldProof $image)))){throw "authored texture evidence mismatch $image"}
   Add-Entry $image $b
  }
  foreach($texture in $a.textures.Values|? {$_ -like 'textures/dbp*'}){if(!$names.Contains("$texture.png")){throw "missing dependency $texture"}}
  $report+="ordinary $tier $idpath : official display untouched, fallback Paper projection. Fused $tier : standalone named chest model."
 }
 if($names.Count -ne 39){throw "unexpected pack count $($names.Count)"}
}finally{$zip.Dispose();$base.Dispose();$ce.Dispose();$legacy.Dispose();$oldProof.Dispose()}
[IO.File]::WriteAllBytes("$dir\DogBackpacks.mcpack",$mem.ToArray())
[IO.File]::WriteAllText("$dir\pack.sha256",(Get-FileHash -LiteralPath "$dir\DogBackpacks.mcpack").Hash)
$report|Set-Content -LiteralPath "$dir\verified.log"
$u=Get-Content -Raw -LiteralPath "$s\Unified.java"
$f=[regex]::new('(?m)^ static final String KNOWN_BASE="[0-9A-F]{64}";$')
if($f.Matches($u).Count -ne 1){throw 'unexpected source pin'}
$u=$f.Replace($u,' static final String KNOWN_BASE="'+$sha+'";',1)
$u=$u.Replace('  final int[] data=values(appearance);','  final boolean ordinary=appearance.length==4&&appearance[0]==1;'+"`n"+'  final int[] data=values(ordinary?new int[]{0,0,-1,-1}:appearance);').Replace('750_000_000L)return true;', '750_000_000L)return !ordinary;').Replace('   return deliver(target,entity,wearer,state,next,props);','   boolean queued=deliver(target,entity,wearer,state,next,props);'+"`n"+'   return queued&&!ordinary;').Replace('   var next=new Sent(id,data,now);state.put(wearer,next);','   if(ordinary&&previous==null)return false;'+"`n"+'   var next=new Sent(id,data,now);state.put(wearer,next);')
[IO.File]::WriteAllText("$dir\Unified.java",$u)
$api='D:\project\CE-audit-b1357-261201\upstream1352.bin'
if((Get-FileHash -LiteralPath $api).Hash -ne '8F680AA87CD4FB4E8F8369584E32709610B0351CDA5D094D71EC9F05A0C77829'){throw 'upstream missing or modified'}
& D:\Java\25\bin\javac --release 21 -proc:none -cp $api -d "$dir\classes" "$dir\Unified.java";if($LASTEXITCODE){throw 'compile failure'}
$jar="$dir\[精妙背包]DogBackpacks-Geyser.jar"
& D:\Java\25\bin\jar --create --file $jar --date=2026-12-26T00:00:00Z -C $s extension.yml -C "$dir\classes" cn -C $dir DogBackpacks.mcpack -C $dir pack.sha256;if($LASTEXITCODE){throw 'packaging failure'}
& D:\Java\25\bin\java -Xverify:all -cp "$jar;$s\build\test;$api" cn.bigblackdog.backpacks.unified.Check
if($LASTEXITCODE){throw 'API tests failed'}
"fresh client SHA $sha / standalone assets: $($names.Count-1)"
(Get-FileHash -LiteralPath $jar).Hash
