; L'installeur Windows du launcher. NSIS le compile sous Windows, Linux ou macOS :
;   makensis -INPUTCHARSET UTF8 -DVERSION=0.3.0 -DAPP=<dossier « Rise of Isles »> -DSORTIE=<fichier.exe> installeur.nsi
; Rien ne demande les droits d'administrateur : tout va chez le joueur, et le launcher aussi.
Unicode true
!include MUI2.nsh
!include FileFunc.nsh

!define NOM "Rise of Isles"
!define CLE "Software\Microsoft\Windows\CurrentVersion\Uninstall\RiseOfIsles"

Name "${NOM}"
OutFile "${SORTIE}"
RequestExecutionLevel user
InstallDir "$LOCALAPPDATA\Programs\${NOM}"
SetCompressor /SOLID lzma
BrandingText "NOT AN OFFICIAL MINECRAFT SERVICE. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT."

VIProductVersion "${VERSION}.0"
VIAddVersionKey /LANG=1036 "ProductName" "${NOM}"
VIAddVersionKey /LANG=1036 "FileDescription" "Installeur de ${NOM}"
VIAddVersionKey /LANG=1036 "FileVersion" "${VERSION}"
VIAddVersionKey /LANG=1036 "LegalCopyright" "LGPL-3.0-or-later"

!define MUI_ICON "icone.ico"
!define MUI_UNICON "icone.ico"
!define MUI_FINISHPAGE_TITLE "${NOM} est installé"
!define MUI_FINISHPAGE_TEXT "Il faut aussi le lanceur Minecraft, ouvert au moins une fois avec ton compte."
!define MUI_FINISHPAGE_RUN "$INSTDIR\${NOM}.exe"
!define MUI_FINISHPAGE_RUN_TEXT "Ouvrir ${NOM}"
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "French"

; Windows verrouille un programme ouvert : en remplacer la moitié le casserait.
!macro REFUSER_SI_OUVERT
    ${Do}
        ClearErrors
        ${IfNot} ${FileExists} "$INSTDIR\${NOM}.exe"
            ${Break}
        ${EndIf}
        FileOpen $0 "$INSTDIR\${NOM}.exe" a
        ${IfNot} ${Errors}
            FileClose $0
            ${Break}
        ${EndIf}
        MessageBox MB_RETRYCANCEL|MB_ICONEXCLAMATION "${NOM} est ouvert. Ferme-le, puis réessaie." /SD IDCANCEL IDRETRY +3
        SetErrorLevel 2
        Quit
    ${Loop}
!macroend

Section
    !insertmacro REFUSER_SI_OUVERT
    ; L'ancienne version s'en va d'abord : un fichier qu'elle seule avait resterait sinon.
    RMDir /r "$INSTDIR\app"
    RMDir /r "$INSTDIR\runtime"
    ClearErrors
    SetOutPath "$INSTDIR"
    File /r "${APP}/*"
    WriteUninstaller "$INSTDIR\Désinstaller.exe"
    ${If} ${Errors}
        MessageBox MB_ICONSTOP "L'installation n'a pas pu finir. Libère un peu de place, puis réessaie." /SD IDOK
        SetErrorLevel 1
        Quit
    ${EndIf}
    CreateShortCut "$SMPROGRAMS\${NOM}.lnk" "$INSTDIR\${NOM}.exe"
    CreateShortCut "$DESKTOP\${NOM}.lnk" "$INSTDIR\${NOM}.exe"

    WriteRegStr HKCU "${CLE}" "DisplayName" "${NOM}"
    WriteRegStr HKCU "${CLE}" "DisplayVersion" "${VERSION}"
    WriteRegStr HKCU "${CLE}" "DisplayIcon" "$INSTDIR\${NOM}.exe"
    WriteRegStr HKCU "${CLE}" "Publisher" "${NOM}"
    WriteRegStr HKCU "${CLE}" "UninstallString" '"$INSTDIR\Désinstaller.exe"'
    WriteRegStr HKCU "${CLE}" "QuietUninstallString" '"$INSTDIR\Désinstaller.exe" /S'
    WriteRegDWORD HKCU "${CLE}" "NoModify" 1
    WriteRegDWORD HKCU "${CLE}" "NoRepair" 1
    ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
    WriteRegDWORD HKCU "${CLE}" "EstimatedSize" $0
SectionEnd

; Le jeu et ses captures, dans %APPDATA%\.waterline, restent au joueur.
Section Uninstall
    !insertmacro REFUSER_SI_OUVERT
    RMDir /r "$INSTDIR\app"
    RMDir /r "$INSTDIR\runtime"
    Delete "$INSTDIR\${NOM}.exe"
    Delete "$INSTDIR\${NOM}.ico"
    Delete "$INSTDIR\Désinstaller.exe"
    RMDir "$INSTDIR"
    Delete "$SMPROGRAMS\${NOM}.lnk"
    Delete "$DESKTOP\${NOM}.lnk"
    DeleteRegKey HKCU "${CLE}"
SectionEnd
