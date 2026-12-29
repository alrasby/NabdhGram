"""Transfer the signed candidate directly between the runner and private My Drive."""
import hashlib
import json
import os
import re
import shutil
import sys
import subprocess
from urllib.error import HTTPError
from pathlib import Path
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, build_opener, HTTPRedirectHandler

API = 'https://www.googleapis.com/drive/v3/files'
FIELDS = 'id,name,shared,trashed,ownedByMe,parents,sha256Checksum,mimeType,capabilities(canAddChildren)'
ROOT = Path(__file__).resolve().parent
BASE = json.loads((ROOT / 'drive-baseline.json').read_text())
SCOPE = 'https://www.googleapis.com/auth/drive.file'
FOLDER_HASH = '50c5a8005c64397faf12b62370d966d7d50493f7033c6941ab22653341abea13'
APK_MIME = 'application/vnd.android.package-archive'
CONFIG = {}


def authorize():
    config = json.loads(os.environ.pop('NABDH_DRIVE_OAUTH'))
    data = urlencode({k: config[k] for k in ('client_id', 'client_secret', 'refresh_token')}
                     | {'grant_type': 'refresh_token'}).encode()
    req = Request('https://oauth2.googleapis.com/token', data=data)
    with build_opener(NoRedirect).open(req, timeout=30) as response:
        token = json.load(response)
    require(token['scope'].split() == [SCOPE] and token['token_type'].lower() == 'bearer')
    CONFIG.update(token=token['access_token'], folder=config['folder_id'])


def code(name):
    return int(re.fullmatch(r'nabdhgram-release-v([1-9][0-9]*)-[0-9][A-Za-z0-9._+-]*[.]apk', name)[1])


def candidate():
    script = (ROOT.parent / 'scripts/configure-release-versions.py').read_text()
    version = re.findall(r'next signed APK version code ([0-9]+);', script)
    label = re.findall(r'APP_VERSION_NAME=([0-9][A-Za-z0-9._+-]*)"', script)
    require(len(version) == len(label) == 1)
    name = f'nabdhgram-release-v{version[0]}-{label[0]}.apk'
    if code(name) <= code(BASE['apk']):
        sys.exit('Increase the signed release version above the pinned upgrade baseline before signing')
    return name


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def require(condition):
    if not condition:
        raise ValueError('Private release check failed')


def request(url, method='GET', data=None, headers=None):
    require(urlsplit(url).scheme == 'https' and urlsplit(url).netloc == 'www.googleapis.com')
    req = Request(url, data=data, method=method, headers=headers or {})
    if method != 'PUT':
        req.add_unredirected_header('Authorization', 'Bearer ' + CONFIG['token'])
    return build_opener(NoRedirect).open(req, timeout=180)


def metadata(file_id):
    require(re.fullmatch('[A-Za-z0-9_-]+', file_id))
    with request(API + '/' + file_id + '?' + urlencode({'fields': FIELDS})) as res:
        item = json.load(res)
    require(item['ownedByMe'] and item['shared'] is False and item['trashed'] is False)
    return item


def destination():
    require(hashlib.sha256(CONFIG["folder"].encode()).hexdigest() == FOLDER_HASH)
    folder = metadata(CONFIG['folder'])
    require(folder['name'] == 'NabdhGram' and folder['capabilities']['canAddChildren']
            and folder['mimeType'] == 'application/vnd.google-apps.folder')
    return folder['id']


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def matches(folder, name):
    query = f"'{folder}' in parents and trashed=false and name='{name}'"
    with request(API + '?' + urlencode({'q': query, 'fields': 'files(id),nextPageToken,incompleteSearch'})) as res:
        result = json.load(res)
    require(not result.get('nextPageToken') and not result.get('incompleteSearch'))
    return result['files']


def outputs(name):
    return {name: APK_MIME, name + '.sha256': 'text/plain', name + '.json': 'application/json'}


def session(name, folder, mime):
    info = json.dumps({'name': name, 'parents': [folder], 'mimeType': mime}).encode()
    # The final size is unknown until signing. Request the verification fields
    # in the completion response so no later metadata read needs a fresh token.
    query = urlencode({'uploadType': 'resumable', 'fields': FIELDS})
    with request('https://www.googleapis.com/upload/drive/v3/files?' + query,
                 'POST', info, {'Content-Type': 'application/json',
                                'X-Upload-Content-Type': mime}) as res:
        return res.headers['Location']


