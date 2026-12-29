# Construit l'installeur Windows à partir du jar unique. À lancer sous Windows, avec un JDK 17 et NSIS.
#   .\gradlew :launcher-ui:jarUnique -Pcible=windows-x64
#   launcher-ui\windows\construire.ps1 <jar> <JRE 17 à embarquer> <dossier>
param(
    [Parameter(Mandatory)] [string] $Jar,
    [Parameter(Mandatory)] [string] $Jre,
    [Parameter(Mandatory)] [string] $Dossier
)
$ErrorActionPreference = 'Stop'
$racine = Resolve-Path "$PSScriptRoot\..\.."
$source = Get-Content -Raw "$racine\launcher\src\main\kotlin\fr\gabinsimond\waterline\launcher\LauncherVersion.kt"
if ($source -notmatch 'CURRENT = LauncherVersion\((\d+), (\d+), (\d+)\)') { throw 'version du launcher introuvable' }
$version = $Matches[1..3] -join '.'

$entree = New-Item -ItemType Directory "$Dossier\entree"
Copy-Item $Jar "$entree\launcher.jar"
Copy-Item "$racine\LICENSE", "$racine\COPYING" $entree
# Le Java embarqué est entier : jpackage, seul, en retirerait java.exe, dont l'installeur Forge a besoin.
jpackage --type app-image --name 'Rise of Isles' --app-version $version --vendor 'Rise of Isles' `
    --description 'Rise of Isles' --icon "$PSScriptRoot\icone.ico" --runtime-image $Jre `
    --input $entree --main-jar launcher.jar --dest $Dossier
if ($LASTEXITCODE) { throw 'jpackage a échoué' }

$app = (Resolve-Path "$Dossier\Rise of Isles").Path
$sortie = "$((Resolve-Path $Dossier).Path)\Rise-of-Isles-$version-windows.exe"
$makensis = (Get-Command makensis -ErrorAction SilentlyContinue).Source ?? "${env:ProgramFiles(x86)}\NSIS\makensis.exe"
& $makensis -V2 -INPUTCHARSET UTF8 "-DVERSION=$version" "-DAPP=$app" "-DSORTIE=$sortie" "$PSScriptRoot\installeur.nsi"
if ($LASTEXITCODE) { throw 'NSIS a échoué' }
$sortie
