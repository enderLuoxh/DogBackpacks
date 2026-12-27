param([Parameter(Mandatory)][string]$CeData)
$ErrorActionPreference='Stop'
$old='658FF5E82C4ED74758F72C3A063FA10FAB2B790227AC7EE44C8E069C901C1451','B7F5AED5F29224D7488AEB28E8D27FF75A0B411B08B8EB907DDDCAF26E9D50D4','027D585FCF679B20088F82B3DF7D219722ACB849681E9E9A41F147E3C100245B'
$file=Get-Item -LiteralPath $CeData
if($file.PSIsContainer -or $file.Extension -ne '.cedata'){throw 'Expected official candidate26-12-1 workflow .cedata output'}
if($old -contains (Get-FileHash -LiteralPath $file.FullName).Hash){throw 'Rejected known old CEDATA'}
function Bytes($zip,$name){
 $entry=$zip.GetEntry($name)
 if(!$entry -or $entry.Length -gt 100MB){throw "missing or oversized $name"}
 $stream=$entry.Open();$mem=[IO.MemoryStream]::new()
 try{$stream.CopyTo($mem); ,$mem.ToArray()}finally{$stream.Dispose();$mem.Dispose()}
}
function Json($z,$p){[Text.Encoding]::UTF8.GetString((Bytes $z $p))|ConvertFrom-Json -AsHashtable}
function Eq($a,$b){(ConvertTo-Json -Depth 100 -Compress -InputObject $a) -ceq (ConvertTo-Json -Depth 100 -Compress -InputObject $b)}
function Index($z){
 $idx=[Collections.Generic.Dictionary[string,object]]::new([StringComparer]::OrdinalIgnoreCase)
 foreach($e in $z.Entries){if($e.Name -and !$idx.TryAdd($e.FullName,$e)){throw "duplicate archive member: $($e.FullName)"}}
 $idx
}
$ce=[IO.Compression.ZipFile]::OpenRead($file.FullName)
$ext=[IO.Compression.ZipFile]::OpenRead((Join-Path $PSScriptRoot 'inputs/plugins/Geyser-Spigot/extensions/[精妙背包]DogBackpacks-Geyser.jar'))
try{
 $null=Index $ce
 $payload=Bytes $ce 'client.mcpack'
 $sha=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([byte[]]$payload))
 if($old -contains $sha){throw 'Rejected old client pack inside CEDATA'}
 $reported=[Text.Encoding]::UTF8.GetString((Bytes $ce 'craftengine/client.sha256')).Trim()
 if($sha -ne $reported){throw 'CEDATA client SHA metadata mismatch'}
 $items=(Json $ce 'craftengine/items.json').entries
 if(-not ($items.bedrock_identifier -like 'ce:farmersdelight/*')){throw 'missing FarmersDelight mapping'}
 $null=Json $ce 'craftengine/blocks.json'
 $base=[IO.Compression.ZipArchive]::new([IO.MemoryStream]::new([byte[]]$payload))
 $pack=[IO.Compression.ZipArchive]::new([IO.MemoryStream]::new([byte[]](Bytes $ext 'DogBackpacks.mcpack')))
 try{
  $n=0;$idx=Index $base;$ours=Index $pack
  foreach($p in $ours.Keys){
   if($p -eq 'manifest.json'){continue}
   if($p -match '^(entity/|animations/|render_controllers/dbporiginal/)'){throw "unexpected generic client asset $p"}
   if(!$idx.ContainsKey($p)){continue}
   if($p -notmatch '^attachables/ce/external/[a-f0-9-]{36}\.attachable\.json$'){throw "unapproved overlap $p"}
   $a=(Json $base $p)['minecraft:attachable'].description
   $b=(Json $pack $p)['minecraft:attachable'].description
   if(!$a.identifier -or $a.identifier -cne $b.identifier){throw "attachment identity changed: $p"}
   foreach($k in @($a.Keys+$b.Keys|Sort-Object -Unique)){if($k -notin @('textures','geometry','render_controllers') -and !(Eq $a[$k] $b[$k])){throw "attachment field differs: $p/$k"}}
   foreach($group in 'textures','geometry'){foreach($k in $a[$group].Keys){if(!(Eq $a[$group][$k] $b[$group][$k])){throw "native asset requires rebase: $p/$group/$k"}}}
   $n++
  }
  if($n -ne 6){throw "Six exact owned attachment identities not confirmed ($n); don't pin this pack until reviewed"}
  "client.mcpack SHA256: $sha"
  'Six expected owned attachables covered, no generic override. Review diagnostics and rebuild the standalone extension with this new vetted fingerprint before any test installation.'
 }finally{$base.Dispose();$pack.Dispose()}
}finally{$ce.Dispose();$ext.Dispose()}
