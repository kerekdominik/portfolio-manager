# PortfolioFrontend

This project was generated with [Angular CLI](https://github.com/angular/angular-cli) version 18.2.7.

## Development server

Run `ng serve` for a dev server. Navigate to `http://localhost:4200/`. The application will automatically reload if you change any of the source files.

## Code scaffolding

Run `ng generate component component-name` to generate a new component. You can also use `ng generate directive|pipe|service|class|guard|interface|enum|module`.

## Build

Run `ng build` to build the project. The build artifacts will be stored in the `dist/` directory.

## Architecture

Which part may import which is listed in `sonar-architecture.json`; what is not listed there is forbidden. `npm run architecture` checks it, also in CI, and SonarCloud reads the same file for its Architecture page and for issues on pull requests:

- `core` stands alone.
- `components/services` may use `core`, and `shared` may use both.
- Every other folder in `components` is a screen. Screens do not import each other: what two of them need goes to `shared` or `components/services`.
- The admin app uses `core` and `shared` only.

A new screen has to be added to the file, otherwise the check fails. It also fails if files import each other in a circle or if an import cannot be found.

The texts of a screen that is loaded later are in its `texts.ts`, which adds its keys to `LazyTexts` itself, so `core/i18n` does not know the screens.

## Running unit tests

Run `ng test` to execute the unit tests via [Karma](https://karma-runner.github.io).

`npm test -- --watch=false` runs the tests of both apps. In watch mode name the app: `npx ng test portfolio-frontend` or `npx ng test admin`.

Add `--code-coverage` for a coverage report in `coverage/<app>/index.html`. CI does so, and SonarCloud reads the coverage from the `lcov.info` next to it.

## Running end-to-end tests

Run `ng e2e` to execute the end-to-end tests via a platform of your choice. To use this command, you need to first add a package that implements end-to-end testing capabilities.

## Further help

To get more help on the Angular CLI use `ng help` or go check out the [Angular CLI Overview and Command Reference](https://angular.dev/tools/cli) page.
