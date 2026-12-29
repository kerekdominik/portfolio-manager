// Dev server proxy. Set BACKEND_PORT if the backend does not run on 8080 (match it with SERVER_PORT on the backend).
const target = `http://localhost:${process.env.BACKEND_PORT || 8080}`;

// Only the backend's sign-in paths: /oauth2/redirect is a page of the Angular app.
module.exports = Object.fromEntries(
  ['/api', '/oauth2/authorization', '/login/oauth2'].map((path) => [path, { target, secure: false }])
);
