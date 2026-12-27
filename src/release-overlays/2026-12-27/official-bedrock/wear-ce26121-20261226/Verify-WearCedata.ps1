param([Parameter(Mandatory)][string]$CeData)
$ErrorActionPreference='Stop'
$ce=[IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $CeData).Path)
function Read-J($z,$name){ $e=$z.GetEntry($name);if(!$e){throw "missing $name"}; $rd=[IO.StreamReader]::new($e.Open());try{$rd.ReadToEnd()|ConvertFrom-Json -AsHashtable}finally{$rd.Dispose()} }
$expected=[ordered]@{leather='leather';copper='copper_ingot';iron='iron_ingot';gold='gold_ingot';diamond='diamond';netherite='netherite_ingot'}
try {
 $entries=(Read-J $ce 'craftengine/items.json').entries
 $errors=@()
 foreach($tier in $expected.Keys){
  $rows=@($entries | Where-Object {$_.model -eq "dogbackpacks:backpack/$tier" -and $_.item_type -eq "minecraft:$($expected[$tier])"})
  if($rows.Count -ne 1){$errors+="expected one original carrier for $tier; actual $($rows.Count)";continue}
  $row=$rows[0];$equ=$row.components['minecraft:equippable'];$size=$row.components['minecraft:max_stack_size']
  if(!$equ -or $equ.slot -ne 'chest' -or $size -ne 1){$errors+="missing native chest/stack1 for $tier (actual slot $($equ.slot), stack $size)"; continue}
  if($row.bedrock_identifier -notlike 'ce:dogbackpacks/bedrock_wear/*'){$errors+="unexpected model provider for $tier $($row.bedrock_identifier)";continue}
  "PASS original model/recipe carrier unchanged; native chest, count1: $tier => $($row.bedrock_identifier)"
 }
 $ground=@($entries|Where-Object {$_.model -like 'dogbackpacks:ground_original/*'});if($ground.Count -ne 12){$errors+='12 existing ground resources must always remain'}
 $glyph=(Read-J $ce 'craftengine/fonts.json').gui_images['dogbackpacks:gui'];if($glyph.Count -ne 718){$errors+='718 warm UI glyphs must remain'}
 if($errors.Count){$errors|Out-Host;throw 'CE generation contract for ordinary wear is not met (do not deploy).'}
} finally {$ce.Dispose()}
