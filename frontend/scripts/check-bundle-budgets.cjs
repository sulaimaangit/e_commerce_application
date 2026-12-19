const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const outputDir = path.resolve(__dirname, '../dist/ecommerce-ui/browser');
const index = fs.readFileSync(path.join(outputDir, 'index.html'), 'utf8');
const initialFiles = new Set(
  [...index.matchAll(/<script[^>]+src="([^"]+)"/g)].map((match) =>
    path.basename(match[1]),
  ),
);

function javascriptFiles(directory) {
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const file = path.join(directory, entry.name);
    return entry.isDirectory() ? javascriptFiles(file) : file.endsWith('.js') ? [file] : [];
  });
}

function gzipSize(file) {
  return zlib.gzipSync(fs.readFileSync(file), { level: 9 }).length;
}

const files = javascriptFiles(outputDir);
const initial = files.filter((file) => initialFiles.has(path.basename(file)));
const lazy = files.filter((file) => !initialFiles.has(path.basename(file)));
const initialBytes = initial.reduce((total, file) => total + gzipSize(file), 0);
const failures = [];

console.log(`Initial JavaScript: ${(initialBytes / 1024).toFixed(2)} KB gzip (limit 150 KB)`);
if (initialBytes > 150 * 1024) failures.push('initial JavaScript exceeds 150 KB gzip');

for (const file of lazy) {
  const bytes = gzipSize(file);
  if (bytes > 50 * 1024) {
    failures.push(`${path.basename(file)} exceeds 50 KB gzip (${(bytes / 1024).toFixed(2)} KB)`);
  }
}

const largestLazy = Math.max(0, ...lazy.map(gzipSize));
console.log(`Largest lazy JavaScript chunk: ${(largestLazy / 1024).toFixed(2)} KB gzip (limit 50 KB)`);
if (failures.length) {
  console.error(failures.join('\n'));
  process.exitCode = 1;
}
