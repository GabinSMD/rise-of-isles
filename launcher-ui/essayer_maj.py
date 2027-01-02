#!/usr/bin/env python3
"""Le launcher se met à jour tout seul, pour de vrai, sur la machine courante.

    python3 launcher-ui/essayer_maj.py <jar unique> <dossier des captures>

Une fausse version 99.0.0, le même jar, est servie en https et signée avec une clé d'essai. Il faut
Java 17, openssl et un écran. Le launcher écrit dans le dossier du jeu : pas sur la machine d'un joueur.
"""
import functools
import hashlib
import http.server
import json
import os
import pathlib
import platform
import shutil
import ssl
import subprocess
import sys
import tempfile
import threading
import time
import zipfile

jar, captures = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
captures.mkdir(parents=True, exist_ok=True)
dossier = pathlib.Path(tempfile.mkdtemp(prefix='maj-'))
servi = dossier / 'servi'
servi.mkdir()
home = pathlib.Path.home()
jeu = {
    'Darwin': home / 'Library/Application Support/waterline',
    'Windows': pathlib.Path(os.environ.get('APPDATA', '')) / '.waterline',
}.get(platform.system(), home / '.local/share/waterline')
pose = jeu / 'launcher/version'
if pose.exists():
    sys.exit(f'{pose} existe déjà : cet essai ne tourne que sur une machine jetable')
arm = platform.machine().lower() in ('arm64', 'aarch64')
cible = {'Darwin': 'macos', 'Windows': 'windows'}.get(platform.system(), 'linux') + ('-arm64' if arm else '-x64')


def lancer(*commande):
    subprocess.run([str(c) for c in commande], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)


def outil(*args):
    lancer('java', '-cp', jar, 'fr.gabinsimond.waterline.launcher.tool.ManifestTool', *args)


def verifier(vrai, quoi):
    print('ok :' if vrai else 'RATÉ :', quoi, flush=True)
    if not vrai:
        sys.exit(1)


# La clé publique du jar est remplacée par celle de l'essai.
outil('keygen', dossier / 'cles')
essai = dossier / 'launcher.jar'
with zipfile.ZipFile(jar) as avant, zipfile.ZipFile(essai, 'w', zipfile.ZIP_DEFLATED, compresslevel=1) as apres:
    for nom in avant.namelist():
        cle = nom == 'manifest-key.pub'
        apres.writestr(nom, (dossier / 'cles/manifest-key.pub').read_bytes() if cle else avant.read(nom))

(dossier / 'ssl.cnf').write_text('[req]\ndistinguished_name=n\nx509_extensions=e\nprompt=no\n[n]\nCN=localhost\n'
                                 '[e]\nsubjectAltName=DNS:localhost\nbasicConstraints=critical,CA:true\n')
lancer('openssl', 'req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '2', '-config', dossier / 'ssl.cnf',
       '-keyout', dossier / 'tls.key', '-out', dossier / 'tls.pem')
lancer('keytool', '-importcert', '-noprompt', '-alias', 'essai', '-file', dossier / 'tls.pem',
       '-keystore', dossier / 'confiance.p12', '-storetype', 'PKCS12', '-storepass', 'essai-maj')
contexte = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
contexte.load_cert_chain(dossier / 'tls.pem', dossier / 'tls.key')


class Lent(http.server.SimpleHTTPRequestHandler):
    """Environ cinq secondes pour un launcher : le temps de voir la carte de mise à jour."""

    def copyfile(self, source, sortie):
        while morceau := source.read(1 << 20):
            sortie.write(morceau)
            time.sleep(.05)

    def log_message(self, *_):
        pass


serveur = http.server.ThreadingHTTPServer(('127.0.0.1', 0), functools.partial(Lent, directory=str(servi)))
serveur.socket = contexte.wrap_socket(serveur.socket, server_side=True)
threading.Thread(target=serveur.serve_forever, daemon=True).start()
adresse = f'https://localhost:{serveur.server_port}'


