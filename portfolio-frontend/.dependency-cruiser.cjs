/**
 * Which part of the frontend may use which is in sonar-architecture.json, which SonarCloud reads too.
 * See "Architecture" in the README. Run it with: npm run architecture
 */
const {groups, constraints} = require('./sonar-architecture.json').perspectives[0];

/** src/app/core/** becomes ^src/app/core/ */
const paths = Object.fromEntries(groups.map(({label, patterns}) => [label, `^${patterns[0].replace(/\*\*$/, '')}`]));
const APP = '^(src/app|projects)/';
/** They put the app together: the routes, the menu and so on. */
const APP_FILES = '^src/app/[^/]+$';

const onlyWhatIsAllowed = groups.map(({label}) => {
  const allowed = constraints.filter(({from}) => from === label).map(({to}) => to);
  return {
    name: `${label}-uses-only-what-it-may`,
    comment: `${label} may use: ${allowed.join(', ') || 'nothing else'}. What two screens need goes to shared or the services.`,
    severity: 'error',
    from: {path: paths[label]},
    to: {path: APP, pathNot: [APP_FILES, ...[label, ...allowed].map(part => paths[part])]}
  };
});

module.exports = {
  forbidden: [
    ...onlyWhatIsAllowed,
    {
      name: 'every-folder-has-a-place',
      comment: 'Add a new screen or folder to sonar-architecture.json, or nothing about it is checked.',
      severity: 'error',
      from: {},
      to: {path: APP, pathNot: [APP_FILES, ...Object.values(paths)]}
    },
    {
      name: 'no-way-around-through-the-app-files',
      comment: 'They know every screen. Only tests may use them, for example to check a route.',
      severity: 'error',
      from: {path: Object.values(paths), pathNot: '\\.spec\\.ts$'},
      to: {path: APP_FILES}
    },
    {
      name: 'no-circular',
      comment: 'Files that import each other cannot be understood or changed on their own.',
      severity: 'error',
      from: {},
      to: {circular: true}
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
