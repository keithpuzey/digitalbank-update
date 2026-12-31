# Demo scripts and flows for BlazeMeter, Perfecto and Perfecto AI

This guide shows how to use the 16 demos, the three mobile apps and the demo controls as a test target. Each flow lists the setup, what to do and what to point out.

## 1. What you have

| Piece | What it is for |
|---|---|
| 16 web demos | DigiShop, DigiTravel, DigiGrocer, DigiHealth, DigiCover, DigiMobile, DigiShip, DigiGov, DigiPower, DigiForge, DigiStream, DigiHomes, DigiCRM, plus the new DigiEvents, DigiDelivery and DigiWallet |
| Demo controls | Make any demo slow, failing, busy, drifting or visually broken, and switch the services behind it between built-in and virtual |
| External services | Payment gateway, identity check, insurance eligibility and courier dispatch, each switchable to a virtual service |
| Mobile apps | DigiShop, DigiHealth and DigiDelivery for Android and iOS, with the same accessibility ids |
| Windows client | Perforce Demos desktop app, with all 16 demos |
| Scripts | `demo-scripts/taurus` (load tests), `demo-scripts/controls.sh` (control the demos from a script), `demo-scripts/perfecto/README.md` (ids for mobile and web tests) |

## 2. The control panel in one minute

Open Demo controls from the user menu (administrators only). Presets change several controls at once:

| Preset | What it does | Best for |
|---|---|---|
| All clean | Everything normal | Starting and resetting between demos |
| Traffic surge | Capacity limit of 25 and some delay on DigiEvents, DigiShop, DigiDelivery and DigiGrocer | BlazeMeter load and stress stories |
| Slow back end | Every demo about 1.5 seconds slower | Showing response-time degradation and thresholds |
| Slow, flaky payments | The payment gateway is slow and fails one call in four | Showing how a dependency hurts the whole journey |
| Payment gateway down | Every payment call fails | Showing a virtual service taking over |
| UI drift | Element ids change in every demo | Perfecto AI self-healing |
| Visual defects | Misaligned buttons, clipped titles, overlaps, low contrast | Perfecto AI visual validation |

From a script: `./controls.sh preset surge`, `./controls.sh preset clean`, `./controls.sh state`, `./controls.sh calls`.

Built-in service behaviour is predictable so tests can rely on it: a payment whose cents are .13 is declined, an amount over 5000 is declined, a name containing FAIL fails the identity check, REVIEW goes to manual review, and a user name containing "uninsured" is not eligible for a DigiHealth booking or cost estimate.

## 3. BlazeMeter stories

### 3.1 Flash sale (load and stock integrity)
Demo: DigiEvents. Script: `taurus/events-flash-sale.yml`.
1. Run **All clean**. Show the flash-sale show: 40 tickets, 4 per order.
2. Run the script with 40 users. Many buyers go for 40 tickets.
3. Point out: some buyers win, the rest see "not enough tickets", nobody gets a 500, and tickets left never goes below zero (check Tickets left on the DigiEvents overview).
4. Run **Traffic surge** and run again: the capacity limit returns 503 with a Retry-After, which is what an overloaded site looks like.
Message: find the breaking point before the customers do, and prove stock control under contention.

### 3.2 A slow dependency (root cause)
Demos: DigiShop, DigiDelivery. Scripts: `taurus/shop-checkout.yml`, `taurus/delivery-lunch-rush.yml`.
1. Baseline run with **All clean**. Note checkout and pay timings.
2. Apply **Slow, flaky payments** and repeat. Only the steps that touch payments slow down and some fail.
3. Open the recent calls table on the control panel: every call to the payment gateway, its time and result. This is the evidence that the slowness is the dependency, not the demo.
Message: load tests show the symptom; correlating with the dependency shows the cause.

### 3.3 Service Virtualization takes over the payment gateway
1. Apply **Payment gateway down**. Buying tickets or paying for an order now fails with a clear message.
2. In BlazeMeter, create a virtual service for the payment gateway (record against `/bank/ext`, or build it from the operations `POST /payments/authorize` and `/payments/refund`).
3. On the control panel set Payment gateway to External and enter the virtual service address. Repeat the purchase: it works again, and the calls table shows mode External.
4. Show test data variants in the virtual service: approve, decline (cents .13), slow answer.
Message: test your system when its dependencies are unavailable, expensive or unpredictable.

### 3.4 Onboarding outcomes without real identity checks
Demo: DigiWallet. Script: `taurus/wallet-onboarding.yml`.
1. Show one application each for Alex Sample (verified), Fail Person (rejected) and Review Person (manual review).
2. In the web app, sign in as an administrator and approve the manual review: the wallet is created.
3. Switch the identity check to External and have the virtual service answer each outcome.
Message: edge-case outcomes that are hard to get from a real provider are easy with virtualization.

