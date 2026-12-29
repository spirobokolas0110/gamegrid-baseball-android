# GameGrid Baseball for Android

Lineups and live scoring at the ballpark: the Game Management part of GameGrid Baseball as an app. Kotlin and Jetpack Compose, Android 8.0 or
newer. The iPhone app is a separate project, `gamegrid-baseball-iphone`. Its application id and its
storage names are its own, so it can be installed next to the other GameGrid app; under the icon it says "GG Baseball".

## What it does

| Sign in as | You can |
|---|---|
| Team admin (team login) | See your own games. Enter your lineup until the game starts: who is there, the batting order, positions and numbers, and new players. Assign the scorekeeper of home games. |
| Scorekeeper admin | See the games of every league and assign their scorekeepers, or yourself: then you score the game like a scorekeeper. |
| Scorekeeper | Score the games you are assigned to: both lineups, every play with its outs, runs and runs batted in, the half innings, extra innings too, and the end of the game with its winning, losing and saving pitcher. |
| Umpire in chief | See the games of every league, without their players, and assign umpires. Add umpires who aren't in the list yet. |

League admins, super admins, managers and read-only users are refused: they use the website.

* Only the scorekeeper who is assigned to a game can start it.
* The batter whose turn it is and the pitcher are filled in. Outs, runs batted in and earned runs follow from the result, and can be changed.
* A play that was forgotten can be added to an earlier half inning. A half inning can end before three outs.
* While a game is live, the screen stays on and the game is refreshed every 10 seconds.
* Without a connection nothing can be saved. A play stays filled in to try again, and is never stored twice.
* A sign-in lasts 30 days, or until the password changes or the account is disabled.

## The API

The app only calls `/api/game-management/v1` of GameGrid (see its README and Swagger UI). It signs in with
`POST /api/game-management/v1/login`; that token opens nothing else in GameGrid. **It needs a GameGrid version that has this call.**

## Run it

1. Start GameGrid on this computer (`mvn spring-boot:run`, port 9191).
2. Open this folder in Android Studio, choose an emulator, and press Run. Or without Android Studio (needs a JDK 17 or 21 in `JAVA_HOME`,
   and the SDK's folder in `local.properties`: `sdk.dir=/Users/you/Library/Android/sdk`):

```bash
./gradlew installDebug
```

The debug app starts with `http://10.0.2.2:9191`, which is this computer seen from the emulator. On a real phone, tap **Server** on the
sign-in screen and enter this computer's address, such as `192.168.1.20:9191`.

The release app starts with `https://baseball.gamegrid.ca`: **change `SERVER` in `app/build.gradle.kts` to your real address before you
publish.** The release app only makes encrypted connections; the debug app also accepts http on `localhost` and private networks.

## Tests

```bash
./gradlew testDebugUnitTest lintDebug
```

One test plays a whole game against a running GameGrid and is skipped without these variables. **Use a test database**: it adds a player
and changes a game. The team needs a home game that hasn't started, and the scorekeeper must be allowed in that league. `_ADMIN` is a scorekeeper admin.

```bash
export GAMEGRID_LIVE_URL=http://localhost:9290
export GAMEGRID_LIVE_TEAM=user:password GAMEGRID_LIVE_ADMIN=user:password GAMEGRID_LIVE_SCOREKEEPER=user:password GAMEGRID_LIVE_CHIEF=user:password
```

## Where is what

`app/src/main/java/ca/gamegrid/games`

| Folder | Content |
|---|---|
| `core` | The API and its data, who is signed in (token encrypted with the Android keystore), the rules for entering lineups and plays |
| `ui` | The screens: sign-in, list of games, game, lineup, play, end of the game |

## Before Google Play

A Google Play developer account, a signing key (keep it out of git), the application id `ca.gamegrid.baseball` (or your own), the release
server, a privacy policy (names and numbers of players, some of them minors), and a test account for the review.
`./gradlew bundleRelease` builds the file to upload.

## Look

The app looks like the GameGrid website: navy, light blue, the red of the seams, the lines of a ballpark and the Barlow fonts. Colours, fonts, the logo,
the ballpark and the scoreboard digits are all in `app/src/main/java/ca/gamegrid/games/ui/Brand.kt`, so a change of brand starts there. Light and dark follow the phone.
The Barlow fonts are free to use in apps; their license is in `app/src/main/assets/licenses`.

## Languages

English and French, switched with **EN | FR** at the top of the sign-in, games and game screens. At first the app follows the phone's language.
The translations are in `app/src/main/assets/i18n/fr.json`: the English text is the key. To add a language, copy that file to e.g. `es.json` and translate the values;
it appears in the switch by itself. In the code, texts go through `tr("…")` (`core/Language.kt`), and a test fails when a translation is missing or no longer used.
Errors and warnings from GameGrid arrive in the chosen language.
