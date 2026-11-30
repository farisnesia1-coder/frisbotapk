# FRISS Control Panel — EdgeOne Pages

FRISS Assist's existing APK/build files are left untouched. The admin dashboard is served at:

- `/control-panel/`
- API base: `/control-panel/api`
- Public license validation: `POST /control-panel/api/license/verify`
- Public app configuration: `GET /control-panel/api/app-config`

## EdgeOne project settings

1. Import this repository into EdgeOne Pages.
2. Set the project root to the repository root.
3. Use the Node.js Cloud Functions runtime (the API entry is under `cloud-functions/`).
4. Install dependencies from the root `package.json` (it includes `@edgeone/pages-blob`).
5. Add these environment variables in EdgeOne project settings:
   - `ADMIN_USERNAME`: set this to `frisadmin` for the requested admin login.\n   - `ADMIN_PASSWORD`: unique password, at least 12 characters.
   - `SESSION_SECRET`: random secret, at least 32 characters.
   - `DATA_ENCRYPTION_KEY`: 64 hexadecimal characters (32 bytes).
6. Deploy, then open `https://YOUR-DOMAIN/control-panel/`.

Generate a data encryption key with a trusted local Node.js environment:
`node -e "console.log(require('crypto').randomBytes(32).toString('hex'))"`

Do not put real secrets in GitHub, HTML, JavaScript, or the APK. Do not reuse any API key that has previously been pasted into a chat or committed to a repository; rotate it first.

## Storage

The backend stores the panel's database JSON in the EdgeOne Blob namespace `friss-control-panel`, with strong-consistency reads. The namespace is created automatically on the first API request.

## Notes

- This is an initial EdgeOne adaptation, not a claim of production security certification. Add persistent login rate limiting, monitoring, and a tested recovery/backup process before using it for valuable accounts.
- The API Manager encrypts the provider key at rest. The server-side `/ai/chat` route validates the license and device before proxying requests to `enrai.web.id`; the API key is never sent to the APK.\n- Configure `ADMIN_USERNAME` to the username selected by the owner. Keep all admin credentials in EdgeOne environment variables, never in repository files.\n- OTA metadata (latest version, changelog, update URL, and forced-update flag) is served by `/app-config`. Android APK binary updates still require a signed APK delivery flow and matching signing key.
- The Android app must call `/control-panel/api/license/verify` and `/control-panel/api/app-config` to use the license and server-config features. Confirm the current APK client is wired to those endpoints before distributing it.
- Static assets are under `control-panel/`; keep the folder path when deploying.
