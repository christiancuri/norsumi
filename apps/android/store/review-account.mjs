import { randomInt } from "node:crypto";
import { existsSync, renameSync, writeFileSync } from "node:fs";
import { homedir } from "node:os";
import { join } from "node:path";

/**
 * Makes the account that Google's reviewers sign in with, on the real server,
 * with a note and a link in it. The password goes to a file only you can read,
 * never to the terminal: paste it into Play Console, App content, Sign in
 * details. Run: node apps/android/store/review-account.mjs
 */
const server = process.env.NORSUMI_SERVER ?? "https://norsumi.com";
const target =
  process.env.REVIEW_FILE ??
  join(homedir(), ".norsumi-android", "play-review.txt");
const email = "play-review@norsumi.com";

if (existsSync(target)) {
  console.log(`${target} already exists: nothing was created`);
  process.exit(0);
}

/** No characters that look alike: a person may copy this by hand. */
const ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789";
const password = Array.from(
  { length: 20 },
  () => ALPHABET[randomInt(ALPHABET.length)],
).join("");

async function post(path, body, token) {
  const answer = await fetch(`${server}/api${path}`, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(token && { authorization: `Bearer ${token}` }),
    },
    body: JSON.stringify(body),
  });
  if (!answer.ok) {
    console.error(`${path}: the server answered ${answer.status}`);
    process.exit(1);
  }
  return answer.json();
}

// Saved before the account exists: if the answer got lost, the password is in
// the .pending file.
const pending = `${target}.pending`;
writeFileSync(pending, `${email}\n${password}\n`, { mode: 0o600 });
const session = await post("/auth/register", {
  email,
  password,
  name: "Google Play review",
});
renameSync(pending, target);
const token = session.accessToken;
await post(
  "/items/note",
  { text: "Trip packing list\nSunscreen\nWater bottle\nCamera" },
  token,
);
await post("/items/link", { url: "https://developer.android.com/" }, token);
console.log(`${email}: created. Password saved in ${target}`);