### 3.5 Read and write mix for tracking
Demo: DigiDelivery. Script: `taurus/delivery-lunch-rush.yml`.
The script orders and then polls the order every 4 seconds, as the mobile app does. Orders move from placed to delivered by themselves within about three minutes, so the polling shows changing data. Use it to show a realistic mix of writes and frequent reads, and to size the polling interval.

### 3.6 Real-time co-pay estimates under load
Demo: DigiHealth. Script: `taurus/health-billing.yml`.
1. Run **All clean** and open the DigiHealth price list as a patient: Estimate my cost for an MRI (deductible and co-insurance) and for an office visit (flat co-pay). Each estimate calls the insurer eligibility service.
2. Run the script with 25 users. Every estimate returns the patient's share and the insurer's share.
3. Point the eligibility service at a Service Virtualization service that is slow, then set the `insurer-down` flag on one user: the estimate fails with a clear message instead of a wrong number.
4. Set `coverage-lapsed` on a user to show the fall-back to the self-pay price.
Message: a pricing answer that depends on an insurer is only as good as the slowest insurer, so test and virtualise that dependency.

## 4. Perfecto stories (real devices)

Install the DigiShop, DigiHealth or DigiDelivery app. Ids are in `perfecto/README.md` and are identical on Android and iOS.

| Story | App | Flow | Point out |
|---|---|---|---|
| Buy and pay on a phone | DigiShop | Sign in, search a product, add to basket, check out, open the order, Pay now | The same script runs on Android and iOS thanks to shared ids; payment goes through the external service |
| Book a visit | DigiHealth | Sign in as a patient, open Appointments, book (pick a slot, visit type, reason), see it listed | Server-driven forms; try a user whose name contains "uninsured" to see the eligibility message |
| Switch scenario | DigiHealth | On Home, switch Patient to Doctor and back | The same app serves several roles |
| Order and track | DigiDelivery | Add dishes, use my location, place order, watch the status and the courier move | Real GPS on a real device; set a location in Perfecto to move the delivery point |
| Biometric unlock | Any | Sign in once, close the app, reopen and unlock with a fingerprint or face | Perfecto can inject biometrics |
| Poor network | DigiDelivery | Order while a network profile with high latency is active | The app's own messages for slow or failed calls |
| Surge on a device | DigiShop | Apply **Traffic surge** and open the app | A real user's view of a busy back end (503 message) |

## 5. Perfecto AI stories

### 5.1 Self-healing on UI drift
1. With **All clean**, record or create a web test against DigiShop (for example search, add to basket, open basket).
2. Apply **UI drift**: every button, link and field gets a new id suffix each time you save the preset.
3. Re-run the test. A conventional script fails on the missing ids; Perfecto AI finds the elements by what they are and carries on.
4. Save the preset again (new suffix) and re-run to show it keeps working.

### 5.2 Visual validation
1. Capture a baseline of the DigiShop home and a list page with **All clean**.
2. Apply **Visual defects** (or tick single defects on the control panel: misaligned, truncated, overlap, colour).
3. Run the visual check: it flags the clipped heading, misaligned buttons, overlapping panels and low-contrast text.
4. Untick defects one by one to show what each looks like.

### 5.3 Natural-language tests
Use plain steps such as "sign in as a patient, book the first available appointment, check it appears as Scheduled" against DigiHealth, and "buy two tickets for the flash sale and confirm the order says Paid" against DigiEvents.

## 6. Per-demo flows (5 minutes each)

