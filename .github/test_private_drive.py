import hashlib
import io
import json
import os
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import private_drive as d


class TestDrive(unittest.TestCase):
    def test_refresh(self):
        cfg = dict(client_id='client', client_secret='fixture', refresh_token='fixture', folder_id='folder')
        for scope in (d.SCOPE, 'https://www.googleapis.com/auth/drive', d.SCOPE + ' extra'):
            with patch.dict(os.environ, NABDH_DRIVE_OAUTH=json.dumps(cfg)), patch.dict(d.CONFIG), \
                    patch.object(d, 'build_opener') as opener:
                opener.return_value.open.return_value = io.BytesIO(json.dumps(dict(
                    scope=scope, access_token='test', token_type='Bearer')).encode())
                if scope == d.SCOPE:
                    d.authorize()
                    self.assertEqual(d.CONFIG['token'], 'test')
                    request = opener.return_value.open.call_args.args[0]
                    self.assertIn(b'grant_type=refresh_token', request.data)
                    self.assertEqual(request.full_url, 'https://oauth2.googleapis.com/token')
                else:
                    with self.assertRaises(ValueError):
                        d.authorize()
                self.assertNotIn('NABDH_DRIVE_OAUTH', os.environ)

    def test_folder_and_sharing(self):
        with patch.dict(d.CONFIG, folder='elsewhere'), self.assertRaises(ValueError):
            d.destination()
        with patch.object(d, 'request', return_value=io.BytesIO(
                b'{"ownedByMe":true,"shared":true,"trashed":false}')), self.assertRaises(ValueError):
            d.metadata('shared')

    def test_version(self):
        with patch.object(Path, 'read_text', return_value='APP_VERSION_NAME=13.4.6" next signed APK version code 74369;'):
            with self.assertRaises(SystemExit):
                d.candidate()
        with patch.object(Path, 'read_text', return_value='APP_VERSION_NAME=13.4.6" next signed APK version code 74379;'):
            self.assertEqual(d.candidate(), 'nabdhgram-release-v74379-13.4.6.apk')

    def test_signer(self):
        line = 'Signer #1 certificate SHA-256 digest: '
        d.check_signer(line + d.BASE['certificate_sha256'])
        for bad in ['', line + 'a'*64, (line + d.BASE['certificate_sha256'] + '\n')*2]:
            with self.assertRaises(ValueError):
                d.check_signer(bad)

    def test_private_delivery(self):
        start = Path.cwd()
        with tempfile.TemporaryDirectory() as td, patch.dict(os.environ, GITHUB_SHA='rev', GITHUB_RUN_ID='1',
                                                             BASELINE_SHA=''), patch.dict(d.BASE):
            os.chdir(td)
            try:
                name = 'nabdhgram-release-v74379-13.4.6.apk'
                d.BASE['sha256'] = hashlib.sha256(b'old').hexdigest()
                old = dict(id='old', name=d.BASE['apk'], parents=['folder'], sha256Checksum=d.BASE['sha256'])
                ticket = Path('ticket')
                def lookup(folder, key):
                    return [{'id':'old'}] if key == old['name'] else []
                with patch.object(d, 'authorize'), patch.object(d, 'destination', return_value='folder'), \
                        patch.object(d, 'metadata', return_value=old), patch.object(d, 'matches', lookup), \
                        patch.object(d, 'candidate', return_value=name), patch.object(d, 'request', return_value=io.BytesIO(b'old')), \
                        patch.object(d, 'session', return_value='session'):
                    d.prepare(ticket)
                    self.assertEqual(len(json.loads(ticket.read_text())['urls']), 3)
                    path = Path(name)
                    path.write_bytes(b'new')
                    Path('apk-sha256.txt').write_text(d.digest(path))
                    Path('apk-signature.txt').write_text('Signer #1 certificate SHA-256 digest: '+d.BASE['certificate_sha256'])
                    out = Path('card-android-evidence/signed')
                    out.mkdir(parents=True)
                    for stage, version in [('baseline',74369),('upgraded',74379),('final',74379)]:
                        (out / (stage+'-package.txt')).write_text(f'  versionCode={version} minSdk=24')
                    with patch.object(d,'upload') as send:
                        d.deliver(ticket, path)
                        self.assertEqual(send.call_count, 3)
                        record = json.loads(Path(name+'.json').read_text())
                        self.assertEqual(record['sha256'],d.digest(path))
                        self.assertEqual(record['certificate_sha256'],d.BASE['certificate_sha256'])
                        self.assertEqual(Path(name+'.sha256').read_text(),d.digest(path)+'  '+name+'\n')
                        path.write_bytes(b'changed')
                        with self.assertRaises(ValueError):
                            d.verify(path)
            finally:
                os.chdir(start)


if __name__ == '__main__':
    unittest.main()
