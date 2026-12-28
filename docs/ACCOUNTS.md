# Turn accounts on

pova has sign up and log in pages, but they stay hidden until the app knows a Firebase project. The free **Spark** plan is
enough. Never add a payment card and never choose the Blaze plan: then there can be no bill.

## 1. Make the project

1. Open <https://console.firebase.google.com>, log in with your Google account and choose **Create a project**. Name it `pova`. You can switch Google Analytics off.
2. Open **Authentication → Get started → Sign-in method**, choose **Email/Password**, switch the first one on and save.
3. Open **Firestore Database → Create database**. Choose the place nearest to your users (it cannot be changed later) and **production mode**.
4. In Firestore, open **Rules**, replace everything with the text of [firestore.rules](firestore.rules) and choose **Publish**. Without this step nothing can be saved.

## 2. Tell the app

1. Open **Project settings** (the gear), and under **Your apps** choose the web sign `</>`. Any name will do; no hosting. You see a few lines with `apiKey` and `projectId`.
2. In the main folder of the source code, next to `gradle.properties`, make a file named `firebase.properties`:

```
key=the apiKey
project=the projectId
privacy=https://the address of your privacy page
```

3. For **Continue with Google** on phones:
   1. In **Authentication → Sign-in method**, switch **Google** on. Under **Web SDK configuration** you find the **Web client ID**. Add it to `firebase.properties` as `google=the Web client ID`.
   2. In **Project settings → Your apps**, add an **Android** app with the package name `com.pova.ui`, and under **SHA certificate fingerprints** the SHA-1 of the key the app is signed with. `./gradlew :app:signingReport` shows it. Without this Google refuses.
   3. Preview and debug builds are apps of their own: `com.pova.ui.preview` and `com.pova.ui.debug`, with the SHA-1 of the debug key.

4. Build the app again. The page now opens at the first start, and **Settings → Account** is there.

The API key is not a password: it only says which project is meant, and the rules above protect the data. The file is still kept out of Git.

## 3. The privacy page

Because the app keeps email addresses, people must be able to read what happens to them. [privacy.html](privacy.html) is a draft: fill
in the marked places, read it carefully, and put it online, for example for free with GitHub Pages. Its address goes into `privacy=`.

## What is kept online

One document for each account, with profiles (name, colour, drawn picture, kids or not), saved titles, own lists, watched titles and the place in each title. Each profile has its own; those of the first one have plain names (`saved`), the others end in the profile (`saved@p2`).
Never kept online: add-ons and their addresses, own photos, the PIN, downloads, and the Trakt, TMDB and MDBList keys. Passwords are handled by Firebase; pova never stores them.

When the free limits of a day are used up, logging in and syncing pause until the next day. Everything keeps working from the phone itself.
