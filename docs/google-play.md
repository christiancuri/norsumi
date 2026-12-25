# Google Play

How norsumi gets to the Play Store: package `com.norsumi.app`, in the Firebolt Solutions account. Rules checked on
2026-12-25; open them again before submitting. `H/n` = `https://support.google.com/googleplay/android-developer/answer/n`.

## The risk: photo access

`READ_MEDIA_IMAGES` is only for apps whose **core function** needs broad access (H/14115180). Ours does: noticing each new
screenshot in the background, and showing all of them to clean up. The photo picker can do neither. So:

- the listing leads with exactly that, and says why the permission is asked;
- without the permission the app still works: share images to it, write notes, use the library;
- a consent screen comes before the permission (`ui/onboarding/ConsentScreen.kt`), and nothing is captured without a yes.

Declaration text (READ_MEDIA_IMAGES):

> norsumi is a screenshot organizer. Its core function is to find every new screenshot automatically, including while the
> app is closed, and file it in the user's library. Its Clean up screen shows all screenshots on the device so the user can
> review and delete them in bulk. The photo picker cannot do this: it only returns images picked by hand one session at a
> time, cannot notice new ones, and cannot delete. Of the
> images on the phone, only screenshots are opened or uploaded, and only after consent in the app.

## What the build no longer has

No foreground service (each type needs a declaration and a video), no notifications, no
`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, no self-update.

## Before submitting

- [x] Consent screen, privacy policy and terms linked in the app
- [x] Privacy policy with Firebolt Solutions, contact, retention, deletion
- [x] `/delete-account` page that works signed out
- [x] `./gradlew playBundle`, texts and pictures in `apps/android/store`
- [ ] Site deployed with those pages
- [ ] Review account: `node apps/android/store/review-account.mjs` (the owner runs it and pastes the password)

## In Play Console

1. Create app: "norsumi: screenshot organizer", en-US, App, Free. The owner accepts the declarations.
2. Leave the signing key Google makes. Register its SHA-1 as another Android OAuth client in the Google Cloud project
   `norsumi`, or Google sign-in fails for everybody from the store.
3. Internal testing: upload `dist/norsumi-<version>.aab`, install from Play on a phone, test Google sign-in and capture.
4. Store listing (en-US, pt-BR) from `apps/android/store`. Category: Productivity. Contact: contato@firebolt.solutions,
   https://norsumi.com.
5. App content, below. 6. Production, all countries. 7. Publishing overview: the owner approves the submission.

### App content

| Form                          | Answer                                 |
| ----------------------------- | -------------------------------------- |
| Sign in details               | `play-review@norsumi.com`, steps below |
| Target audience               | 18 and over                            |
| Ads / advertising ID          | No / No                                |
| Government, financial, health | No                                     |
| Privacy policy                | https://norsumi.com/privacy            |
| Account deletion              | https://norsumi.com/delete-account     |
| Photo and video permissions   | The declaration above                  |

Steps for the reviewer (limit 500):

> Tap "I already have an account" and sign in with the email and password. Read the consent screen, tap "Agree and
> continue", allow access to all photos and tap "Turn on auto-capture". Take a screenshot in any app: within about a
> minute it appears in Library with a title and category. Clean up: Settings > Clean up screenshots, swipe left to delete
> or right to keep, then review.

### Data safety

Collected, encrypted in transit, can be deleted, not shared (the companies in the privacy policy process it only for us):

| Type                                                               | Required | Why                                   |
| ------------------------------------------------------------------ | -------- | ------------------------------------- |
| Name, email address, user IDs                                      | Yes      | App functionality, account management |
| Photos                                                             | Optional | App functionality                     |
| Other user-generated content (notes, links, text read from images) | Optional | App functionality                     |

The IP address is used only to limit abuse and is not kept with the account.

## After approval

- Point `androidUrl` in `apps/web/src/config.ts` and the READMEs to the store, and remove the APKs from GitHub releases:
  apps are offered only in the store.
- Whoever has the APK (signed with our key) must uninstall it once. The library is on the server; the settings of the app
  and the list of screenshots kept in Clean up are lost.
