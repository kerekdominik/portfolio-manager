/** Which part of the frontend may import which, see "Architecture" in the README. Run it with: npm run architecture */

/** What several screens use; every other folder in components is a screen. */
const SERVICES = '^src/app/components/services/';
const SCREENS = '^src/app/components/(?!services/)';

module.exports = {
  forbidden: [
    {
      name: 'no-circular',
      comment: 'Files that import each other cannot be understood or changed on their own.',
      severity: 'error',
      from: {},
      to: {circular: true}
    },
    {
      name: 'no-screen-from-below',
      comment: 'core, shared and the services are used by the screens, never the other way round.',
      severity: 'error',
      from: {path: ['^src/app/(core|shared)/', SERVICES]},
      to: {path: SCREENS}
    },
    {
      name: 'no-screen-from-screen',
      comment: 'Move what two screens need to shared or to the services.',
      severity: 'error',
      from: {path: '^src/app/components/(?!services/)([^/]+)/'},
      to: {path: SCREENS, pathNot: '^src/app/components/$1/'}
    },
    {
      name: 'core-stands-alone',
      comment: 'core is the lowest part, so it uses neither shared nor the services.',
      severity: 'error',
      from: {path: '^src/app/core/'},
      to: {path: ['^src/app/shared/', SERVICES]}
    },
    {
      name: 'admin-only-uses-the-common-parts',
      comment: 'The admin app is built on its own and knows no screen of the main app.',
      severity: 'error',
      from: {path: '^projects/admin/'},
      to: {path: '^src/app/components/'}
    },
    {
      name: 'nothing-missing',
      comment: 'An import that cannot be found would not be checked.',
      severity: 'error',
      from: {},
      to: {couldNotResolve: true}
    }
  ],
  options: {
    doNotFollow: {path: 'node_modules'},
    // also what is imported only as a type
    tsPreCompilationDeps: true,
    tsConfig: {fileName: 'tsconfig.json'},
    enhancedResolveOptions: {exportsFields: ['exports'], conditionNames: ['import', 'require', 'node', 'default', 'types']}
  }
};
