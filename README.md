# Hotel room booking

A hotel booking system with a **Java** core and a plain **HTML, CSS and JavaScript** front end. There is no server and no API: the Java code is compiled to JavaScript with [TeaVM](https://teavm.org) and runs in the browser. Data is saved in the visitor's own browser (localStorage). The app starts empty, with no mock data.

## What it does

**Guests:** search rooms by dates, guests and type, see a live price with every discount and surcharge itemised, book, change dates, cancel (tiered refund), join a waitlist, and see last-minute gap deals.

**Staff (receptionist and admin):** dashboard with charts, a room timeline calendar, check-in and check-out with invoices and extra charges, desk bookings for walk-in guests, room and room-type management, maintenance blocking, guest records, waitlist, CSV export. The admin also edits pricing rules and refund policy and adds receptionists.

**Special features (all in Java):**

| Feature | How it works |
|---|---|
| Dynamic pricing | Base rate, weekend uplift, high-demand uplift when nights are nearly full, early-booking discount, then tax. Each price shows its breakdown. |
| Gap-night deals | A stay that exactly fills a short free window between two bookings of the same room gets a discount. Room assignment prefers rooms where it fits a gap, which avoids orphan nights. |
| Waitlist | Guests queue for sold-out dates. When a booking is cancelled, shortened, moved or a room is added or reopened, the oldest eligible request is booked automatically and the guest is notified. |
| Safe booking | Every change runs in a repository transaction: it validates, writes, and rolls the whole state back if anything fails. Overlap uses half-open date ranges, so check-out day equals the next check-in day. |

**Interface:** light and dark mode (follows the system, remembers the choice), SVG charts, hover and press effects, sounds from the Web Audio API with a mute button, toast and browser notifications, responsive layout, keyboard focus styles and reduced-motion support.

## Project layout

```
java/src/main/java/com/hotel/   model, repo, service, util, Api (JSON entry point), Main (TeaVM entry)
java/src/test/java/com/hotel/   JUnit 5 tests
web/                            index.html, css/, js/ (core, charts, views, app) and js/hotel.js (generated)
pom.xml                         Maven + TeaVM build
vercel.json                     serves web/ as a static site
.github/workflows/build.yml     tests, compiles Java to JS, commits web/js/hotel.js
```

## Deploy: GitHub, then Vercel

`web/js/hotel.js` is generated from the Java and is not in this folder yet. GitHub builds it for you, so you do not need Java installed.

1. Create a GitHub repository and push this whole folder to the `main` branch.
2. Open the **Actions** tab. The *Build Java to JavaScript* workflow runs the tests, compiles the Java, and commits `web/js/hotel.js` back to the repository. This takes a few minutes. If the repository's Actions permissions are read-only, enable *Read and write permissions* under Settings, Actions, General.
3. On [vercel.com](https://vercel.com), choose **Add New, Project**, import the repository and deploy. `vercel.json` already sets the output folder to `web`, with no build command.
4. Vercel redeploys on every push, including the one the workflow makes.

## Run locally

```
mvn package            # runs the tests and writes web/js/hotel.js
cd web && python3 -m http.server 8080
```

Open http://localhost:8080. Use Java 17 or newer.

## Notes

- Each visitor has their own data in their own browser. Nothing is shared between visitors or devices.
- Sign-in is a demo: passwords are salted and hashed, but the data lives in the visitor's browser, so this is not real security.
- Staff and guest accounts: the first screen creates the admin. The admin adds receptionists in Settings. Guests register themselves.
- "Delete all data" in Settings clears everything and returns to first-time setup.