| Demo | Sign in as | Flow | Interesting outcome |
|---|---|---|---|
| DigiShop | any user | Browse, add to basket, apply a coupon, check out, Pay now, cancel | Pay now calls the payment gateway; try a total with .13 cents to get a decline |
| DigiGrocer | any user | Fill a basket over $25, pick a delivery slot, check out | Slot capacity and substitutions; a full slot is refused |
| DigiTravel | any user | Search flights, pick seats, book, cancel | Seats are taken atomically; cancelling returns them |
| DigiHealth | patient | Book an appointment, check in; then switch to doctor and complete it, issue a prescription | Eligibility check; four scenarios over the same data |
| DigiHealth billing | patient, then billing officer | Price list: Estimate my cost for an MRI and for an office visit; open Statements and the itemised charges; Set up a payment plan (3 instalments) and pay them in order; as billing officer resolve a dispute or write a balance off | Real-time co-pay estimate from the eligibility service; instalments must be paid in order; instalments under 25 are refused |
| DigiHomes rental | buyer or renter, then estate agent | Open a rental, Apply to rent; as agent start referencing and approve; as renter sign the lease (deposit plus first month is charged) and pay the next month's rent; as agent mark a month late (5% fee) or end the tenancy (deposit refunded) | Screening on income and credit; a failed screening cannot be approved; rent must be paid in date order |
| DigiEvents | any user | Open the flash-sale show, buy 2 tickets, open the order, cancel | Tickets return to stock and the payment is refunded |
| DigiDelivery | any user | Order two dishes with a tip, follow the order | Courier from the dispatch service; status and position change on their own |
| DigiWallet | any user | Open a wallet, top up 300, pay 25.50, try to pay more than the balance | Insufficient funds is refused; a failed payment leaves the balance unchanged |
| DigiCRM | sales rep, then manager | Convert a lead, move a deal on the pipeline board, log an activity, open a case | The manager sees every rep's deals |
| DigiCover, DigiMobile, DigiShip, DigiGov, DigiPower, DigiForge, DigiStream, DigiHomes (buying) | any user | Use the call-to-action buttons on each overview | Each has its own layout and workflow statuses |

## 7. A 30-minute combined story: "Black Friday"
1. (3 min) Show DigiEvents and DigiShop on the web and the DigiDelivery app on a phone. Everything healthy.
2. (7 min) BlazeMeter flash-sale test against DigiEvents. Tickets sell out, no errors, stock correct.
3. (5 min) Apply **Slow, flaky payments**. Re-run. Timings and errors appear; the calls table proves the cause.
4. (5 min) Apply **Payment gateway down**, then point the payment gateway at the virtual service. Purchases work again.
5. (5 min) Apply **UI drift** and **Visual defects**. Run the Perfecto AI web test: it heals and flags the visual faults.
6. (3 min) On a real device, order on DigiDelivery and watch the courier. Apply **All clean**.

## 8. Running the scripts

    pip install bzt
    cd demo-scripts/taurus
    bzt events-flash-sale.yml          # or any other file
    bzt shop-checkout.yml -report      # upload to BlazeMeter

Each file has a BASE setting for the server and a USER and PASS for a demo user; override them with `-o settings.env.BASE=https://app.dbankdemo.com/bank`. Use a demo user that exists on your server.

## 9. Not yet verified

* The Taurus scripts were checked for valid syntax and their requests were replayed one by one with curl, but they have not been run through Taurus or BlazeMeter.
* The Android and iOS apps have not been built or run on a device. The Android Kotlin was type-checked; the iOS Swift was not compiled.
* The control-panel presets, capacity limit, UI drift, visual defects, external-service switching, and the three new demos were tested on a running server; Perfecto AI itself was not run against them.


## 10. Added later

- **Recurring payments** (Digital Bank Bill Pay): open Bill Pay as a user with sample data. It has monthly, weekly, two-weekly and one-time schedules plus a monthly tuition payment that fails with insufficient funds. In **My demo** press *Make my schedules due today* then *Run my due payments now*, and show the history and the failure. Switch *Recurring payments* off to show the feature toggle (only one-time payments remain).
- **My demo**: any user with My demo access can slow, break or visually change the demos for their own login only, and point a service at their own virtual service, without affecting anyone else. Good for running two audiences side by side. **Access:** My demo is only for accounts with the My demo role. A new account has none. At registration (web form only) a person ticks **Perforce internal** and enters a @perforce.com email address; an administrator then approves the account under **Administration > My demo access**, which shows that email. Until then the My demo links stay hidden and `/my-demo` and `/api/v1/my-demo` are blocked (the web page shows a request screen, the API returns 403). The sample users jsmith, nsmith and ksmith have access. Administrators can also revoke access, and can give the role to any existing user from the **Give access to an existing user** box on the same screen. **Notify admins** (avatar menu, in the bank and every demo) lets any signed-in user send a short message; administrators read them, with the sender, under **Administration > User messages** (a badge shows new ones) and mark them handled.
- **Virtual services**: see `VIRTUAL-SERVICES.md` for payloads and set-up.

### Scenario flags per user

* **Scenario flags** (My demo, "My scenario flags", or the API) play a named situation out for one user in one demo, decided on the server so the web pages, Android, iOS, Windows apps and scripts all see the same thing. A flag applies only to that user's requests and ends after the minutes chosen (5 to 480, default 60). Setting a demo's flags replaces what was on for it; an empty list switches them off.

