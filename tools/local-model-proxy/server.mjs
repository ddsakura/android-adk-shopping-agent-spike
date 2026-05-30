import http from 'node:http';

const port = Number(process.env.PORT || 8787);
const host = process.env.HOST || '0.0.0.0';
const defaultModel = process.env.GEMINI_MODEL || 'gemini-2.5-flash';

function readJson(req) {
  return new Promise((resolve, reject) => {
    let body = '';
    req.setEncoding('utf8');
    req.on('data', chunk => {
      body += chunk;
    });
    req.on('end', () => {
      try {
        resolve(body ? JSON.parse(body) : {});
      } catch (error) {
        reject(error);
      }
    });
    req.on('error', reject);
  });
}

function sendJson(res, status, value) {
  res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
  res.end(JSON.stringify(value));
}

const server = http.createServer(async (req, res) => {
  if (req.method === 'GET' && req.url === '/health') {
    sendJson(res, 200, { ok: true });
    return;
  }

  if (req.method !== 'POST' || req.url !== '/model/generate') {
    sendJson(res, 404, { error: 'Not found' });
    return;
  }

  const apiKey = process.env.GEMINI_API_KEY;
  if (!apiKey) {
    sendJson(res, 500, { error: 'Set GEMINI_API_KEY before starting the local model proxy.' });
    return;
  }

  try {
    const body = await readJson(req);
    const model = body.model || defaultModel;
    const geminiRequest = body.request;

    if (!geminiRequest) {
      sendJson(res, 400, { error: 'Missing request payload.' });
      return;
    }

    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
    const geminiResponse = await fetch(url, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-goog-api-key': apiKey,
      },
      body: JSON.stringify(geminiRequest),
    });

    const responseText = await geminiResponse.text();
    res.writeHead(geminiResponse.status, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(responseText);
  } catch (error) {
    sendJson(res, 500, { error: error.message || String(error) });
  }
});

server.listen(port, host, () => {
  console.log(`Local model proxy listening on http://${host}:${port}`);
  console.log(`Forwarding to Gemini model ${defaultModel}`);
});
