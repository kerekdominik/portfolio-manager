// Dev server proxy. Set BACKEND_PORT if the backend does not run on 8080 (match it with SERVER_PORT on the backend).
const target = `http://localhost:${process.env.BACKEND_PORT || 8080}`;

module.exports = Object.fromEntries(
  ['/api', '/oauth2', '/login/oauth2'].map((path) => [path, { target, secure: false }])
);