| Demo | Flag | What the user sees |
|---|---|---|
| DigiShop | `payment-declined`, `out-of-stock` | card refused on Pay now; checkout stops, item sold out |
| DigiDelivery | `payment-declined`, `dish-unavailable`, `courier-late`, `dispatch-down` | card refused; a dish has run out; courier ETA 25 minutes longer; no courier available |
| DigiDelivery | `location-new-york`, `location-london`, `location-paris`, `location-sydney`, `location-singapore` | pretend to be in that city: orders are delivered there and the kitchen is placed 1.5 to 3 km away, whatever the device location (without a flag the device location is used, then the server default city) |
| DigiHealth | `not-eligible`, `insurer-down`, `slot-taken`, `payment-declined`, `coverage-lapsed` | insurer refuses cover (booking and cost estimate); eligibility check unavailable; slot just taken; card refused on a statement or instalment; estimates fall back to the self-pay price |
| DigiHomes | `payment-declined`, `screening-fails`, `referencing-down` | card refused on lease signing or rent; a new rental application fails screening; applying fails because referencing is unavailable |
| DigiEvents | `payment-declined`, `sold-out` | card refused; show sold out at checkout |
| DigiWallet | `identity-review`, `identity-rejected`, `topup-fails`, `payment-declined` | application waits for review; application rejected; top-up fails; payment refused |

API (signed-in user's own token): `GET /api/v1/my-demo/flags` (all flags and whether each is on), `PUT /api/v1/my-demo/flags/{demo}` with `{"flags":["payment-declined"],"minutes":30}`, `DELETE /api/v1/my-demo/flags` (all off). `GET /api/v1/verticals/{demo}/meta` lists the flags that are on in `scenarioFlags`, so an app can show a banner. Flags are cleared by "Clear everything" on My demo.

**Look and accessibility flags** (demo `ui`, applies to every demo web page for that user): `PUT /api/v1/my-demo/flags/ui` with `{"flags":["dark-mode","large-text"],"minutes":30}`, or tick them under "Look and accessibility (all demos)" on **My demo**. Two quick set-ups are on the page: "Accessible set-up" and "Fails basic accessibility checks".

| Kind | Flags |
|---|---|
| Good variants | `high-contrast`, `large-text`, `dark-mode`, `reduced-motion`, `strong-focus`, `compact`, `rtl` |
| Deliberate defects, for test tools to find | `no-labels`, `no-alt`, `low-contrast`, `no-focus`, `small-targets`, `heading-order`, `no-lang`, `keyboard-trap` |

They rewrite only the HTML of the signed-in user's own `/v/...` pages (not the API, not other users, not sign-in pages). The Android, iOS and Windows Demos apps follow `dark-mode` and `high-contrast` (Android and iOS also `large-text`); the other flags change the web pages. `GET /api/v1/verticals/{demo}/meta` lists the user's active ones in `uiFlags`.


## Sign-up limit

One IP address can register at most **50 accounts per hour** (web sign-up and `POST /api/v1/register`; the API returns 429 with `Retry-After: 3600`). Change it with `io.digisic.platform.signup.max-per-hour` (0 turns it off). The address is the first `X-Forwarded-For` hop, so the proxy in front (Caddy) must set that header itself and the app must not be reachable directly from the internet. Many people sharing one office or VPN address count together, so raise the limit before a workshop or a load test from one network. Table `platform_signup_log` comes from Flyway V32.

## CSRF protection on the back office

State-changing requests (POST and similar) to `/admin/**`, `/my-demo/**` and `/notify-admin` must carry the form's hidden `_csrf` token, otherwise the server answers 403. Pages and buttons already do this. A recorded BlazeMeter, JMeter or Perfecto script that posts to those paths must correlate the token (read it from the page that holds the form, the same way as in Correlation mode). The rest of the site, the REST API (`/api/v1`) and the demo pages stay open to recorded scripts. To turn the back-office check off on a lab server set `io.digisic.security.admin-csrf=false`. It is implemented in `CorrelationCsrfFilter`, so it shares the token with Correlation mode.

## Version number and Contact us

* **Version:** the build version is `2.1.0.<buildNumber>` (set by `-DbuildNumber=...` when packaging, see the pom). It shows on the landing page footer, the sign-in page, in every demo's user menu (small grey line) and in Digital Bank's About box. `GET /api/v1/version` (no sign-in) returns `{name, version, built}` so apps, scripts and support can check which build is running. Pass a real build number in your pipeline, otherwise it reads `2.1.0.local`.
* **Contact us:** `/contact` is open to everyone (link in the landing page menu and footer and on the sign-in page). A visitor enters a name, email, subject and message; it appears under **Administration > User messages** marked as a visitor, with the email to reply to. Signed-in users are sent to **Notify admins** instead. Limits: 1000 characters, 5 messages per IP address per hour, and a hidden field that catches simple bots. The mail is not sent anywhere: admins must read the panel and reply by email themselves. Flyway V33 adds the visitor columns.
