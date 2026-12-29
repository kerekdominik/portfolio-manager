# Frontend redesign with a watchlist (#122)

Screens: https://claude.ai/artifact/CAME7EjPWsPhXYKNrDSTs9 (approved 2026-12-29).

## Intent

See at a glance how the portfolio is doing and follow a few other assets, on a phone, tablet or computer. Today the menu disappears on a phone, the dashboard cards overlap, the profit pie hides losses and holdings are split across three wide tables.

## Goals

- Every screen is usable from 360 px wide upwards, with no sideways page scrolling.
- Total value and profit or loss (money and percent) are the first thing shown.
- One row per asset, with its purchases underneath.
- A watchlist saved to the account.
- Stock prices stop being frozen at the value they had when added (the rest of #80).

## Not in scope

Value-over-time charts, dark mode, price alerts, currencies other than USD, a new UI library.

## Approaches

| | Trade-off |
|---|---|
| A. Make the current screens fit | Quickest, keeps the pie chart and the 11-column tables |
| **B. Redesign Overview and Holdings (chosen)** | A few more PRs, keeps the working Material dialogs |
| C. New look with another UI library | Rewrites forms and dialogs that already work |

## Screens

Widths: phone below 600 px, tablet 600 to 1199 px, desktop from 1200 px.

- **Navigation:** bottom tabs on phones (Overview, Holdings, Profile; Log out moves into Profile), a top bar otherwise.
- **Overview:** total, stocks and crypto figures; watchlist; gains and losses bars; stocks/crypto split by value; groups. Tablet and desktop also show the holdings table.
- **Holdings:** filter All/Stocks/Crypto, Add, rows sorted by value. A row expands to its purchases with Edit and Delete. A "Manage groups" button opens the existing add, rename and delete actions for groups.
- **Login, register, profile:** same colours, fonts and spacing; no change in what they do.

Rules:

- Lots are combined by stock symbol or coin id. Average price is cost divided by quantity.
- Deleting a purchase or group (but not a watchlist row) asks for confirmation (#88).
- Each section has loading, empty and error states, with a retry on error (#87).
- Add and edit dialogs are full screen on phones.
- Gain and loss always carry a + or − sign, not only a colour.

## Data

Overview and Holdings are calculated in the browser from `GET /api/stock`, `/api/crypto` and `/api/groups`, so both use the same numbers. The list responses need the coin id added. The `/api/dashboard` endpoints stay but the frontend stops calling them.

### Watchlist

- Table `watchlist_item` (Flyway `V2`): user, asset type, external id (stock symbol or coin id), name, symbol. Unique per user, type and id.
- `GET`, `POST`, `DELETE /api/watchlist`, limited to the signed-in user. DTOs and MapStruct, as elsewhere.
- A new account starts with an empty list. The two Bitcoin and Ethereum cards are removed.

### Prices and YTD

YTD is the change since the last close of the previous year.

- Crypto: current price from CoinGecko, all ids in one request (as in #121). The year-start price is fetched once per coin per year and stored.
- Stocks: Alpha Vantage, at most one quote per symbol per day, shared by holdings and watchlist. The previous year's close (monthly series) is fetched once per symbol per year and stored.
- The free Alpha Vantage plan allows about 25 requests a day. When it is used up, or no key is set, the last stored price is shown with its date, or "not available". One failed symbol does not fail the list.

## Delivery

One PR each, each leaving the app working:

1. Navigation, theme and breakpoints.
2. Overview.
3. Holdings, groups and delete confirmation.
4. Watchlist and stored prices in the backend.
5. Watchlist in the frontend.
6. Login, register and profile.

New logic is written test first. Each screen PR is checked with screenshots at 390, 834 and 1280 px.

## Left to the builder

- Component layout and naming.
- The two bar graphics are plain HTML and CSS; ECharts is removed once nothing uses it, which also shrinks the download.
