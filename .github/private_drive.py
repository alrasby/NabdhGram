"""Transfer the signed candidate directly between the runner and private My Drive."""
import hashlib
import json
import os
import re
import shutil
import sys
from urllib.error import HTTPError
from pathlib import Path
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, build_opener, HTTPRedirectHandler

API = 'https://www.googleapis.com/drive/v3/files'
FIELDS = 'id,name,shared,trashed,ownedByMe,parents,sha256Checksum,mimeType,capabilities(canAddChildren)'
APK = 'nabdhgram-release-v74369-13.4.6.apk'
BASE = 'nabdhgram-release-v74349-13.4.6.apk'
SHA = '0d075f8d2ca821129693a7dfec185e22d49a7be7b1b1c89013904afba256af8b'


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
        req.add_unredirected_header('Authorization', 'Bearer ' + os.environ['DRIVE_TOKEN'])
    return build_opener(NoRedirect).open(req, timeout=180)


def metadata(file_id):
    require(re.fullmatch('[A-Za-z0-9_-]+', file_id))
    with request(API + '/' + file_id + '?' + urlencode({'fields': FIELDS})) as res:
        item = json.load(res)
    require(item['ownedByMe'] and item['shared'] is False and item['trashed'] is False)
    return item


def destination():
    old = metadata(os.environ['BASELINE_ID'])
    require(old['name'] == BASE and old['sha256Checksum'] == SHA and len(old['parents']) == 1)
    folder = metadata(old['parents'][0])
    require(folder['name'] == 'NabdhGram' and folder['capabilities']['canAddChildren'])
    return folder['id']


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def absent(folder, name):
    query = f"'{folder}' in parents and trashed=false and name='{name}'"
    with request(API + '?' + urlencode({'q': query, 'fields': 'files(id),nextPageToken,incompleteSearch'})) as res:
        result = json.load(res)
    require(not result['files'] and not result.get('nextPageToken') and not result.get('incompleteSearch'))


MIME = {APK: 'application/vnd.android.package-archive', APK + '.sha256': 'text/plain'}


def session(name, folder):
    mime = MIME[name]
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
            {'Content-Type': MIME[path.name], 'Content-Length': size}) as res:
        item = json.load(res)
    require(item['ownedByMe'] and item['shared'] is False and item['trashed'] is False)
    require(item['parents'] == [state['folder']] and item['name'] == path.name
            and item['sha256Checksum'] == digest(path))


def main():
    os.umask(0o077)
    ticket = Path(os.environ['RUNNER_TEMP']) / 'private-drive-74369.json'
    if sys.argv[1] == 'prepare':
        folder = destination()
        absent(folder, APK)
        absent(folder, APK + '.sha256')
        with ticket.open('x') as out:
            json.dump({'folder': folder, 'urls': {n: session(n, folder) for n in MIME}}, out)
        target = Path('upgrade-baseline/verified.apk')
        target.parent.mkdir(exist_ok=True)
        with request(API + '/' + os.environ['BASELINE_ID'] + '?alt=media') as res, target.open('xb') as out:
            shutil.copyfileobj(res, out)
        require(digest(target) == SHA)
    else:
        require(sys.argv[1] == 'deliver')
        path = Path(sys.argv[2])
        require(path.name == APK and digest(path) == Path('apk-sha256.txt').read_text().split()[0])
        checksum = Path(APK + '.sha256')
        checksum.write_text(f'{digest(path)}  {APK}\n')
        state = json.loads(ticket.read_text())
        ticket.unlink()
        upload(path, state)
        upload(checksum, state)
    print('Private Drive transfer verified')


if __name__ == '__main__':
    try:
        main()
    except HTTPError as error:
        sys.exit(f'Private Drive {sys.argv[1]} failed: HTTP {error.code}')
    except Exception as error:
        sys.exit('Private Drive operation failed: ' + type(error).__name__)
