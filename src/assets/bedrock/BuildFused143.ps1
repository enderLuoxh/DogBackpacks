param([Parameter(Mandatory)][string]$R10,[Parameter(Mandatory)][string]$Vanilla,[Parameter(Mandatory)][string]$Out)
$ErrorActionPreference='Stop'; $script:n=0
function ck($yes,$why){if(!$yes){throw $why};$script:n++}
function decode($s){$s|ConvertFrom-Json -AsHashtable -Depth 100}
function readpack($z,$k){$f=$z.GetEntry($k);ck ($null -ne $f) $k;$r=[IO.StreamReader]::new($f.Open());try{decode $r.ReadToEnd()}finally{$r.Dispose()}}
function stripdup($o){$o|ConvertTo-Json -Depth 100 -Compress}
function put($z,$k,$o){ck ($k.Length -lt 80) "Geyser path length";$e=$z.CreateEntry($k);$e.LastWriteTime=[DateTimeOffset]'2026-12-24T00:00:00Z';$s=[IO.StreamWriter]::new($e.Open(),[Text.UTF8Encoding]::new($false));try{$s.Write((stripdup $o))}finally{$s.Dispose()}}
$ids=[ordered]@{
 leather=@(1,'leather','a82dd59c-0381-31ca-b1c2-1d88f008b461','DB116CC41484EC4503D6E11B29E2B1433B0B96BD149C291948B1D487227CAB6E')
 copper=@(2,'copper','e3c22e68-2d44-31e6-b2c4-823e92860f18','954DA915081CFDFC016FB58796464E948C1C150E581825BCC3EEDB441438A77B')
 iron=@(3,'iron','38abbf6e-afd7-3e1a-9c73-bb42425b6ca5','D14388E747FE6BDFF46F8E6540B8C50D40226A43891B1F09C0BF1715F16A9B88')
 gold=@(4,'golden','5330cc08-edc5-39c4-95fe-70ef1c33d1d3','F5279869F6A51A12169AD2372AD8FA5846DFB06FC4C35D5A8338EFBFA63481D4')
 diamond=@(5,'diamond','2acf8fc5-aec2-3ee7-9680-59faac9e0cd1','CED063BEFEF439CACD86ADA056C99E191DFAEAF59D30ECD184B0F6DF39EED4CF')
 netherite=@(6,'netherite','95e48c2a-a444-321e-9448-74580cbab740','B5AB3227374CDCB90156E11ACD4ACF2554A03CF91973C3BEA421913AE439CD0D')
}
ck ((Get-FileHash -LiteralPath $R10).Hash -eq 'E5A67A267E8C43D93645BDB6C90E242704303B4CC5F3FE8709B11B95B551AA81') 'exact approved R10 matrix'
$meta=decode '{"format_version":2,"header":{"name":"DogBackpacks fused local tier witness R13","description":"Local only. Original armor and old projection retained.","uuid":"0f80bfe9-841a-4e98-b50d-dcff7165ea29","version":[1,0,0],"min_engine_version":[1,26,0]},"modules":[{"type":"resources","uuid":"9290e157-502d-4f59-82c8-6f90163ee275","version":[1,0,0]}]}'
$archive=Join-Path $Vanilla 'resource_packs\vanilla_1.26.10\__brarchive\attachables.brarchive'
ck ((Get-FileHash -LiteralPath $archive).Hash -eq '1816BBA997DAB2002E7BDEE9730014E48DD217F0E380D539A3E6589DA6417735') 'exact installed later vanilla archive'
$vanillaPlain=[Text.Encoding]::ASCII.GetString([IO.File]::ReadAllBytes($archive))
$src=[IO.Compression.ZipFile]::OpenRead($R10)
$os=[IO.File]::Open($Out,[IO.FileMode]::CreateNew)
$zip=[IO.Compression.ZipArchive]::new($os,[IO.Compression.ZipArchiveMode]::Create)
$sha=@{};$orig=@{}
try{
  put $zip 'manifest.json' $meta
  $controllers=[ordered]@{}
  $r10shader=(readpack $src 'render_controllers/dbp/native140.json').render_controllers
  foreach($tier in $ids.Keys){
    $k=$ids[$tier];$stem=$k[1]+'_chestplate';$name="$stem.player.json"
    $rx='\{"format_version":"1\.10\.0","minecraft:attachable":\{"description":\{"identifier":"minecraft:'+ $stem +'\.player".*?\}\}\}'
    $found=[regex]::Matches($vanillaPlain,$rx)
    ck ($found.Count -eq 1) "exact unique installed payload $name"
    $json=$found[0].Value
    ck ([Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($json))) -eq $k[3]) "exact vanilla archived bytes $name"
    $final=decode $json;$orig[$name]=decode $json
    $d=$final.'minecraft:attachable'.description
    ck ($d.identifier -ceq "minecraft:$stem.player" -and $d.render_controllers.Count -eq 1 -and $d.render_controllers[0] -ceq 'controller.render.armor.player') "unchanged original armor selector $name"
    $basis=(readpack $src "attachables/ce/external/$($k[2]).attachable.json").'minecraft:attachable'.description
    $fields=[ordered]@{materials=@('default','hand_dyed');textures=@('layer0_default','layer0','layer1','layer2','native140_trim');geometry=@("native138_$($tier)_0","native138_$($tier)_1","native138_$($tier)_2")}
    $sha[$name]=$fields
    foreach($key in $fields.Keys){foreach($short in $fields[$key]){
      ck ($d[$key] -and !$d[$key].Contains("dbp142_$short") -and $basis[$key].Contains($short)) "$tier safe distinct $key.$short"
      $d[$key]["dbp142_$short"]=$basis[$key][$short]
    }}
    $gate="!context.is_first_person && context.item_slot != 'main_hand' && context.item_slot != 'off_hand' && context.item_slot != 'head' && context.item_slot != 'legs' && context.item_slot != 'feet' && (context.owning_entity->query.has_property('dogbackpacks:fused_tier142')) && (context.owning_entity->query.has_property('dogbackpacks:fused_main_rgb142')) && (context.owning_entity->query.has_property('dogbackpacks:fused_trim_rgb142')) && ((context.owning_entity->query.property('dogbackpacks:fused_tier142')) == $($k[0]))"
    for($i=0;$i -lt 3;$i++){
      $id="controller.render.dogbackpacks.fused142_$($tier)_$i"
      $stock=$r10shader["controller.render.dogbackpacks.native140_$($tier)_$i"]
      ck ($stock.geometry -ceq "Geometry.native138_$($tier)_$i") "precise accepted torso layout $tier"
      $c=decode ((stripdup $stock) -creplace '(Geometry|Texture|Material)\.','$1.dbp142_' -creplace "dogbackpacks:main_rgb140","dogbackpacks:fused_main_rgb142" -creplace "dogbackpacks:trim_rgb140","dogbackpacks:fused_trim_rgb142")
      $controllers[$id]=$c;$d.render_controllers+=,[ordered]@{$id=$gate}
    }
    put $zip "attachables/$name" $final
  }
  ck ($controllers.Count -eq 18) '6 exact tiers with 3 existing real layers'
  put $zip 'render_controllers/dbp/fused142.json' ([ordered]@{format_version='1.8.0';render_controllers=$controllers})
}finally{$zip.Dispose();$os.Dispose();$src.Dispose()}
$zip=[IO.Compression.ZipFile]::OpenRead($Out)
try{
 ck ($zip.Entries.Count -eq 8) 'only 6 small additive attachables, controller table, manifest'
 foreach($name in $orig.Keys){
   $saved=readpack $zip "attachables/$name";$d=$saved.'minecraft:attachable'.description
   ck ($d.render_controllers.Count -eq 4 -and $d.render_controllers[0] -ceq 'controller.render.armor.player') 'unmodified native controller first'
   $d.render_controllers=@($d.render_controllers[0])
   foreach($key in $sha[$name].Keys){foreach($short in $sha[$name][$key]){$d[$key].Remove("dbp142_$short")}}
   ck ((stripdup $saved) -ceq (stripdup $orig[$name])) 'exact unmodified vintage armor, glint, trim, color, geometry, animation and item binding'
 }
}finally{$zip.Dispose()}
"FUSED142_ASSETS checks=$script:n supported_exact_assets=6 copper_exact=true SHA=$((Get-FileHash -LiteralPath $Out).Hash)"
