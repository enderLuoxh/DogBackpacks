param([string]$Root=$PSScriptRoot)
$ErrorActionPreference='Continue'
$met=Join-Path $Root 'metadata'
$m=Get-Content -LiteralPath (Join-Path $met 'mojang.json') -Raw|ConvertFrom-Json
$ids=Get-Content -LiteralPath (Join-Path $met 'release-ids.txt')
$targets=$m.versions|? {$ids -contains $_.id -and $_.id.StartsWith('1.21')}
$targets|ForEach-Object -ThrottleLimit 8 -Parallel {
 $ErrorActionPreference='Continue';$root=$using:Root;$id=$_.id;$url=$_.url;$versionSha=$_.sha1
 $out=Join-Path $root "abi-input\$id";[void][IO.Directory]::CreateDirectory($out)
 function dl($url,$dst,$sha,$timeout=55) {
   if((Test-Path -LiteralPath $dst) -and (!$sha -or (Get-FileHash -LiteralPath $dst -Algorithm SHA1).Hash -eq $sha)){return $true}
   $tmp="$dst.partial"
   & curl.exe -L --fail -sS --max-time $timeout --connect-timeout 12 $url -o $tmp 2>$null
   if($LASTEXITCODE -or ($sha -and (Get-FileHash -LiteralPath $tmp -Algorithm SHA1).Hash -ne $sha)){return $false}
   Move-Item -LiteralPath $tmp -Destination $dst -Force;return $true
 }
 $manifest=Join-Path $out 'manifest.json'
 if(!(dl $url $manifest $versionSha)){return "$id unavailable metadata"}
 $v=Get-Content -LiteralPath $manifest -Raw|ConvertFrom-Json
 $p="https://maven.fabricmc.net/net/fabricmc/intermediary/$id/intermediary-$id-v2.jar"
 $a=dl $p (Join-Path $out 'intermediary.jar') '' 30
 $mu=$v.downloads.client_mappings.url; $cu=$v.downloads.client.url
 $mu2=$mu.Replace('https://piston-data.mojang.com/','https://launcher.mojang.com/')
 $cu2=$cu.Replace('https://piston-data.mojang.com/','https://launcher.mojang.com/')
 $mo=dl $mu2 (Join-Path $out 'client-mappings.txt') $v.downloads.client_mappings.sha1 55
 if(!$mo){$mo=dl $mu (Join-Path $out 'client-mappings.txt') $v.downloads.client_mappings.sha1 80}
 "$id maps=$a/$mo java=$($v.javaVersion.majorVersion)"
 $c=dl $cu2 (Join-Path $out 'client.jar') $v.downloads.client.sha1 110
 if(!$c){$c=dl $cu (Join-Path $out 'client.jar') $v.downloads.client.sha1 180}
 "$id client=$c"
}