def upload(path, state):
    size = str(path.stat().st_size)
    url = state['urls'][path.name]
    # Treat the one-file session URL as a secret. Never send a stale bearer.
    with path.open('rb') as stream, request(url, 'PUT', stream,
            {'Content-Type': outputs(state['apk'])[path.name], 'Content-Length': size}) as res:
        item = json.load(res)
    require(item['ownedByMe'] and item['shared'] is False and item['trashed'] is False)
    require(item['parents'] == [state['folder']] and item['name'] == path.name
            and item['sha256Checksum'] == digest(path))


def prepare(ticket, check_only=False):
    authorize()
    folder = destination()
    items = matches(folder, BASE['apk'])
    require(len(items) == 1)
    old = metadata(items[0]['id'])
    require(old['parents'] == [folder] and old['name'] == BASE['apk']
            and old['sha256Checksum'] == BASE['sha256'])
    if check_only:
        return
    name = candidate()
    require(os.environ.get('BASELINE_SHA', '') in ('', BASE['sha256']))
    for output in outputs(name):
        require(not matches(folder, output))
    target = Path('upgrade-baseline/verified.apk')
    target.parent.mkdir(exist_ok=True)
    with request(API + '/' + old['id'] + '?alt=media') as res, target.open('xb') as out:
        shutil.copyfileobj(res, out)
    require(digest(target) == BASE['sha256'])
    urls = {n: session(n, folder, mime) for n, mime in outputs(name).items()}
    with ticket.open('x') as out:
        json.dump({'folder': folder, 'apk': name, 'urls': urls}, out)


def check_signer(report):
    signers = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})$', report, re.M)
    require([s.lower() for s in signers] == [BASE['certificate_sha256']])


def verify_baseline():
    tool = Path(os.environ['ANDROID_HOME']) / 'build-tools/36.0.0/apksigner'
    check_signer(subprocess.check_output([tool, 'verify', '--print-certs',
                                          'upgrade-baseline/verified.apk'], text=True))
    pin = os.environ['NABDH_RELEASE_CERT_SHA256'].replace(':', '').strip().lower()
    require(pin == BASE['certificate_sha256'])


def verify(path):
    require(path.name == candidate() and digest(path) == Path('apk-sha256.txt').read_text().split()[0])
    check_signer(Path('apk-signature.txt').read_text())
    for stage, name in [('baseline', BASE['apk']), ('upgraded', path.name), ('final', path.name)]:
        report = Path(f'card-android-evidence/signed/{stage}-package.txt').read_text()
        require(re.search(r'^ +versionCode=([0-9]+) ', report, re.M)[1] == str(code(name)))


def deliver(ticket, path):
    verify(path)
    state = json.loads(ticket.read_text())
    require(state['apk'] == path.name)
    ticket.unlink()
    sha = digest(path)
    checksum = Path(path.name + '.sha256')
    checksum.write_text(f'{sha}  {path.name}\n')
    record = Path(path.name + '.json')
    record.write_text(json.dumps(dict(BASE, apk=path.name, sha256=sha, commit=os.environ['GITHUB_SHA'],
                                      run=os.environ['GITHUB_RUN_ID'], upgraded_from=BASE['sha256']),
                                 indent=2) + '\n')
    for output in (path, checksum, record):
        upload(output, state)


def main():
    os.umask(0o077)
    ticket = Path(os.environ['RUNNER_TEMP']) / 'private-drive.json'
    action = sys.argv[1]
    if action in ('prepare', 'check'):
        prepare(ticket, action == 'check')
    elif action == 'baseline':
        verify_baseline()
    elif action == 'verify':
        verify(Path(sys.argv[2]))
    elif action == 'deliver':
        deliver(ticket, Path(sys.argv[2]))
    else:
        sys.exit('Unknown Drive command')
    print(f'Private Drive {action} verified')


if __name__ == '__main__':
    try:
        main()
    except HTTPError as error:
        sys.exit(f'Private Drive {sys.argv[1]} failed: HTTP {error.code}')
    except Exception as error:
        sys.exit('Private Drive operation failed: ' + type(error).__name__)
