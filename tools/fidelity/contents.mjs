#!/usr/bin/env node
/**
 * MotoCross fidelity source checker.
 *
 * Fetches highlights for URLs a research session already has, so a source can
 * be cited with the exact sentence that supports an axis instead of the whole
 * page. Key from EXA_API_KEY; never written to disk.
 *
 *   node tools/fidelity/contents.mjs --urls urls.txt --focus "TFT display size" \
 *        [--sentences 1] [--chars 240] [--save out.json] [--brief]
 *
 * urls.txt: one absolute URL per line, `#` comments ignored.
 * Output: JSON array of { url, title, status, highlights }.
 */
import { readFileSync, writeFileSync } from 'node:fs';
import dns from 'node:dns';

dns.setDefaultResultOrder('ipv4first');

const args = process.argv.slice(2);
const opt = (name, fallback = null) => {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
};

const listFile = opt('urls');
const focus = opt('focus');
if (!listFile || !focus) {
  console.error('usage: node tools/fidelity/contents.mjs --urls <file> --focus "<fact>" [--sentences 1] [--chars 240] [--save out.json] [--brief]');
  process.exit(2);
}
const key = process.env.EXA_API_KEY;
if (!key) {
  console.error('EXA_API_KEY is not set');
  process.exit(2);
}

const urls = readFileSync(listFile, 'utf8')
  .split(/\r?\n/)
  .map((l) => l.trim())
  .filter((l) => l && !l.startsWith('#'));
if (urls.length === 0) {
  console.error('no urls');
  process.exit(2);
}

const maxChars = Number(opt('chars', '240'));
const sentences = Number(opt('sentences', '1'));

// The Exa front occasionally drops the first connection on this network; one
// retry with a short backoff keeps a research run from dying on a blip.
async function postWithRetry(url, payload) {
  for (let attempt = 1; attempt <= 3; attempt += 1) {
    try {
      return await fetch(url, {
        method: 'POST',
        headers: { 'content-type': 'application/json', 'x-api-key': key },
        body: JSON.stringify(payload),
      });
    } catch (err) {
      if (attempt === 3) throw err;
      await new Promise((r) => setTimeout(r, 1500 * attempt));
    }
  }
  throw new Error('unreachable');
}

const res = await postWithRetry('https://api.exa.ai/contents', {
  ids: urls,
  highlights: { query: focus, highlightsPerUrl: 1, numSentences: sentences },
});
if (!res.ok) {
  console.error(`exa ${res.status}: ${(await res.text()).slice(0, 400)}`);
  process.exit(1);
}

const body = await res.json();
const rows = (body.results ?? []).map((r) => ({
  url: r.url ?? '',
  title: r.title ?? '',
  status: r.status ?? (r.highlights?.length ? 'success' : 'unknown'),
  highlights: (r.highlights ?? [])
    .map((h) => h.replace(/\s+/g, ' ').trim().slice(0, maxChars))
    .filter(Boolean),
}));

const save = opt('save');
if (save) writeFileSync(save, JSON.stringify({ focus, results: rows }, null, 2));

if (args.includes('--brief')) {
  for (const r of rows) {
    console.log(`${r.status === 'success' && r.highlights.length ? 'OK ' : '-- '}${r.url}\n    ${r.highlights[0] ?? '(no highlight)'}`);
  }
} else {
  console.log(JSON.stringify(rows, null, 2));
}
