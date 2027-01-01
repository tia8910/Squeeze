# The support desk

Pro members start a chat in the app (Help and support, Not solved). The team answers at
**https://squeeze.fit/desk**. The server is `server/`, run by the same Cloudflare Worker that
hosts the website, and the page is `web/desk/`.

## Turning it on (once)

1. Cloudflare dashboard › **Workers & Pages** › **squeeze-site** › **Settings** › **Variables and Secrets** › **Add**.
2. Type **Secret**, name `SUPPORT_PASSWORD`, value: a long password of your own (12 characters or more).
3. **Deploy**.
4. Open https://squeeze.fit/desk, sign in, and tap the notifications button.

Until the password is set the desk takes no messages, and the app keeps the message and offers
email. Changing the password signs every browser out.

To have it like an app on Android: open the page in Chrome › menu › Add to Home screen.

## What is kept

Chats live in one SQLite Durable Object. A chat has a random id and key instead of a name, and
is deleted when either side deletes it, or 90 days after its last message.
Limits are at the top of `server/desk.ts`.
