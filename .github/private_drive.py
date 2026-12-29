"""Transfer the signed candidate directly between the runner and private My Drive."""
import hashlib
import json
import os
import re
import shutil
import sys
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


def session(name, mime, folder, size):
    info = json.dumps({'name': name, 'parents': [folder], 'mimeType': mime}).encode()
    with request('https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable',
                 'POST', info, {'Content-Type': 'application/json', 'X-Upload-Content-Length': size,
                                'X-Upload-Content-Type': mime}) as res:
        return res.headers['Location']


def upload(path, mime, folder):
    require(destination() == folder)
    absent(folder, path.name)
    size = str(path.stat().st_size)
    url = session(path.name, mime, folder, size)
    with path.open('rb') as stream, request(url, 'PUT', stream,
                                            {'Content-Type': mime, 'Content-Length': size}) as res:
        item = metadata(json.load(res)['id'])
    require(item['parents'] == [folder] and item['name'] == path.name and item['sha256Checksum'] == digest(path))


def main():
    os.umask(0o077)
    folder = destination()
    if sys.argv[1] == 'prepare':
        absent(folder, APK)
        absent(folder, APK + '.sha256')
        # Check write scope before signing. No bytes sent, unused session expires.
        session(APK, 'application/vnd.android.package-archive', folder, '1')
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
        upload(path, 'application/vnd.android.package-archive', folder)
        upload(checksum, 'text/plain', folder)
    print('Private Drive transfer verified')


if __name__ == '__main__':
    try:
        main()
    except Exception as error:
        sys.exit('Private Drive operation failed: ' + type(error).__name__)
