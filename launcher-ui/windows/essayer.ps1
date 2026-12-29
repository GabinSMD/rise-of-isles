# Installe, ouvre, met à jour puis désinstalle le launcher sur la machine courante, jetable.
#   launcher-ui\windows\essayer.ps1 <installeur.exe> <dossier des captures>
param([Parameter(Mandatory)] [string] $Installeur, [Parameter(Mandatory)] [string] $Captures)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
New-Item -ItemType Directory -Force $Captures | Out-Null

function Installer { (Start-Process $Installeur '/S' -Wait -PassThru).ExitCode }
function Verifier([bool] $vrai, [string] $quoi) {
    if (-not $vrai) { throw "raté : $quoi" }
    Write-Host "ok : $quoi"
}

$pose = "$env:LOCALAPPDATA\Programs\Rise of Isles"
$programme = "$pose\Rise of Isles.exe"
Verifier ((Installer) -eq 0) 'installation sans question ni administrateur'
Verifier (Test-Path "$pose\runtime\bin\java.exe") 'Java embarqué, java.exe compris'
Verifier (Test-Path "$env:APPDATA\Microsoft\Windows\Start Menu\Programs\Rise of Isles.lnk") 'raccourci du menu Démarrer'

# Un nom accentué dans le chemin du joueur, et aucun autre Java à portée.
$vrai = $env:APPDATA
$env:APPDATA = "$env:RUNNER_TEMP\Zoé à Fort-Galet"
Remove-Item Env:JAVA_HOME -ErrorAction SilentlyContinue
$jeu = "$env:APPDATA\.waterline"
$ouvert = Start-Process $programme -PassThru
$fenetre = $null
foreach ($i in 1..60) {
    Start-Sleep 1
    $fenetre = Get-Process 'Rise of Isles' -ErrorAction SilentlyContinue | Where-Object MainWindowTitle -eq 'Rise of Isles'
    if ($fenetre) { break }
}
Start-Sleep 8
$ecran = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$image = [System.Drawing.Bitmap]::new($ecran.Width, $ecran.Height)
[System.Drawing.Graphics]::FromImage($image).CopyFromScreen(0, 0, 0, 0, $image.Size)
$image.Save("$Captures\ouverture.png")
Verifier ($null -ne $fenetre) 'la fenêtre est ouverte'
Verifier (Test-Path $jeu) 'dossier du jeu au nom accentué'
Verifier ((Installer) -eq 2) 'mise à jour refusée tant que le launcher est ouvert'
Get-Process 'Rise of Isles' | Stop-Process -Force
Start-Sleep 2

# Forge, avec le Java embarqué et rien d'autre : c'est l'étape la plus fragile chez un joueur.
$minecraft = "$env:APPDATA\.minecraft"
New-Item -ItemType Directory $minecraft | Out-Null
'{"profiles":{}}' | Set-Content "$minecraft\launcher_profiles.json"
$forge = "$env:RUNNER_TEMP\forge.jar"
Invoke-WebRequest 'https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.2/forge-1.20.1-47.4.2-installer.jar' -OutFile $forge
Push-Location $env:RUNNER_TEMP
& "$pose\runtime\bin\java.exe" -jar $forge --installClient $minecraft | Select-Object -Last 3
Pop-Location
Verifier (Test-Path "$minecraft\versions\1.20.1-forge-47.4.2\1.20.1-forge-47.4.2.json") 'Forge posé par le Java embarqué'
$env:APPDATA = $vrai

Verifier ((Installer) -eq 0) 'mise à jour par-dessus'
# « _?= » garde le désinstalleur sur place, sans quoi il rend la main avant d'avoir fini.
Start-Process "$pose\Désinstaller.exe" "/S _?=$pose" -Wait
Verifier (-not (Test-Path $programme) -and -not (Test-Path "$pose\runtime")) 'désinstallation'
Verifier (-not (Test-Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\RiseOfIsles')) 'plus rien dans les applications de Windows'
Verifier (Test-Path $jeu) 'le jeu du joueur reste'