def publier(version, fichier):
    octets = fichier.read_bytes()
    nom = f'launcher-{version}.jar'
    (servi / nom).write_bytes(octets)
    (dossier / 'manifest.json').write_text(json.dumps({'schema': 1, 'launcher': {'version': version, 'files': {
        cible: {'url': f'{adresse}/{nom}', 'sha256': hashlib.sha256(octets).hexdigest(), 'size': len(octets)}}}}))
    outil('sign', dossier / 'manifest.json', dossier / 'cles/manifest-key.priv', servi / 'manifest.json.sig')
    shutil.copy(dossier / 'manifest.json', servi / 'manifest.json')


def capturer(nom):
    sortie = str(captures / nom)
    commande = {
        'Darwin': ['screencapture', '-x', sortie],
        'Linux': ['import', '-window', 'root', sortie],
        'Windows': ['powershell', '-Command',
                    'Add-Type -AssemblyName System.Windows.Forms,System.Drawing;'
                    '$b=[Windows.Forms.Screen]::PrimaryScreen.Bounds;'
                    '$i=New-Object Drawing.Bitmap $b.Width,$b.Height;'
                    '[Drawing.Graphics]::FromImage($i).CopyFromScreen(0,0,0,0,$i.Size);'
                    f'$i.Save("{sortie}")'],
    }[platform.system()]
    subprocess.run(commande, check=False)


def ouvrir(nom, attendu, duree=14, capture=True):
    """Ouvre le launcher, attend qu'il dise `attendu`, le laisse vivre `duree` secondes, puis le ferme."""
    journal = dossier / f'{nom}.log'
    with journal.open('wb') as sortie:
        fenetre = subprocess.Popen(
            ['java', f'-Djavax.net.ssl.trustStore={dossier / "confiance.p12"}',
             '-Djavax.net.ssl.trustStorePassword=essai-maj', '-Djavax.net.ssl.trustStoreType=PKCS12',
             '-Dfile.encoding=UTF-8', '-Dsun.stdout.encoding=UTF-8', '-Dsun.stderr.encoding=UTF-8',
             f'-Dwaterline.manifeste={adresse}/manifest.json', '-jar', str(essai)],
            stdout=sortie, stderr=subprocess.STDOUT)
    lire = lambda: journal.read_text('utf-8', 'replace')
    fin = time.time() + 60
    while attendu and attendu not in lire() and fenetre.poll() is None and time.time() < fin:
        time.sleep(.3)
    try:
        fenetre.wait(duree)
    except subprocess.TimeoutExpired:
        pass
    vivante = fenetre.poll() is None
    if capture:
        capturer(f'{nom}.png')
    if vivante:
        fenetre.kill()
        fenetre.wait()
    texte = lire()
    shutil.copy(journal, captures / journal.name)
    if attendu and attendu not in texte:
        print(texte[-3000:])
        verifier(False, f'{nom} : « {attendu} »')
    return vivante, texte


publier('99.0.0', essai)
carte = threading.Timer(4, capturer, ['0-carte.png'])
carte.start()
vivante, _ = ouvrir('1-mise-a-jour', 'launcher 99.0.0 ouvert')
verifier(vivante, 'la nouvelle version est téléchargée, ouverte, et sa fenêtre tient')
verifier(not (pose / 'essais').exists(), 'elle est retenue comme bonne')

(servi / 'manifest.json').unlink()
vivante, _ = ouvrir('2-sans-serveur', 'launcher 99.0.0 ouvert', duree=8, capture=False)
verifier(vivante, 'sans serveur, la version déjà posée s’ouvre')

# Une version qui ne s'ouvre pas : deux essais, puis l'application d'origine reprend la main.
casse = dossier / 'casse.jar'
with zipfile.ZipFile(casse, 'w') as archive:
    archive.writestr('META-INF/MANIFEST.MF', 'Manifest-Version: 1.0\nMain-Class: rien.Du.Tout\n\n')
publier('99.1.0', casse)
for essai_numero in (1, 2):
    vivante, _ = ouvrir(f'3-cassee-{essai_numero}', 'launcher 99.1.0 impossible', duree=7, capture=False)
    verifier(vivante, f'version cassée, ouverture {essai_numero} : le launcher s’ouvre quand même')
vivante, texte = ouvrir('4-apres', None, duree=8)
verifier(vivante and '99.1.0' not in texte, 'elle n’est plus essayée ensuite')
serveur.shutdown()
