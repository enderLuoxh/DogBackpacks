# PowerShell 7, JDK 25. Offline build only. Existing server files are read-only inputs.
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path "$PSScriptRoot\..\..\..").Path
$server = 'D:\project\PaperGeyserSurvival'
$java = 'D:\Java\25\bin'
$qa = "$repo\artifacts\v159-settings-stand-qa-20261225"
$out = "$qa\rebuild-$(Get-Date -Format yyyyMMddHHmmssfff)"
$inputPaper = "$qa\r10b\Paper-r10.jar"
$inputBridge = "$qa\r10b\Geyser-r10.jar"
$seal = "$repo\src\bedrock\release149\tools\java\SealPaper150Pair.java"
$z = [IO.Compression.ZipFile]::OpenRead("$server\paper.jar")
try {
    $reader = [IO.StreamReader]::new($z.GetEntry("META-INF/libraries.list").Open())
    $libs = $reader.ReadToEnd().Trim().Split("`n") | ForEach-Object { "$server\libraries\" + $_.Trim().Split("`t")[-1] }
    $reader.Dispose()
} finally { $z.Dispose() }
$plugins = (Get-ChildItem "$server\plugins" -File -Filter '*.jar' | Where-Object Name -match 'Warzone|DogServerCore|AuthMe').FullName
$deps = @("$server\versions\26.3\paper-26.3.jar") + $libs + $plugins
$archive = "$repo\src\paper\recovery\revisions\initial-native-54\main\java\cn\bigblackdog\backpacks\integration"
function Assert-BuildStep([string]$stage) {
    if ($LASTEXITCODE -ne 0) { throw "Failed $stage" }
}
foreach ($step in 'menu','wear') {
    $dir = "$out\$step"
    $tools = "$PSScriptRoot\$step"
    New-Item -ItemType Directory "$dir\before","$dir\after","$dir\source" | Out-Null
    $names = Get-Content "$tools\changes.patch" -Encoding utf8 | ForEach-Object { if ($_ -match '^--- a/(\w+\.java)$') { $Matches[1] } }
    $source = foreach ($name in $names) {
        $file = "$archive\$name"
        if ($name -eq 'PrinterMaterialBridge.java') { $file = "$repo\src\printer\server\src\main\java\cn\bigblackdog\backpacks\integration\$name" }
        [IO.File]::WriteAllText("$dir\source\$name",[IO.File]::ReadAllText($file).Replace("`r`n","`n"))
        $file
    }
    Push-Location $repo
    try {
        $relative = [IO.Path]::GetRelativePath($repo,"$dir\source").Replace('\','/')
        git -c core.autocrlf=false apply --no-index --whitespace=nowarn --directory=$relative "$tools\changes.patch"
        Assert-BuildStep "apply $step"
    } finally { Pop-Location }
    Push-Location $dir
    try {
        $cp = (@($dir,$inputPaper) + $deps) -join ';'
        $changed = (Get-ChildItem "$dir\source" -Filter '*.java').FullName
        $helpers = @($seal,"$PSScriptRoot\menu\Compare.java","$tools\Merge.java")
        if ($step -eq 'menu') { $helpers += "$tools\Fix.java" }
        & "$java\javac.exe" -proc:none -encoding UTF-8 -d . -cp $cp @helpers
        Assert-BuildStep "helpers"
        & "$java\javac.exe" -proc:none -encoding UTF-8 -d before -cp $cp @source
        Assert-BuildStep "original"
        & "$java\javac.exe" -proc:none -encoding UTF-8 -d after -cp $cp @changed
        Assert-BuildStep "changes"
        & "$java\java.exe" -cp $cp Merge $inputPaper $inputBridge
        Assert-BuildStep "merge"
        $inputPaper = (Get-Item "$dir\Paper-*.jar").FullName
        $inputBridge = (Get-Item "$dir\Geyser-*.jar").FullName
    } finally { Pop-Location }
}
if ((Get-FileHash $inputPaper).Hash -ne '2CFD24DFFB848AF0A699DACD48ADA2CB90A31728D47F0773171F30616572C5E0' -or
    (Get-FileHash $inputBridge).Hash -ne '40E75E9DE958D7371C5D2D35B9D58B86BE746E85EFCCCF57DAE4E34E4925E58E') { throw 'Local r12 pair differs' }
"Rebuilt and verified both r12 archives in $out"
