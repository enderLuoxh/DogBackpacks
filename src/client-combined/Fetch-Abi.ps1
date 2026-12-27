param([string]$Root=$PSScriptRoot,[string]$ClientCacheRoot)
$ErrorActionPreference='Stop'
$met=Join-Path $Root 'metadata'
$m=Get-Content -LiteralPath (Join-Path $met 'mojang.json') -Raw|ConvertFrom-Json
$ids=Get-Content -LiteralPath (Join-Path $met 'release-ids.txt')
$targets=$m.versions | Where-Object {$ids -contains $_.id}
$targets | ForEach-Object -ThrottleLimit 5 -Parallel {
 $ErrorActionPreference='Stop';$root=$using:Root;$id=$_.id;$url=$_.url
 $out=Join-Path $root "abi-input\$id"
 [void][IO.Directory]::CreateDirectory($out)
 function dl($url,$dst,$sha) {
   if((Test-Path -LiteralPath $dst) -and (!$sha -or (Get-FileHash -LiteralPath $dst -Algorithm SHA1).Hash -eq $sha)){return}
   $tmp="$dst.part"
   & curl.exe -L --fail -sS --retry 1 --max-time 65 $url -o $tmp
   if($LASTEXITCODE -or ($sha -and (Get-FileHash -LiteralPath $tmp -Algorithm SHA1).Hash -ne $sha)){throw "invalid download: $id $dst"}
   Move-Item -LiteralPath $tmp -Destination $dst -Force
 }
 try {
   dl $url (Join-Path $out 'manifest.json') $_.sha1
   $v=Get-Content -LiteralPath (Join-Path $out 'manifest.json') -Raw|ConvertFrom-Json
   $cache=if($using:ClientCacheRoot){Join-Path $using:ClientCacheRoot "$id-0.20.1\$id-0.20.1.jar"}
   $client=Join-Path $out 'client.jar'
   if($cache -and (Test-Path -LiteralPath $cache) -and (Get-FileHash -LiteralPath $cache -Algorithm SHA1).Hash -eq $v.downloads.client.sha1){ Copy-Item -LiteralPath $cache -Destination $client }
   else {dl $v.downloads.client.url $client $v.downloads.client.sha1}
   if($id.StartsWith('1.21')){
     dl $v.downloads.client_mappings.url (Join-Path $out 'client-mappings.txt') $v.downloads.client_mappings.sha1
     $p="https://maven.fabricmc.net/net/fabricmc/intermediary/$id/intermediary-$id-v2.jar"
     dl $p (Join-Path $out 'intermediary.jar') ''
   }
   "$id ready $($v.javaVersion.majorVersion)"
 } catch {"$id not ready: "+$_.Exception.Message}
}
