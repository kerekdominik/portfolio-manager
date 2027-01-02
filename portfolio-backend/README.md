# portfolio-backend

[![Backend](https://github.com/kerekdominik/portfolio-manager/actions/workflows/sonarcloud.yml/badge.svg)](https://github.com/kerekdominik/portfolio-manager/actions/workflows/sonarcloud.yml)

REST API of **portfolio-manager**, an application for tracking an investment portfolio of **stocks** and **cryptocurrencies**. Users register or sign in with Google, add the assets they hold, organise them into groups, and see profit and loss (PnL), portfolio composition and value on a dashboard.

**Stack:** Java 17, Spring Boot, Spring Security (JWT + Google OAuth2), Spring Data JPA, PostgreSQL, MapStruct, Lombok, Caffeine, springdoc-openapi (Swagger UI). The Angular client is in [`../portfolio-frontend`](../portfolio-frontend).

---

## Table of contents
- [Features](#features)
- [Architecture](#architecture)
- [Getting started (backend)](#getting-started-backend)
- [Configuration](#configuration)
- [API](#api)
- [Authentication](#authentication)
- [Data model](#data-model)
- [External data sources](#external-data-sources)
- [Testing and quality](#testing-and-quality)
- [Code conventions](#code-conventions)
- [Project structure](#project-structure)
- [Dependencies](#dependencies)
- [Database migrations](#database-migrations)
- [Running in containers](#running-in-containers)
- [Known limitations](#known-limitations)

---

## Features
- Register and log in with e-mail and password, or sign in with Google.
- Add, list, edit and delete **stocks** and **cryptocurrencies** in your portfolio (quantity, purchase date, purchase price).
- Browse the lists of tradable stocks and cryptocurrencies, and look up current and historical prices.
- Organise holdings into **groups**.
- Upload Revolut (CSV) and OTP (Excel, HUF only) statements: preview every row, save it to a personal or joint account, and see the transactions in a list, which can be searched, filtered and sorted. Pockets are shown inside their account: moves to and from them, which ones are shared, and what someone else put in. The balances in the file are checked. OTP files have none, so the user gives the balance and later confirms the expected one; a difference stays visible. An import can be undone, and a bank account deleted with its transactions. Names of people and account numbers are never saved.
- Give bank transactions a category, in the preview of a statement or later. A correction can be remembered for the shop, the partner or the kind of transaction, past and future. Everyone has the default categories and can add their own, and subcategories to both, such as Car > Fuel. A category can be moved into another one and back out with its transactions and what is remembered.
- Sort out what has no category by shop, partner and kind instead of one by one. A choice counts for all of them, is remembered and can be undone. Money sent to a partner and money received from them are remembered separately, and a shop or partner can be left to decide each time. What is remembered can be looked at, changed and forgotten.
- Well-known shops have a suggested category, in the preview of a statement and on Sort out categories. It is in no figure until it is confirmed: one by one, all that are shown at once, or by saving the statement. What is remembered goes first, and a shop decided each time gets no suggestion.
- Recognise money moved between your own accounts, at one bank or between OTP and Revolut, in whichever order the statements are uploaded. It is neither income nor spending; money moved to a joint account is spending. A wrong pair can be undone. For an investment you say whether it went to IBKR or to Manual.
- See for a month, quarter, year or any days how much came in, went out, was saved and was invested, and the spending of each category with its subcategories, and what it is made of. Every category and subcategory opens its payments, with its average and last six months, and a wrong category can be corrected there. What is missing from the figures is said on the screen, and the amounts can be hidden.
- Recognise split bills: money received that is a half, a third or a quarter of a card payment made up to seven days before on the same account is suggested as paid back for it, and you confirm it, choose another payment or say that it is no split bill. A link can be undone. It then reduces the category of the payment, so only your own part is spending.
- Exclude a single transaction from the figures of the cash flow, in the list of transactions or in the payments of a category, and include it again. It keeps its category, and the balances and the net worth do not change.
- See the same for a joint account in a view of its own, without what was invested: its balance, and how much you and others paid in, for the period and the last six months. Money that pairs with your own account is yours; any other payment in counts as paid in by others, never with a name, until you mark it as yours in the transactions or give it a category as income or a refund. You can also say again that someone else paid it. Nothing of it is in a personal figure.
- See every amount in a main currency (HUF, EUR, USD, GBP or CHF), chosen on Profile. Prices are stored in US dollars and converted for display. Gain includes exchange rate changes: the cost is converted at the rate of the purchase day, the value at today's.
- Dashboard figures: total PnL, PnL per asset and per group, portfolio composition and portfolio values.
- Interactive API documentation (Swagger UI).

## Architecture

```mermaid
flowchart LR
    U["Browser<br/>Angular SPA :4200"] -- "REST + JWT" --> API
    subgraph BE["portfolio-backend (Spring Boot :8080)"]
        API["Controllers<br/>/api/..."] --> SVC["Services<br/>(PnL, composition, value, auth)"]
        SVC --> REPO["Spring Data repositories"]
        SVC --> CACHE["Caffeine cache<br/>3 min, max 100"]
    end
    REPO --> DB[("PostgreSQL<br/>portfolio-manager")]
    SVC -- "stock listing and quotes" --> AV["Alpha Vantage"]
    CACHE -- "crypto prices" --> CG["CoinGecko"]
    SVC -- "exchange rates" --> ECB["European Central Bank"]
    U -. "Google sign-in" .-> G["Google OAuth2"]
    G -. "success handler" .-> API
```

The backend is layered: **controller → service → repository → entity**, with DTOs at the API boundary and MapStruct for mapping. Lombok removes boilerplate. The API is stateless: every request carries a JWT.

Which layer may use which is listed in `sonar-architecture.json`; what is not listed there is forbidden. `ArchitectureTest` checks it with [ArchUnit](https://www.archunit.org) in every test run, without exceptions, and SonarCloud reads the same file for its Architecture page and for issues on pull requests. A new package has to be added to the file, otherwise the test fails.

`ArchitectureTest` also checks what the file cannot say:
- DTOs contain no entities (enums are fine), and controllers get none from the services.
- No endpoint takes or returns an entity, and each says what it returns (no `ResponseEntity<?>`). The signed-in `User` (`@AuthenticationPrincipal`) is the only entity a controller knows.

## Getting started (backend)

### Prerequisites
- **JDK 17** (the Gradle toolchain is set to 17)
- **PostgreSQL** with an empty database named `portfolio-manager`
- A **Google OAuth2 client** (only needed for Google sign-in, but the app expects the properties to resolve at startup)
- Gradle is not required, the wrapper is included

### Run
From this folder (`portfolio-backend`):
```bash
# 1. set the environment variables (see Configuration)
export DB_USERNAME=postgres
export DB_PASSWORD=...
export JWT_SECRET_KEY=...            # at least 64 bytes, see below
export GOOGLE_CLIENT_ID=...
export GOOGLE_CLIENT_SECRET=...
export ALPHAVANTAGE_API_KEY=...      # optional, free key from alphavantage.co; without it stock data is skipped

# 2. start the API on http://localhost:8080
./gradlew bootRun
```
On Windows use `gradlew.bat bootRun`. For SQL output and `DEBUG` logs, start it with `SPRING_PROFILES_ACTIVE=dev`.

Then open:
- Swagger UI: <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>

### Run from IntelliJ IDEA (port 8090)
Open `portfolio-backend` as the project. The folder `.run/` holds these shared run configurations:

| Configuration | What it does |
|---|---|
| `Backend (dev)` | Spring Boot on port 8090 with the `dev` profile |
| `Frontend (dev)` | `npm start` in `portfolio-frontend`, proxying to port 8090 (run `npm install` there once first). The browser tab title ends in `- DEV` |
| `Admin (dev)` | `npm run start:admin`, the admin app on port 4300, proxying to port 8090 |
| `Full stack (dev)` | both |

`Backend (dev)` reads its settings from `~/.config/portfolio-manager/dev.properties`, outside the repository because it holds secrets. Create it once:
```properties
DB_USERNAME=portfolio
DB_PASSWORD=...
JWT_SECRET_KEY=...
GOOGLE_CLIENT_ID=placeholder
GOOGLE_CLIENT_SECRET=placeholder
spring.datasource.url=jdbc:postgresql://localhost:55432/portfolio-manager
```
The URL above points to a dedicated database container, so it does not collide with another PostgreSQL on 5432. Start it once with the same password as `DB_PASSWORD`:
```bash
docker run -d --name portfolio-postgres-dev --restart unless-stopped -p 127.0.0.1:55432:5432 \
  -e POSTGRES_USER=portfolio -e POSTGRES_PASSWORD=... -e POSTGRES_DB=portfolio-manager \
  -v portfolio-postgres-dev:/var/lib/postgresql/data postgres:17-alpine
```
To use the UI from another device over [Tailscale](https://tailscale.com) (HTTPS certificates enabled), run once on the dev machine `sudo tailscale serve --bg --https=4200 http://127.0.0.1:4200` and open `https://<machine>.<tailnet>.ts.net:4200`. Tailscale remembers it; `sudo tailscale serve --https=4200 off` removes it. Without Tailscale, forward the port over SSH (`ssh -N -L 4200:localhost:4200 user@host`).

Google sign-in from the tailnet address also needs:

1. An OAuth client of type *Web application* in the Google Cloud console, with `https://<machine>.<tailnet>.ts.net:4200/login/oauth2/code/google` as an authorised redirect URI. Google does not accept plain `http` except for `localhost`.
2. Its id and secret as `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`.
3. `APP_FRONTEND_URL` (or `app.frontend-url`) set to `https://<machine>.<tailnet>.ts.net:4200`, then a backend restart.

### Build and test
```bash
./gradlew build            # compile, test, package
./gradlew test             # tests only
./gradlew test --tests "com.portfolio.service.impl.JwtServiceTest"
./gradlew jacocoTestReport # coverage report
```

> **Database:** the schema is managed by Flyway migrations (see [Database migrations](#database-migrations)), so data is kept across restarts. Start with an empty PostgreSQL database; the tables are created on the first start.

## Configuration

Settings live in [`application.properties`](src/main/resources/application.properties). Secrets are read from environment variables, so nothing sensitive is stored in the repository.

| Environment variable | Used for | Notes |
|---|---|---|
| `DB_USERNAME` | PostgreSQL user | |
| `DB_PASSWORD` | PostgreSQL password | |
| `JWT_SECRET_KEY` | Signing JWTs | At least 64 bytes for HS512. Also set as a secret in CI. |
| `STATEMENT_HASH_KEY` | Keyed hashes in place of the names in bank statements | Optional, without it statements cannot be uploaded. `openssl rand -hex 32`. Keep it stable: with another key, rows saved before are not recognised and would be saved again. |
| `GOOGLE_CLIENT_ID` | Google OAuth2 client id | |
| `GOOGLE_CLIENT_SECRET` | Google OAuth2 client secret | |
| `ALPHAVANTAGE_API_KEY` | Alpha Vantage API key | Optional. If it is not set, the stock list import is skipped (with a warning) and stock price lookups fail with a clear error. Crypto works without it. |
| `APP_FRONTEND_URL` | Public URL of the web app (`app.frontend-url`) | Optional, default `http://localhost:4200`. Where the browser is sent after a Google sign-in. |
| `APP_CORS_ALLOWED_ORIGINS` | Allowed CORS origins, comma separated | Optional, default `http://localhost:4200`. Not needed when the frontend and the API share one origin (nginx proxy in the containers). |

Fixed settings:

| Setting | Value |
|---|---|
| Database URL | `jdbc:postgresql://localhost:5432/portfolio-manager` |
| Server port | `8080` (Spring Boot default) |
| CORS allowed origin | `app.cors.allowed-origins`, default `http://localhost:4200` (methods GET, POST, PUT, DELETE, OPTIONS) |
| Frontend URL after Google sign-in | `app.frontend-url`, default `http://localhost:4200` |
| Health endpoint | `GET /actuator/health` (public, status only; nothing else of actuator is exposed) |
| JWT lifetime | 24 hours |
| Nightly save of the holdings | `app.holding-snapshot.cron`, default 23:30 in the time zone of the server (UTC in the containers) |
| Uploads | up to 1 MB, kept in memory and never written to disk, by the backend and by nginx in front of it |
| Cache | Caffeine, entries expire 3 minutes after write, max 100 entries |
| Background jobs | 3 threads, so that a hanging download does not hold up the nightly save of the holdings |
| Logging | Spring Boot defaults (`INFO`), SQL is not printed. The `dev` profile changes both, see [Profiles](#profiles) |

### Profiles

| Profile | Settings | Adds |
|---|---|---|
| none (default, used by the containers) | `application.properties` | nothing |
| `dev` | [`application-dev.properties`](src/main/resources/application-dev.properties) | prints SQL; `DEBUG` for `org.springframework.security` and `org.springframework.web` |

`Backend (dev)` activates `dev`; elsewhere set `SPRING_PROFILES_ACTIVE=dev`. The verbose output can show request details, so keep it off outside development.

Generate a suitable JWT secret with:
```bash
openssl rand -base64 64
```

## API

All endpoints are under `/api`. Everything except `/api/auth/**` requires the header `Authorization: Bearer <token>`. The authoritative, always up-to-date reference is the Swagger UI.

| Area | Method and path | Purpose |
|---|---|---|
| **Auth** | `POST /api/auth/register` | Create an account, returns a JWT |
| | `POST /api/auth/login` | Log in with e-mail and password, returns a JWT |
| | `GET /api/auth/oauth2/authorize` | Start Google sign-in (redirect) |
| | `POST /api/auth/oauth2/token` | Swap the one-time code of a Google sign-in for the token (the code works once, for one minute) |
| **User** | `GET /api/user/me` | Current user |
| | `GET /api/user/me/currency` | Main currency, with the rate from US dollars and the day it is from; both are null while no rate is stored. `purchaseRates` has the rate of each day the user bought something, null if none is stored for that day or before |
| | `PUT /api/user/me/currency` | Change it: `{"currency": "HUF", "EUR", "USD", "GBP" or "CHF"}` |
| **Stocks** | `GET /api/stock/list` | All available stocks (Alpha Vantage listing) |
| | `POST /api/stock` | Add a stock to your portfolio |
| | `GET /api/stock` | Your stocks |
| | `PUT /api/stock/{id}` | Update a holding; another quantity needs a `change`, see below |
| | `DELETE /api/stock/{id}` | Remove a holding; the body is a `change`, see below |
| **Crypto** | `GET /api/crypto/list` | All available coins (CoinGecko) |
| | `GET /api/crypto/current/price?id=` | Current price in USD |
| | `GET /api/crypto/historical/price?id=&date=` | Price on a given date |
| | `POST /api/crypto` | Add a coin to your portfolio |
| | `GET /api/crypto` | Your coins, each with its CoinGecko `coinId` |
| | `PUT /api/crypto/{id}` | Update a holding, like a stock |
| | `DELETE /api/crypto/{id}` | Remove a holding, like a stock |
| **Groups** | `POST /api/groups` | Create a group |
| | `GET /api/groups` | Your groups |
| | `PUT /api/groups/{id}` | Rename or update a group |
| | `DELETE /api/groups/{id}` | Delete a group |
| **Watchlist** | `GET /api/watchlist` | Followed assets with price, price date and year-to-date change |
| | `POST /api/watchlist` | Follow one: `{"type": "STOCK" or "CRYPTOCURRENCY", "externalId": symbol or CoinGecko id}`; 409 if already followed |
| | `DELETE /api/watchlist/{id}` | Stop following |
| **Bank statements** | `POST /api/statements/preview` | What is in a Revolut CSV or an OTP Excel file (`.xlsx`), with each row as new, already saved or skipped, the first row whose balance does not follow from the one before (`brokenRow`), and whether the balances continue those of the account (`continues`). Saves nothing. The rows are grouped by currency, then by `Current` and `Savings` (the pockets), which have a balance each. Multipart: `file` and optionally `choices`, a JSON list with the account for the currency. An OTP file has no balances: `balanceDay` is the day whose balance has to be given, `dayOver` whether the file was exported after that day (otherwise the balance at the export is meant), `expectedBalance` what it should be (`null` for the first statement), and `rowsMayBeMissing` says that the file was filtered. A `categorisable` row without a `categoryId` needs a category, unless it is `paidIn`, money paid into a joint account; rows with the same number in `same` are of the same shop, partner or kind. With `decideEachTime` the user said that none is filled in. `suggestedCategoryId` is a proposal for a well-known shop without a remembered category; send it with `categories` to confirm it. A row with a `pair` is a transfer between your accounts; to undo it, send `undonePairs` as well, `[{"row": 3, "transactionId": 5}]`, or `"otherRow"` for a side in the same file |
| | `POST /api/statements` | Save it: the same `file` and `choices`, `[{"currency": "HUF", "accountId": 1}]` or `"newName"` and `"joint"` instead of `accountId`. `confirmed=true` if the balances do not add up. OTP needs `"balance"` as well, and goes only to the account with the same number. Optionally `categories`, `[{"row": 3, "categoryId": 5, "all": true}]`: the `number` of a row in the preview, and whether the category is remembered for the same shop, partner or kind. With `"all": true` and `"suggested": true` it confirms the suggestion of the preview, 400 if it is not the one for the shop of the row: it is remembered for the shop, but transactions that have a category keep it, and what was remembered since the preview goes first. A suggestion that is not sent is not used. It has no effect on rows that are saved already. Without new rows only names are saved, not even the balance. All transactions saved earlier get the short name of their partner if it is in the file; `named` in the answer says how many, and `withoutName` in the preview how many it would be. An investing category needs `"investedIn"`, `IBKR` or `MANUAL`. `undonePairs` as in the preview |
| | `GET /api/statements` | Your imports: account, time, period and number of rows |
| | `DELETE /api/statements/{id}` | Undo an import: removes exactly the rows it added |
| | `GET /api/bank-accounts` | Your bank accounts with the last balance outside the pockets (`available`), of all pockets together (`inPockets`), the pockets, and the `differences` between confirmed and expected balances (OTP) |
| | `DELETE /api/bank-accounts/{id}` | Delete one with all its transactions |
| | `PUT /api/pockets/{id}` | `{"shared": true}` if others use the pocket too. The only shared pocket of an account gets the money added by others |
| | `GET /api/transactions?account=&withoutCategory=&from=&to=&category=&direction=&smallest=&largest=&excluded=&sort=&page=` | Your saved transactions, 100 at a time, with the number `found` on all pages. The filters can be combined: `withoutCategory=true` leaves only those that need a category, `excluded=true` only those you have `excluded`, `category` is the one a transaction is listed with, so a pair goes before the saved one, and includes its subcategories unless it is one itself, `direction` is `IN` or `OUT` by the sign of the amount, so unlike in the cash flow it includes own transfers and moves to and from pockets, `smallest` and `largest` are amounts without a sign in the currency of the account. `sort` is `NEWEST` (default), `OLDEST`, `LARGEST` or `SMALLEST`; the last two compare the amounts without their signs in the main currency, and those without an exchange rate come last. 400 for days or amounts in the wrong order, 404 for an account or a category that is not yours. Each comes with when each was made (`startedAt`) and the balance after it (`balanceAfter`, `null` for OTP). A move to or from a pocket is listed once, with `move`. `pair` is the other side of a transfer between your accounts (`OWN_TRANSFER`, `JOINT_ACCOUNT`, or `CONTRIBUTION` on the joint account). `missingSide` says why an own transfer has none: `OUTSIDE` tracking or `NOT_UPLOADED` yet. `investedIn` is for investing. `partner` is the short name of the other side of a transfer. `decideEachTime` says that nothing is filled in for its shop or partner. `paidBackFor` is the payment that money was paid back for, whose category it is listed with, and `paidBack` how much was paid back for a payment. `suggestedPayments` has the payments that money on this page was probably paid back for, by its id and the nearest first. `contribution` says who paid money without a pair into a joint account: `BY_USER`, `BY_OTHERS` (then without `partner`), or `NONE` if its category counts; `null` for anything else. Contributions need no category |
| | `POST /api/transactions/search?account=&...&page=` | The same with a text: `{"text": "osszeg", "categories": [5]}` finds it in the shop, the partner, the pocket or the payment it was paid back for as they are listed, whatever the capital letters and accents (also ł, ø, đ, ß, æ and œ). `categories` are those with the text in their name; the screen sends them, because only it knows the names of the default ones. A `POST`, because addresses are written to logs (nginx logs every request) and the text can be a name. 400 for more than 100 characters |
| | `PUT /api/transactions/{id}/pocket` | `{"name": "Holiday", "madeByOther": false}`: which pocket it belongs to, by a new or existing name or `null`, and whether someone else made it. Kept when the statement is uploaded again |
| | `PUT /api/transactions/{id}/contribution` | `{"byUser": true}`: you paid this money into the joint account. `false`: someone else did, which also clears a category it has. It goes before the category, and a pair found later goes before it. 400 for anything but a transfer or cash paid in without a pair. Answers with the transaction. Kept when the statement is uploaded again |
| | `GET /api/transactions/{id}/payments` | What this money can have been paid back for: card payments and transfers sent in the 60 days before, which cost as much and are not paid back yet, on your personal accounts in the same currency or on the same joint account. `likely` are those it is an equal share of, the nearest first, `others` the rest, the newest first, and `days` says how many days are searched. 400 for anything but money received by transfer without a pair |
| | `PUT /api/transactions/{id}/paid-back-for` | `{"paymentId": 5}`: this money was paid back for that payment, of any day before. It counts as the payment does and follows its category, is no contribution, is excluded if the payment is, and is not paired later. Its own category, mark and whether it was excluded itself count again when the link ends, and nothing is remembered. 400 with a reason if it cannot be, also if more would be paid back than the payment cost, 409 if it is linked already. Kept when the statement is uploaded again, and gone with the payment |
| | `DELETE /api/transactions/{id}/paid-back-for` | It was not. If it is a side of an own transfer, it is paired at once. 404 if it is linked to none |
| | `PUT /api/transactions/{id}/split-declined` | It is no split bill, so no payment is suggested for it any more, also when the statement is uploaded again. Linking it takes this back. 409 if it is linked |
| | `PUT /api/transactions/{id}/excluded` | `{"excluded": true}`: keep it out of the figures of the cash flow, fee included, `false` includes it again. Any transaction of yours, and only this one: of a pair the other side stays as it is, and nothing is remembered. Of a split bill the payment and everything paid back for it go together. Both rows of a move to or from a pocket go together, also if one arrives in a later statement. Answers with the transaction. Kept when the statement is uploaded again |
| | `PUT /api/transactions/{id}/category` | `{"categoryId": 5, "all": true}`: with `all` also for all others of the same shop, partner or kind (`rememberedBy`: `SHOP`, `PARTNER_SENT`, `PARTNER_RECEIVED` or `KIND`), past and future. An investing category needs `"investedIn"`, `IBKR` or `MANUAL`. 400 for a side of a transfer between your accounts and for money paid back for a payment, which has the category of that. Money paid into a joint account has no `rememberedBy`, so its category is only its own, also with `all`. Answers with the ids of the `changed` ones |
| | `DELETE /api/transactions/{id}/pair` | Say that it and its other side (`pair`) are not a transfer between your accounts. The two are not paired again |
| **Cash flow** | `GET /api/cashflow?from=&to=&account=&joint=` | What came in, went out, was saved and was invested, in the main currency, on your personal accounts or one of them (404 for a joint one), or with `joint=true` on your joint accounts or one of them (404 for a personal one, or without any). Each amount is converted at the rate of the day it was completed. Without days it is the month of the newest data. `spending` per category and `fees` make up `moneyOut`; `savingsRate` is null without income. `income` is given per category too. Both have whole categories only: `amount` counts everything in the subcategories too, `own` is what is in the category itself and `subcategories` has the `amount` of each one with transactions in the figures, the largest first. All are rounded by themselves, so they can differ by a cent from the `amount`. `months` has the money in and out of the last six months up to the end of the period, as far as there is data, with `complete` and how many transactions are `leftOut`. `fixed` says whether a category of `spending` is fixed, which says nothing of its subcategories: each has its own. `changes` compares the spending per whole category with the average of those of the three months before that are complete (`months`); it is null unless the period is one calendar month. `withoutCategory` counts the transactions without a category; `uncategorisedIn` and `uncategorisedOut` are their amounts, which are in no other figure. Money paid back for one of them makes `uncategorisedOut` less, and of a split bill only the payment is counted, also if only the money is of the period. `withoutRate` counts those that are in no figure at all, `excluded` those of the period that you have excluded, which are only in `netWorth` (but not in its `runway`) and in `balance`, `oldRateDay` is set if a rate more than 5 days old had to be used. `accounts` say from when until when each has data, `incomplete` lists the months an account does not cover to their end. `hasJointAccount` says whether there is a joint view. Only that has `contributions`, what was paid in `byUser` (less what went back to them) and `byOthers`, for the period and in each of the `months`, and `balance`, that of the newest data in the main currency and per account (`null` if a balance or rate is not known). There `moneyIn` is the contributions and the `income`, `saved` is what stayed on the account, investments are `spending`, and `savingsRate` is `null`. `netWorth` is what you have at the bank and in the portfolio on the last day of the period, or today if that is earlier, at the rates of that day: `total`, `cash`, `portfolio`, `brokerCash` (uninvested money in Manual), `onTheWay` (sent to IBKR or to an investment account without a name), `notInBank` (paid for purchases that the bank data does not have yet, so it is taken off), the `gain` without what is `newlyTracked`, was `movedOut` or is `betweenAccounts` (left one account in the app, and the other side is not in the period or in no statement yet; negative if it only arrived), the `runway` (how many `months` the cash lasts at the average money out of up to six `fullMonths`) and the `months` split into cash, portfolio and `inTransit` (the other three together). `portfolioSince` is the first saved day; before it the portfolio is `null`, and with `marketGainsMissing` the gain is the change in cash plus what was invested. An amount is also `null` if a balance or rate is not known. `withoutPrice` counts holdings that never had a price. `oldRateDay` says the same as above for the last day. `netWorth` is `null` for joint accounts and if one account is chosen. 400 for days in the wrong order, before 2000 or after next year |
| | `GET /api/cashflow/categories/{id}?from=&to=&account=&joint=&page=` | The transactions that make up the figure of a category of income or spending with its subcategories, or of one subcategory if `id` is that of one, for the same period and accounts, newest first, 100 at a time. `payments` has each `transaction` as in the list of transactions and its amount in the main currency (`converted`, `null` without an exchange rate). `category` is always the whole category with the same figures as in the cash flow, and `subcategory` has the `amount` of the one that was asked for, otherwise it is `null`. The other figures are of all payments that were asked for: the `months` with that of the last six, `withoutRate` with the number that is not in it. Excluded ones are listed too, with `excluded` in the transaction, but are in no figure. `incomplete` and `oldRateDay` say the same as above, `incomplete` with the names of the accounts. `usual` is the average of those of the three months before that are complete, `null` unless the period is one calendar month and there are any. Days are checked as above. 404 for a joint account, or with `joint=true` for a personal one, for a category of someone else, and for one of transfers or, unless `joint=true`, of investing |
| **Categories** | `GET /api/categories` | The default categories and your own, each followed by its subcategories by name, with the number of your transactions (without those of its subcategories). A default one has a `standard` key instead of a name. `parentId` is the category that a subcategory is in, otherwise `null` |
| | `POST /api/categories`, `PUT /api/categories/{id}` | Your own: `{"name": "Pets", "type": "SPENDING", "fixed": false}`, type `INCOME`, `SPENDING`, `INVESTING` or `TRANSFER`; 409 for a default one or a name you already have. With `"parentId": 6` it is a subcategory of that category, a default one or your own. It has the same type, and the name has to be free only among the subcategories there. Another `parentId` moves it, `null` or none makes it a category of its own; its transactions and what is remembered stay with it. Subcategories follow when the type of their category changes. 409 if the parent is itself a subcategory, has another type or is the category itself, and for putting a category with subcategories into another one; 404 for a parent that is not yours |
| | `DELETE /api/categories/{id}?moveTo=` | Delete one of your own. If it is in use, `moveTo` is the category or subcategory its transactions get, otherwise 409. Also 409 while it has subcategories |
| **Sort out categories** | `GET /api/uncategorised?from=&to=&account=` | Your transactions without a category, with the earlier payments that money was paid back for in these days, one of the `lines` for each shop, partner (money sent and received apart) and kind, most transactions first, with their `totals` per currency, the total `converted` to the main currency (`null` without a rate) and the `transactions` with all that is saved to recognise them. `transactionId` stands for the line. `suggestedCategoryId` is a proposal for a well-known shop, `null` without one; its transactions still count as having no category. Own transfers, moves between pockets, excluded transactions and joint accounts are left out. `others` counts those in no line: decided each time, or without a shop or partner. 404 for a joint account |
| | `PUT /api/uncategorised` | `{"transactionIds": [7, 9], "categoryId": 5}`: for all transactions without a category of these lines, whatever the period, also excluded ones and those on joint accounts except for money paid in there, and remembered. Investing needs `"investedIn"`. `"decideEachTime": true` instead of a category remembers that none is filled in (not for a kind), `"onlyThese": true` changes only these transactions and remembers nothing. Answers with what was there before. 409 if one of them has a category by now |
| | `PUT /api/uncategorised/suggested` | `{"transactionIds": [7, 9]}`: gives each of these lines the category suggested for it and remembers it. Answers like a choice. 409 if one of them has no suggestion any more, for example because something was remembered for the shop |
| | `PUT /api/uncategorised/undo` | That answer, to undo the choice |
| | `GET /api/remembered-categories` | What is remembered, with the number of transactions and the last one |
| | `PUT /api/remembered-categories/{id}` | `{"categoryId": 5}`, with `"investedIn"` for investing, or `{"decideEachTime": true}`. Also changes the transactions that have the old category or none |
| | `DELETE /api/remembered-categories/{id}` | Forget it. The transactions keep their category |
| **Dashboard** | `GET /api/dashboard/pnl-summary` | Total PnL summary |
| | `GET /api/dashboard/portfolio-composition` | Share of each asset type |
| | `GET /api/dashboard/group-pnl` | PnL per group |
| | `GET /api/dashboard/pnl-assets` | PnL per asset |
| | `GET /api/dashboard/portfolio-values` | Portfolio values |

When adding or updating a stock or cryptocurrency, `groupId` must be one of your own groups. Any other ID is ignored, the same as an ID that does not exist.

`paidFromOutside: true` says that the money for it came from a bank account that is not in the app, so the net worth does not look for a transfer. Without it a new holding is not, and an updated one stays as it is.

A holding is never lowered, raised or removed without saying why. `change` is

```json
{"reason": "SOLD", "previousQuantity": 10, "date": "2026-01-05", "price": 120.5}
```

- `SOLD`: `quantity` is what is left, the difference to `previousQuantity` is saved as a sale, or all of it with `DELETE`. `date` is a day from the purchase until today, `price` is for one piece in US dollars. The saved days from that date on get the lower quantity.
- `MISTAKE`: the quantity was wrong from the start, too high or too low. All its saved days are corrected; what was sold later still counts in them. `date` and `price` are not used.
- 409 without a `change`, if `previousQuantity` is not the saved one (it was changed in the meantime), for a sale before the purchase, and for a purchase date after a sale.

Example:
```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","password":"..."}' | jq -r .token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/dashboard/pnl-summary
```
Check the request and response fields in Swagger UI (`LoginRequestDto`, `AuthenticationResponseDto`), as this example assumes the token field is called `token`.

A refused request answers with its reason as `{"error": "Quantity must be more than 0"}`: 400 for invalid input, 401 when not signed in, 404 for something that does not exist, 409 for a duplicate, 413 for a file over 1 MB, 503 for a statement while `STATEMENT_HASH_KEY` is not set, 502 when a price provider fails. Unexpected errors are a 500 without details.

## Authentication

```mermaid
sequenceDiagram
    participant B as Browser (Angular)
    participant A as Backend
    participant G as Google
    Note over B,A: E-mail and password
    B->>A: POST /api/auth/login
    A-->>B: JWT (24 h)
    B->>A: any /api/... call with Bearer JWT
    Note over B,G: Google sign-in
    B->>A: GET /api/auth/oauth2/authorize
    A->>G: redirect to Google
    G-->>A: callback (/login/oauth2/...)
    A-->>B: redirect to {app.frontend-url}/oauth2/redirect?code=one-time code
    B->>A: POST /api/auth/oauth2/token {code}
    A-->>B: {token: JWT}
```

- Sessions are stateless (`SessionCreationPolicy.STATELESS`), CSRF protection is disabled because there are no cookies, and `JwtAuthFilter` validates the token on each request.
- A Google sign-in is refused for an account that has a password (the browser returns to the login page with the reason). Registration does not verify email addresses, so the person who set the password need not own the address.
- Public paths: `/api/auth/**`, `/swagger-ui/**`, `/v3/api-docs/**`, `/login/oauth2/**`, `/oauth2/**`.
- Roles: `USER` and `ADMIN` (`Role` enum). Every new account is a `USER`; a role sent with the registration is ignored.
- `/api/admin/**` needs the `ADMIN` role (401 without a token, 403 for other accounts). See [Administration](#administration).
- A disabled account cannot sign in, and its existing tokens are refused at once.
- Relevant classes: `SecurityConfig`, `JwtAuthFilter`, `JwtService`, `OAuth2SuccessHandler`, `OAuth2Service`, `AuthService`.

## Administration

A separate Angular app (`portfolio-frontend/projects/admin`) for administrators, with its own container and port. It lists the accounts, disables, enables and deletes them, gives password accounts a new password, and shows a few counts. The client app has none of this code and its nginx answers 404 for `/api/admin`.

| Method and path | Does |
|---|---|
| `GET /api/admin/users` | accounts with sign-in method, state and number of purchases |
| `GET /api/admin/status` | accounts, disabled accounts, purchases, watched assets, date of the newest price |
| `PUT /api/admin/users/{id}/enabled` `{"enabled": false}` | disable or enable |
| `POST /api/admin/users/{id}/password` | new random password, returned once. 409 for Google accounts |
| `DELETE /api/admin/users/{id}` | delete the account and its data |

Administrator accounts cannot be changed through the API, and the role is only given in the database. Register an account with e-mail and password (Google sign-in does not work in the admin app), then on PROD:

```bash
docker exec portfolio-postgres-prod sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -c "update users set role = '\''ADMIN'\'' where email = '\''admin@example.com'\''"'
```

Signed-in users cannot change their own password yet, so a password given here stays until it is replaced here. A new password does not end sessions that are already open (tokens last up to 24 hours); disable the account for that.

`scripts/prod.sh` starts the app on `127.0.0.1:8083` for releases that have its image. Over Tailscale, run once `sudo tailscale serve --bg --https=8445 http://127.0.0.1:8083`.

## Data model

```mermaid
erDiagram
    USER ||--o| PORTFOLIO : owns
    USER ||--o{ GROUP : creates
    PORTFOLIO ||--o{ PORTFOLIO_ASSET : contains
    GROUP ||--o{ PORTFOLIO_ASSET : groups
    COMMON_ASSET ||--o{ PORTFOLIO_ASSET : "held as"
    COMMON_ASSET ||--|| STOCK : "is a"
    COMMON_ASSET ||--|| CRYPTOCURRENCY : "is a"
    USER ||--o{ WATCHLIST_ITEM : follows
    USER ||--o{ HOLDING_SNAPSHOT : "had each day"
    COMMON_ASSET ||--o{ HOLDING_SNAPSHOT : "was held as"
    USER ||--o{ MANUAL_SALE : sold
    COMMON_ASSET ||--o{ MANUAL_SALE : "was sold as"
    USER ||--o{ BANK_ACCOUNT : has
    BANK_ACCOUNT ||--o{ STATEMENT_IMPORT : "filled by"
    STATEMENT_IMPORT ||--o{ BANK_TRANSACTION : adds
    STATEMENT_IMPORT ||--o| CONFIRMED_BALANCE : "confirmed with"
    BANK_ACCOUNT ||--o{ POCKET : "sets aside in"
    POCKET |o--o{ BANK_TRANSACTION : "known for"
    USER |o--o{ CATEGORY : "adds own"
    CATEGORY |o--o{ CATEGORY : "is divided into"
    USER ||--o{ CATEGORY_RULE : "corrected"
    CATEGORY |o--o{ BANK_TRANSACTION : "chosen for"
    CATEGORY ||--o{ CATEGORY_RULE : "remembered in"
    BANK_TRANSACTION ||--o{ TRANSFER_PAIR : "is a side of"
    BANK_TRANSACTION |o--o{ BANK_TRANSACTION : "paid back for"
    PORTFOLIO_ASSET {
        double quantity
        date purchaseDate
        double priceWhenBought
        double currentPrice
    }
```

- A user currently has **one portfolio**.
- `CommonAsset` is the abstract base (symbol, name, category). `Stock` adds `exchange`, `Crypto` adds `externalId` (the CoinGecko id). Asset categories: `STOCK`, `CRYPTOCURRENCY`.
- `WatchlistItem` is an asset a user follows without holding it. `AssetPrice` is the last known price of a stock or coin and its price at the start of the year, shared by holdings and watchlists.
- `BankAccount` is an account of a user at a bank, in one currency, personal or joint. `StatementImport` is one upload into it: when, which days and how many rows, not the file. An OTP account has a keyed hash of its number, which recognises it at later uploads.
- `ConfirmedBalance` is the balance the user gave with an OTP statement, for its last day. The other balances and the differences are worked out from it and the rows (`AccountBalances`) and never saved, so a difference goes away once a missing statement is uploaded.
- `Pocket` is money set aside inside a `BankAccount`. A statement names it only when money is put in (`PocketText`), so `BankTransaction.pocket` is empty for money taken out until the user names it. A move to or from a pocket has two rows with opposite amounts that started at the same time; only the one outside the pockets is listed.
- `BankTransaction` is a completed row of a bank statement. Full names of people, account numbers and transfer messages are not saved: a card payment keeps its shop, a transfer a keyed hash of the partner (`StatementHasher`) and a short name such as O\*\*\* Zs\*\*\*, or the full one of a company (`PartnerName`, [ADR 0002](../docs/adr/0002-short-names-of-partners.md)). Who put money into a pocket has no name. A second keyed hash, unique per account, recognises a row that is uploaded again, also when it is saved to another account by mistake. For OTP it is a hash of the bank's own id.
- `Category` is income, spending (fixed or flexible), investing or a transfer. The default ones have no user; they are listed in `StandardCategory`, and `StandardCategories` adds missing ones when the app starts. `Category.parent` makes one a subcategory, which always belongs to a user and has the type of its category. There is one level only, which `CategoryService` checks. Use `Category.whole()` to find out which category the figures of a transaction belong to, and where the `standard` key decides something, because a subcategory has none. `CategoryRule` is what a category is remembered for: a shop, the keyed hash of a partner (money sent and received apart), or the kind of a transaction that names neither, such as a bank fee. Without a category the user decides each time. `KnownShops` is the list of well-known shops with their default category, to which new ones can be added; `CategorySuggestionService` suggests it for card payments only, and nothing is saved until the user confirms. Money moved to or from a pocket has no category.
- `TransferPair` is the two sides of money moved between accounts of a user, found by `TransferMatcher` after each upload and when the app starts. At Revolut both start in the same second; between banks the amounts are equal and at most three days apart. A pair decides what its transactions are, whatever category they have, so the category counts again once the pair is undone. An undone pair is kept, so that it is not found again. All pairs are worked out again each time, so the order of the uploads does not matter. An own transfer without a pair was moved out of tracking, or its other side is in a statement that is not uploaded yet.
- `HoldingSnapshot` is a holding as it was on one day: quantity, price, currency and the day the price is from, as exact decimals. `HoldingSnapshotJob` saves every holding of every user each night ([ADR 0001](../docs/adr/0001-snapshot-per-holding.md)); running it again on the same day updates the row. Without a new price the last known one is saved with its own date, and a holding that never had a price is saved without one. The rows stay when the holding is deleted and go when the user is deleted. A night when the app is not running is not saved.
- `ManualSale` is what was sold of a holding on a day, and the price of one piece, with the purchase price and date it had, because these are gone once all of it is sold. Like the saved days it stays when the holding is gone, and goes when the user is deleted. The holding itself has only what is left: what was held on an earlier day is that plus what was sold later (`HoldingService`), so a sale can be dated in the past, and correcting the quantity never contradicts the sales. What can be sold is never more than what is left now.
- `ExchangeRate` is an ECB reference rate: how much of a currency one euro was worth on a day. `User.mainCurrency` is `HUF` unless changed. A day without a rate uses the last earlier one.
- `BankTransaction.paidBackFor` is the payment of a split bill that money was paid back for. `SplitBills` has all links of a user, from one query, and says what money paid back counts as: a pair goes first, then the link, then a contribution, then the saved category. Nothing of the payment is copied: `BankTransaction.isExcluded` asks the payment too, and `countExcluded` says the same in the database. The database clears the link when the payment is deleted, and `endLinksToMoves` when the payment turns out to be a move to a pocket. `PaidBackService` makes the links and suggests them, with `PaymentShares`: an equal share is less than 1 forint, or 0.01 in any other currency, away from the exact one, because any way of rounding it is. Money from a company is not suggested, nor what the user declined or gave a category, except for the one remembered for the partner if it is income or spending. Only the page that is shown gets suggestions, from one query for its payments. The net worth and its gain do not look at the links but at the own category of the money; only the runway does, because it is about money out.
- `TransactionSearchService` filters, searches and sorts in memory what `BankTransactionService` lists, after one query for all transactions of the chosen accounts. So a filter means what the list shows, and accents need no database extension. A new filter is a field of `TransactionFilterDto`.
- The cash flow is worked out by `CashFlowService` each time and never saved. `CashFlowSource` finds the transactions and what each counts as, also for the payments of one category (`CategoryPaymentsService`), so both give the same figure. `CashFlowTotals` adds up by the category or subcategory a transaction has, so each amount is in one place only, and `WholeAmount` puts the subcategories together with their category at the end. A pair decides before the category what a transaction is. The fee of a transaction is money out of its own, also on own transfers, exchanges and moves to a pocket, so money in − money out − invested and the own transfers together give the change of the balances. Without a category the amount and the fee count only in `uncategorisedIn` and `uncategorisedOut`. What the user has excluded (`BankTransaction.excluded`) is left out where the totals are added up (`CashFlowEntries.totals`); what was moved or invested for the net worth still has it. `DataCoverage` tells how far the statements of an account go: an OTP statement to the day of its confirmed balance, a Revolut one, which names no period, to its last transaction. A hole of more than 14 days between two statements makes each month it takes more than 3 days of not complete.
- The net worth is worked out by `NetWorthService` each time and never saved. `AccountHistories` gives the balance of an account at the end of any day, `PortfolioHistories` what was held, from the saved days and the sales. A saved day counts until the next one, so a night without the app changes nothing. The first saved day is that of all users, because it tells since when the app saves them. A purchase counts from the day it was bought at its purchase price until it is saved for the first time, because that is when the money left the bank. That needs saved days or bank data from that day on. One from before the first saved day that is added later has its gain until then newly tracked. Any other holding added later, the balance an account starts with and own transfers from outside the app are newly tracked. `InvestmentMoneyHistories` collects what went between the bank and the investment accounts, and `AccountMoney` replays it in the order of the days: transfers to Manual and sales add, purchases and transfers back subtract. A purchase that the money there does not cover is paid by a transfer booked up to three days later; otherwise it is not in the bank yet until the data of every account that money was invested from goes three days further, and then newly tracked. The cash of Manual is in dollars. Nothing of this is saved, so the order of uploads and purchases does not matter. `PortfolioAsset.paidFromOutside` is what the user said of a purchase; its sales keep a copy, because the holding can be gone.
- The joint view uses the same code: `JointCashFlowService` adds the balance to what `CashFlowService` works out, and `JointContributions` tells whose money was paid in. A pair with a personal account goes first, then the mark of the user (`BankTransaction.paidByUser`), then the category: a transfer or cash paid in with an income or spending category is income or a refund. Anything else paid in is from others, also with a category of transfers. A transfer or card payment out with such a category, for example a top-up of Revolut, went back to the user. Money paid into a joint account has no `CategoryKey`, so nothing remembered or suggested is applied to it, nothing is remembered from it, and it is not shown with the remembered categories: only a category chosen for the payment itself counts. Interest is no contribution. Rows of a Revolut file that are neither card payments nor exchanges are all saved as transfers, so interest and refunds there count as paid in by others until they have a category.
- `StockListItem` and `CryptoListItem` hold the cached lists of available instruments.

## External data sources

| Source | Used for | Notes |
|---|---|---|
| [CoinGecko](https://www.coingecko.com/en/api) | Coin list, current and historical prices (USD) | Public API with rate limits. Price calls are cached for 3 minutes (`cryptoPriceCache`, `historicalCryptoPriceCache`). All coins needed are fetched in one request and saved; the 1 January price of watched coins is fetched once a year. If CoinGecko fails, the last saved price is used. |
| [Alpha Vantage](https://www.alphavantage.co/documentation/) | Stock listing and quotes (`LISTING_STATUS`, `GLOBAL_QUOTE`) | The free tier has strict daily request limits. Each stock is quoted at most once a day and last year's close is fetched once a year; over the daily limit, or without a key, the last saved price is used. The nightly job asks through the same path, once per stock for all users together. The trading day of a quote is stored next to the day it was looked up; the nightly job saves the trading day. |
| [European Central Bank](https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html) | Daily reference rates of about 30 currencies | No key. Published on working days around 16:00 CET. `ExchangeRateRefreshJob` asks right after startup and then every hour (`app.rate-refresh.interval`), and after an upload added transactions, which can be older than the stored rates (`app.rate-refresh.enabled=false` turns all of this off). The 90-day file is used, or the whole history (about 8 MB) when rates back to the earliest purchase or bank transaction are missing. If the ECB cannot be reached, the stored rates are used; the app shows the day of the rate and warns when it is more than 5 days old. |

## Testing and quality
- JUnit 5, Mockito and Spring Security Test. Tests use an in-memory **H2** database configured in `src/test/resources/application-test.properties`.
- Coverage is measured with JaCoCo. Reports are written to `build/reports/jacoco/test/html/index.html` and as XML for Sonar. Line coverage is close to 100%; keep it there by adding tests with every change.
- The coin and stock lists are downloaded in the background (`AssetListRefreshJob`), right after startup and then every 12 hours (`app.list-refresh.interval`; `app.list-refresh.enabled=false` turns it off). A failed download keeps the stored list. On a new database the lists are empty until the first download ends. The stock list CSV may quote a name that contains commas; rows with fewer than 7 columns are skipped.
- External APIs are never called in tests: the CoinGecko, Alpha Vantage and ECB clients take an injectable `HttpClient`, so tests pass a Mockito mock.
- CI ([`.github/workflows`](../.github/workflows)) runs `./gradlew build jacocoTestReport sonar` for backend changes on every push to `main` and on pull requests (the frontend has its own workflow and SonarCloud project, `portfolio-manager-frontend`), publishing results to [SonarCloud](https://sonarcloud.io) (project `portfolio-manager-backend`). It needs the repository secrets `SONAR_TOKEN` and `JWT_SECRET_KEY`.

CI builds and tests both projects on every pull request, and on a push to `main` that touches them, as separate steps before the SonarCloud scan (`.github/workflows/sonarcloud.yml` and `sonarcloud-frontend.yml`). The job waits for the quality gate and fails if it is red.

### Running tests
```bash
./gradlew test                                                   # all tests
./gradlew test --tests "com.portfolio.entity.UserTest"           # one class
./gradlew test --tests "com.portfolio.entity.UserTest.testBuilder"  # one method
```
On Windows use `gradlew.bat`. Coverage reports are written to `build/reports/jacoco/test/html/index.html` (HTML) and `build/reports/jacoco/test/jacocoTestReport.xml` (XML).

### Adding new tests
1. Create the test class under `src/test/java`, in the same package as the class under test.
2. Use JUnit 5 (Jupiter) and follow the existing patterns:
   - `@BeforeEach` for setup, test methods named after the behaviour (`testPnlSummaryUsesFreshPrices` or `updateGroup_notFound_isTold`), Arrange-Act-Assert structure.
   - **Entity tests:** constructors, getters/setters, `equals`/`hashCode`, `toString`.
   - **Service tests:** mock dependencies with Mockito. Pass a fixed `Clock` when the code uses today's date.
   - **Controller tests:** plain Mockito unit tests that call the controller methods directly, with the services mocked (see `CryptoControllerTest`).
   - **Security tests:** `SecurityConfigTest` runs the real filter chain in a `@WebMvcTest` slice.

Example entity test:
```java
class CryptoListItemTest {

    private CryptoListItem cryptoListItem;

    @BeforeEach
    void setUp() {
        cryptoListItem = new CryptoListItem();
    }

    @Test
    void testSettersAndGetters() {
        cryptoListItem.setId("ethereum");
        cryptoListItem.setSymbol("eth");
        cryptoListItem.setName("Ethereum");

        assertEquals("ethereum", cryptoListItem.getId());
        assertEquals("eth", cryptoListItem.getSymbol());
        assertEquals("Ethereum", cryptoListItem.getName());
    }
}
```

## Code conventions
- Lombok removes boilerplate. Entities carry JPA annotations, DTOs cross the layer boundaries, MapStruct converts between them.
- Services that need to be mocked or swapped are implemented behind interfaces.
- Failures of external market data APIs are reported as `ExternalApiException`; do not throw or declare plain `Exception`/`RuntimeException`.
- Get the current date and time from the injected `Clock` bean (`LocalDate.now(clock)`), never from the system default.
- Where to look: caching in `CacheConfig`, OpenAPI in `OpenApiConfig`, security in `SecurityConfig`, `JwtAuthFilter` and `OAuth2SuccessHandler`.
- Debugging: the `dev` profile turns on `DEBUG` logging for Spring Security and Web and prints SQL, tune it in `application-dev.properties`.

## Project structure

```
src/main/java/com/portfolio
├── PortfolioBackendApplication.java
├── configuration/      # Cache, OpenAPI, application beans
│   └── security/       # SecurityConfig, JwtAuthFilter, OAuth2SuccessHandler, AuthEntryPoint
├── controller/         # REST controllers (auth, user, stock, crypto, groups, dashboard)
├── dto/                # Request/response objects, external API responses
├── exception/          # Application exceptions (ExternalApiException)
├── entity/             # JPA entities, asset hierarchy, enums
├── mapper/             # MapStruct mappers
├── repository/         # Spring Data JPA repositories
└── service/
    ├── (interfaces)    # ExternalCryptoService, ExternalStockService, ExternalRateService
    └── impl/           # Auth, JWT, OAuth2, Crypto, Stock, PnL, composition, value, external clients
```

## Dependencies
Dependency versions are pinned in `gradle.lockfile`, and every downloaded artifact is checked against the SHA-256 checksums in `gradle/verification-metadata.xml`. After changing a dependency or plugin version, regenerate both:
```bash
./gradlew --write-verification-metadata sha256 dependencies build jacocoTestReport sonarResolver --write-locks
```
Review the diff of both files before committing.

## Database migrations
The schema is owned by [Flyway](https://flywaydb.org/): SQL files in `src/main/resources/db/migration` are applied automatically at startup, and Hibernate runs with `ddl-auto=validate`, so the application refuses to start if the entities and the database disagree. Data is kept across restarts.

- **Change the schema** by adding a new file, `V2__short_description.sql`, `V3__...`. **Never edit a migration that was already applied** anywhere, Flyway checks the checksums and will fail.
- `V1__init.sql` is the baseline, generated from the entities. For a new entity or column, write the SQL by hand in the next migration (a Hibernate export, `jakarta.persistence.schema-generation.scripts.*`, is a good starting point).
- `DatabaseMigrationTest` starts a real PostgreSQL with Testcontainers (skipped when Docker is not available), applies all migrations and lets Hibernate validate them. If you change an entity without a migration, this test fails.
- Unit tests and the `test` profile use H2 with `ddl-auto=update` and Flyway switched off.

**Backups.** The data lives only in the PostgreSQL volume, deleting that volume deletes everything. Dump and restore with:
```bash
pg_dump -U <user> -h <host> portfolio-manager > portfolio-manager.sql
psql -U <user> -h <host> -d portfolio-manager < portfolio-manager.sql   # into an empty database
```
Keep `JWT_SECRET_KEY` stable as well, otherwise every issued token is invalid after a restart.

## Running in containers

### PROD next to DEV on one machine

| | DEV | PROD |
|---|---|---|
| Runs | from IntelliJ (`Full stack (dev)`) | released images in Docker |
| App | port 4200 | port 8082 |
| Backend | port 8090 | not published |
| Database | `portfolio-manager-dev` in `portfolio-postgres-dev` (port 55432) | `portfolio-manager-prod` in `portfolio-postgres-prod`, not published |

`scripts/prod.sh 1.1.0` deploys or rolls back a release. It keeps everything in `~/portfolio-manager-prod` (`PROD_DIR`), independent of the checked-out branch: on the first run it creates `.env` with new secrets, and before each later run it dumps the database to `backups/`. It needs a `docker login ghcr.io` that can read the packages. Over Tailscale, run once `sudo tailscale serve --bg --https=8443 http://127.0.0.1:8082`.

Google sign-in on PROD: add `https://<machine>.<tailnet>.ts.net:8443/login/oauth2/code/google` as an authorised redirect URI of the Google OAuth client, put `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in `~/portfolio-manager-prod/.env`, and run `scripts/prod.sh <version>` again. nginx keeps the proxy's `X-Forwarded-Proto` so the redirect URI is `https`, and it drops `Strict-Transport-Security`, which would otherwise force HTTPS on every port of the host name.

### Nightly PROD backup

`scripts/backup.sh` dumps the PROD database, copies the dump to another machine over SSH, compares checksums and removes nightly dumps older than 30 days on both sides. Set it up once:

```bash
echo 'BACKUP_TARGET=<ssh host>:backups/portfolio-manager' > ~/portfolio-manager-prod/backup.env
cp scripts/backup.sh ~/portfolio-manager-prod/
cp scripts/systemd/portfolio-backup.* ~/.config/systemd/user/
systemctl --user daemon-reload && systemctl --user enable --now portfolio-backup.timer
loginctl enable-linger   # so the timer also runs while you are logged out
```

The SSH key must work without a passphrase prompt. Check the runs with `journalctl --user -u portfolio-backup`. To restore into an empty database: `gunzip -c <dump> | docker exec -i portfolio-postgres-prod sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'`.

### Plain compose
The repository root has a `compose.yaml` that runs the whole app: **nginx** (serves the Angular app and forwards `/api` to the backend, the only published port), the **backend** and **PostgreSQL** with a named volume for the data. The backend and the database are reachable inside the compose network only.

```bash
cp .env.example .env        # fill in DB_PASSWORD and JWT_SECRET_KEY (openssl rand -base64 64)
docker compose up -d --build
```
Then open <http://localhost:8082> (`FRONTEND_PORT` in `.env`). Notes:
- `docker compose down` keeps the data, **`docker compose down -v` deletes the database volume**.
- Email and password login works out of the box. Google sign-in needs a real OAuth client and a redirect URI Google accepts (`localhost` or a public domain); until then the Google values stay placeholders.
- The backend image is built from `portfolio-backend/Dockerfile` (JDK build stage, JRE runtime, non-root user). The Gradle lock and verification files are copied into the build stage, so keep them committed. The container healthcheck uses `/actuator/health`.
- Without `ALPHAVANTAGE_API_KEY` the stock list import is skipped.
- **Night mode.** The app follows the device's light or dark setting; the Profile page has an Auto / Light / Dark switch, remembered per browser.
- **Languages.** English and Hungarian, in the app and the admin app. The first visit follows the browser; the switch on the sign-in pages and on Profile takes effect at once and is remembered per browser. The texts are in `portfolio-frontend/src/app/core/i18n`: `en.ts` defines the keys, a missing one in `hu.ts` fails the build. The API answers in English; add the Hungarian of a new error message to `server-hu.ts`.
- **Unknown addresses** show a "Page not found" page with a link to the start page.
- **Version.** The bottom of every page shows the running release, or `dev` for builds that are not a release.
- **Releases.** Images are published only for a release. On GitHub choose **Releases > Draft a new release**, create a new tag such as `1.1.0` on `main` and publish it (or `git tag 1.1.0 && git push origin 1.1.0`). `.github/workflows/release.yml` then pushes `ghcr.io/kerekdominik/portfolio-manager-backend` and `...-frontend`, tagged with the version and `latest`, and creates the release notes if the release does not exist yet. Run them with `docker compose pull && docker compose up -d` (set `IMAGE_TAG=1.1.0` in `.env` to pin a version). Other merges only check that the images build (`docker-images.yml`). The images contain no secrets. A private package needs `docker login ghcr.io` with a token that can read packages.
- Swagger UI and `/actuator/health` are not published through nginx (the healthcheck runs inside the network). To look at the API docs, run the backend locally or use `docker compose exec backend wget -qO- http://127.0.0.1:8080/v3/api-docs`.
- Local development without containers: `./gradlew bootRun` and `ng serve`, which proxies `/api`, `/oauth2` and `/login/oauth2` to `localhost:8080` (`portfolio-frontend/proxy.conf.js`). The proxy drops the backend's `Strict-Transport-Security` header, which would otherwise force HTTPS on every port of the host name. If port 8080 is taken, start the backend with `SERVER_PORT=8090` and the frontend with `BACKEND_PORT=8090 npm start`.

## Known limitations
These are open points worth fixing, not intended behaviour:

- **Old Alpha Vantage API key is still in the git history.** The key is now read from `ALPHAVANTAGE_API_KEY`, but the previous hard-coded key can be found in old commits, so it must stay revoked at Alpha Vantage.
