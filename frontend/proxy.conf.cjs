const http = require('node:http');

// Dev server (8001) forwards /api to the gateway on 8080, the same path the Docker storefront (8000) uses.
module.exports = {
  '/api': {
    target: 'http://127.0.0.1:8080',
    secure: false,
    changeOrigin: true,
    agent: new http.Agent({ keepAlive: true }),
  },
};
