const target = `http://localhost:${process.env.BACKEND_PORT || 8080}`;

// HSTS from the backend would make the browser force HTTPS on every port of the host name,
// so that the other apps on the machine stop loading over plain HTTP.
const dropHsts = (proxy) =>
  proxy.on('proxyRes', (response) => delete response.headers['strict-transport-security']);

// Only the backend's sign-in paths: /oauth2/redirect is a page of the Angular app.
module.exports = Object.fromEntries(
  ['/api', '/oauth2/authorization', '/login/oauth2'].map((path) => [path, { target, secure: false, configure: dropHsts }])
);
