// Serves ./samples to the example app, plus routes that misbehave on purpose.
const { Buffer } = require('node:buffer');
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');

const PORT = 8099;
// A different port counts as a different server, so redirects go here.
const OTHER_PORT = 8098;
const SAMPLES = path.join(__dirname, 'samples');
const TYPES = {
  '.csv': 'text/csv',
  '.mp4': 'video/mp4',
  '.docx':
    'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  '.json': 'application/json',
  '.pdf': 'application/pdf',
  '.png': 'image/png',
  '.rtf': 'application/rtf',
  '.txt': 'text/plain; charset=utf-8',
  '.wav': 'audio/wav',
};

function sendFile(req, res, name) {
  // basename keeps requests inside ./samples.
  const file = path.join(SAMPLES, path.basename(name));
  if (!fs.existsSync(file)) {
    res.writeHead(404).end('Not found');
    return;
  }
  const { size } = fs.statSync(file);
  const type = TYPES[path.extname(file)] ?? 'application/octet-stream';
  // iOS reads videos in parts.
  const range = /^bytes=(\d+)-(\d*)$/.exec(req.headers.range ?? '');
  const start = Number(range?.[1] ?? 0);
  const end = Math.min(Number(range?.[2] || size - 1), size - 1);
  if (range && start > end) {
    res.writeHead(416, { 'Content-Range': `bytes */${size}` }).end();
    return;
  }
  res.writeHead(range ? 206 : 200, {
    'Content-Type': type,
    'Content-Length': end - start + 1,
    'Accept-Ranges': 'bytes',
    ...(range && { 'Content-Range': `bytes ${start}-${end}/${size}` }),
  });
  fs.createReadStream(file, { start, end }).pipe(res);
}

function sendSlowly(res) {
  const chunk = Buffer.alloc(50 * 1024, 'QuickView ');
  let left = 40;
  res.writeHead(200, {
    'Content-Type': 'text/plain',
    'Content-Length': chunk.length * left,
  });
  const timer = setInterval(() => {
    res.write(chunk);
    if (--left === 0) {
      clearInterval(timer);
      res.end();
    }
  }, 200);
  res.on('close', () => clearInterval(timer));
}

function handle(req, res) {
  const { pathname } = new URL(req.url, 'http://localhost');
  console.log(req.method, req.url, 'x-token:', req.headers['x-token'] ?? '-');
  if (pathname === '/slow.txt') {
    sendSlowly(res);
  } else if (pathname === '/no-extension') {
    sendFile(req, res, 'report.pdf');
  } else if (pathname === '/redirect') {
    const { hostname } = new URL(`http://${req.headers.host}`);
    const location = `http://${hostname}:${OTHER_PORT}/report.pdf`;
    res.writeHead(302, { Location: location }).end();
  } else {
    sendFile(req, res, decodeURIComponent(pathname));
  }
}

http.createServer(handle).listen(OTHER_PORT);
http
  .createServer(handle)
  .listen(PORT, () => console.log(`Samples on http://localhost:${PORT}`));
