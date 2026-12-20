import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createApp } from './app.mjs';

const app = createApp();
const webRoot = fileURLToPath(new URL('../../web/', import.meta.url));
const MIME = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css' };
const port = Number(process.env.PORT ?? 8080);

createServer(async (req, res) => {
  const url = new URL(req.url, 'http://localhost');
  if (url.pathname.startsWith('/api/') || url.pathname === '/health') {
    let body = {};
    if (req.method !== 'GET') {
      const chunks = []; for await (const c of req) chunks.push(c);
      try { body = JSON.parse(Buffer.concat(chunks).toString() || '{}'); }
      catch { res.writeHead(400, { 'content-type': 'application/json' });
        return res.end(JSON.stringify({ error: { code: 'BAD_JSON', message: 'Request body must be JSON.' } })); }
    }
    const { status, body: payload } = await app.handle(req.method, url.pathname + url.search, req.headers, body);
    res.writeHead(status, { 'content-type': 'application/json', 'x-correlation-id': payload.meta?.request_id ?? '' });
    return res.end(JSON.stringify(payload));
  }
  const file = normalize(join(webRoot, url.pathname === '/' ? 'index.html' : url.pathname));
  if (!file.startsWith(webRoot)) { res.writeHead(403); return res.end(); }
  try {
    const content = await readFile(file);
    res.writeHead(200, { 'content-type': MIME[extname(file)] ?? 'application/octet-stream' });
    res.end(content);
  } catch { res.writeHead(404); res.end('Not found'); }
}).listen(port, () => console.log(`DDI platform (dev) listening on http://localhost:${port}`));
