# PowerShell 7. Compiles two source files only. No packaging, plugins or player data changes.
$ErrorActionPreference='Stop'
$repo=(Resolve-Path "$PSScriptRoot\..\..\..\..").Path
$server='D:\project\PaperGeyserSurvival'
$jdk='D:\Java\25\bin'
$inputs="$repo\artifacts\v159-settings-stand-qa-20261225"
$base="$inputs\r12\Paper-r12.jar"
if((Get-FileHash $base).Hash -ne '2CFD24DFFB848AF0A699DACD48ADA2CB90A31728D47F0773171F30616572C5E0'){
    throw 'The tested r12 menu and ground planner input is required'
}
$z=[IO.Compression.ZipFile]::OpenRead("$server\paper.jar")
try {
    $reader=[IO.StreamReader]::new($z.GetEntry('META-INF/libraries.list').Open())
    $libs=$reader.ReadToEnd().Trim().Split("`n") | ForEach-Object { "$server\libraries\"+$_.Trim().Split("`t")[-1] }
    $reader.Dispose()
} finally { $z.Dispose() }
$cp="$base;$server\versions\26.3\paper-26.3.jar;"+($libs -join ';')
$path="$inputs\shared-commit\check-$(Get-Date -Format yyyyMMddHHmmssfff)"
New-Item -ItemType Directory "$path\classes","$path\fixtures" | Out-Null
Push-Location $path
try {
    & "$jdk\javac.exe" -encoding UTF-8 -proc:none -cp $cp -d classes "$repo\src\paper\cn\bigblackdog\backpacks\integration\InventoryCommit.java" "$PSScriptRoot\InventoryCommitChecks.java"
    if($LASTEXITCODE){throw 'Cannot compile fixture'}
    foreach($phase in 'prepare','restart'){
        & "$jdk\java.exe" -Xverify:all -Xmx800m -cp "classes;$cp" cn.bigblackdog.backpacks.integration.InventoryCommitChecks $phase fixtures 2>&1 | Tee-Object "$phase.log"
        if($LASTEXITCODE){throw "Failed $phase"}
        if(!(Select-String -Path "$phase.log" -Pattern 'PASS checks=' -Quiet)){throw "No result for $phase"}
    }
    "Verified $path"
} finally { Pop-Location }
