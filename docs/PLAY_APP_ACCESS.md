# Google Play App Access

These instructions apply to the offline demo in the Play bundle from signed build #23 (version code 73761). Use that bundle on the internal track for demo testing. The closed-test bundle starts with standard Telegram sign-in and requires a reachable phone number and Telegram verification. Any submission of the closed-test bundle needs reviewer access that works on that bundle.

Select **Yes** because live Telegram features require a Telegram account.

Use **NabdhGram offline demo** as the instruction name. Leave username and password blank for this demo entry.

## Other information required to access your app

> From the welcome screen, tap Try demo. No account, password, verification code, or internet connection is required. Open Sample chat to view a sample conversation, Catch Me Up to view its recap, or File Guardian to check the two bundled sample files. Back returns to the welcome screen. This demo uses sample data. Live Telegram messaging and calls require a Telegram account and are outside this demo.

Use these instructions after verifying Try demo in the build submitted for review. If Google requests access to live messaging or calls, provide a separately verified access method for those features.

## Optional networked review sandbox

The isolated service runs from `review-sandbox` with Node 22 or newer. Set `REVIEW_ORIGIN` to its HTTPS reverse-proxy origin (with WebSocket upgrades enabled), and set `REVIEW_PASSWORD` and `PARTNER_PASSWORD` as distinct private secrets of at least 16 characters. Start with `npm ci --ignore-scripts` and `npm start`. The service listens on `PORT` (default: 8080). `GET /health` is suitable for the service health check. Do not put passwords in the app, URL, source repository, or build logs.

The repository’s `render.yaml` provisions one free Render web service from `review-sandbox`. It uses Render’s assigned HTTPS origin and independently generated passwords. The project has no database or disk and automatic deployment is off. A dormant free service can take about a minute to wake, so test a sign-in from a cold service before entering the details in Play Console.

Use the private signed Play flow with `play_review_demo=true` and `play_review_sandbox_url` set to the hosted HTTPS origin. The direct APK has no reviewer entry. When the origin is omitted, Play's demo mode still opens the offline samples. In the configured Play bundle the welcome screen has **Reviewer access**, with access to offline samples in its toolbar.

Before completing the Play declaration, install the intended Play build cleanly and verify:

- Sign in as **Reviewer** with the test password held by the owner, then open **Test assistant** and verify both a text reply and audio returned by **Start voice call**. Use headphones for the loopback test.
- Sign in as **Test partner** on a second device, select **Test partner** on the review device, and verify messages in both directions. Start a call, answer on the second device, speak from each side, and end it.
- Close both sessions, repeat the review sign-in, and confirm the normal Telegram entry and accounts are unaffected. Ensure the host and reviewer test account remain available for the review window.

In Google Play, label the entry as a dedicated **NabdhGram reviewer environment** and describe which features the reviewer can exercise. It uses isolated test data and separate credentials, and does not provide access to Telegram accounts or the Telegram network. If Google requires live Telegram-network access, this sandbox alone cannot satisfy that requirement.
