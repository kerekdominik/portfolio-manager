const path = require('node:path');
const workspace = path.join(__dirname, '../..');

// Same as the main app; paths in the report stay relative to the workspace, where SonarCloud looks for the files
module.exports = function configureKarma(config) {
  require('../../karma.conf.js')(config);
  config.set({
    basePath: workspace,
    coverageReporter: {...config.coverageReporter, dir: path.join(workspace, 'coverage/admin')}
  });
};
