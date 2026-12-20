const http = require('node:http');

module.exports = {
  '/api': {
    target: 'http://127.0.0.1:8080',
    secure: false,
    changeOrigin: true,
    agent: new http.Agent({ keepAlive: true }),
  },
};
