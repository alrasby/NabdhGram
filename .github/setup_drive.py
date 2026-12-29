"""One-time local authorization for the NabdhGram GitHub Actions workflow."""
import getpass
import hashlib
import json
import os
import secrets
import subprocess
import sys
import time
import webbrowser
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import Request, urlopen

import private_drive as drive

ORIGIN = 'http://localhost:8765'
REDIRECT = ORIGIN + '/callback'
REPO = 'alrasby/NabdhGram'
PAGE = """<!doctype html><meta charset=utf-8><title>NabdhGram</title>
<h2>Connect NabdhGram</h2>
<p>Select the private NabdhGram folder, then its signed 74369 APK. Only choose these two items.</p>
<button disabled id="pick">Select NabdhGram folder</button><p id="msg"></p>
<script src="https://apis.google.com/js/api.js"></script><script>
const cfg=CONFIG_PLACEHOLDER;
let folder=null;
const button=document.getElementById('pick'), statusText=document.getElementById('msg');
gapi.load('picker',()=>button.disabled=false);
button.onclick=()=>{
  const view=new google.picker.DocsView(google.picker.ViewId.DOCS).setIncludeFolders(true);
  if(!folder) view.setSelectFolderEnabled(true).setMimeTypes('application/vnd.google-apps.folder');
  else view.setParent(folder);
  new google.picker.PickerBuilder().setOAuthToken(cfg.access).setAppId(cfg.project)
    .setDeveloperKey(cfg.key).addView(view).setCallback(async data=>{
      if(data.action!=='picked') return;
      const doc=data.docs[0];
      if(doc.name!==(folder?cfg.apk:'NabdhGram')) {statusText.textContent='Wrong selection';return;}
      if(!folder) {folder=doc.id; button.textContent='Select '+cfg.apk;return;}
      button.disabled=true;
      const r=await fetch('/save',{method:'POST',headers:{'Content-Type':'application/json'},
        body:JSON.stringify({nonce:cfg.nonce,folder,apk:doc.id})});
      statusText.textContent=await r.text();
    }).build().setVisible(true);
};
</script>"""


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass  # Never log OAuth callback URLs.

    def reply(self, text, status=200, location=None):
        self.send_response(status)
        self.send_header('Content-Type', 'text/html; charset=utf-8')
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Referrer-Policy', 'strict-origin')
        self.send_header('X-Frame-Options', 'DENY')
        if location:
            self.send_header('Location', location)
        self.end_headers()
        self.wfile.write(text.encode())

    def do_GET(self):
        if self.headers.get('Host') != 'localhost:8765':
            return self.reply('Rejected', 403)
        url = urlsplit(self.path)
        if url.path == '/callback' and not state.get('refresh_token'):
            try:
                query = parse_qs(url.query)
                drive.require(secrets.compare_digest(query['state'][0], nonce))
                body = urlencode(dict(client, code=query['code'][0], redirect_uri=REDIRECT,
                                      grant_type='authorization_code')).encode()
                with urlopen(Request('https://oauth2.googleapis.com/token', data=body), timeout=30) as res:
                    tokens = json.load(res)
                drive.require(tokens['scope'].split() == [drive.SCOPE])
                state['refresh_token'] = tokens['refresh_token']
                state['access'] = tokens['access_token']
            except Exception:
                return self.reply('Authorization failed. Check scope and web client settings.', 400)
            return self.reply('', 303, '/picker/' + nonce)
        if url.path == '/picker/' + nonce and 'access' in state:
            config = dict(access=state['access'], project=project, key=key,
                          nonce=nonce, apk=drive.BASE['apk'])
            return self.reply(PAGE.replace('CONFIG_PLACEHOLDER', json.dumps(config).replace('<', r'\u003c')))
        self.reply('Not found', 404)

    def do_POST(self):
        try:
            drive.require(self.path == '/save' and self.headers.get('Origin') == ORIGIN and
                          self.headers.get('Host') == 'localhost:8765')
            size = int(self.headers['Content-Length'])
            drive.require(0 < size < 4096)
            selection = json.loads(self.rfile.read(size))
            drive.require(secrets.compare_digest(selection['nonce'], nonce))
            folder = selection['folder']
            drive.require(hashlib.sha256(folder.encode()).hexdigest() == drive.FOLDER_HASH)
            config = dict(client, refresh_token=state['refresh_token'], folder_id=folder)
            os.environ['NABDH_DRIVE_OAUTH'] = json.dumps(config)
            drive.prepare(None, check_only=True)
            drive.require(drive.matches(folder, drive.BASE['apk']) == [{'id':selection['apk']}])
            subprocess.run(['gh', 'secret', 'set', 'NABDH_DRIVE_OAUTH', '--repo', REPO],
                           input=json.dumps(config), text=True, check=True)
        except Exception:
            return self.reply('No confirmed setup. Check folder, APK, permissions and GitHub CLI.', 400)
        state['done'] = True
        self.reply('Verified and saved. Close this tab.')


if __name__ == '__main__':
    subprocess.run(['gh', 'auth', 'status', '--hostname', 'github.com'],
                   check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    web = json.loads(Path(sys.argv[1]).read_text())['web']
    drive.require(REDIRECT in web['redirect_uris'])
    client = {k: web[k] for k in ('client_id', 'client_secret')}
    project = client['client_id'].split('-')[0]
    drive.require(project.isdigit())
    key = getpass.getpass('Google Picker API key (hidden): ').strip()
    nonce, state = secrets.token_urlsafe(32), {}
    params = dict(client_id=client['client_id'], redirect_uri=REDIRECT, response_type='code',
                  scope=drive.SCOPE, access_type='offline', prompt='consent', state=nonce)
    with HTTPServer(('127.0.0.1', 8765), Handler) as server:
        server.timeout = 2
        end = time.monotonic() + 900
        webbrowser.open('https://accounts.google.com/o/oauth2/v2/auth?' + urlencode(params))
        while not state.get('done') and time.monotonic() < end:
            server.handle_request()
        if not state.get('done'):
            sys.exit('Authorization not completed in 15 minutes')
    print('Saved NABDH_DRIVE_OAUTH. Run Verify private Drive connection on main.')
