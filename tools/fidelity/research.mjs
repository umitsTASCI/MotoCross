#!/usr/bin/env node
/**
 * MotoCross fidelity research helper.
 *
 * Calls Exa's /search endpoint and prints a compact, citeable digest so a
 * research session can record *facts and URLs* without pulling whole pages
 * into an agent's context. The API key is read from EXA_API_KEY and is never
 * written to disk.
 *
 * Usage:
 *   node tools/fidelity/research.mjs --query "2024 KTM 390 Duke owner's manual shift light rpm" \
 *        [--focus "shift warning light RPM1 RPM2"] [--num 4] [--chars 420]
 *
 * Output: JSON array of { title, url, published, highlights } on stdout.
 */
import { writeFileSync } from 'node:fs';
import dns from 'node:dns';

// Cloudflare-fronted hosts can resolve to an unreachable IPv6 route on some
// Windows setups; prefer IPv4 so a research run does not time out.
dns.setDefaultResultOrder('ipv4first');

const args = process.argv.slice(2);
const opt = (name, fallback = null) => {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
};

const query = opt('query');
if (!query) {
  console.error('usage: node tools/fidelity/research.mjs --query "<query>" [--focus "<figure>"] [--num 4] [--chars 420] [--save <file>]');
  process.exit(2);
}
const key = process.env.EXA_API_KEY;
if (!key) {
  console.error('EXA_API_KEY is not set');
  process.exit(2);
}
const numResults = Number(opt('num', '4'));
const maxChars = Number(opt('chars', '420'));
const focus = opt('focus');
const save = opt('save');

const contents = focus
  ? { highlights: { query: focus, highlightsPerUrl: 2, numSentences: 2 } }
  : { highlights: true };

const res = await fetch('https://api.exa.ai/search', {
  method: 'POST',
  headers: { 'content-type': 'application/json', 'x-api-key': key },
  body: JSON.stringify({ query, numResults, contents }),
});
if (!res.ok) {
  console.error(`exa ${res.status}: ${(await res.text()).slice(0, 400)}`);
  process.exit(1);
}
const body = await res.json();
const digest = (body.results ?? []).map((r) => ({
  title: r.title ?? '',
  url: r.url ?? '',
  published: r.publishedDate ?? null,
  highlights: (r.highlights ?? [])
    .map((h) => h.replace(/\s+/g, ' ').trim().slice(0, maxChars))
    .filter(Boolean),
}));
if (save) writeFileSync(save, JSON.stringify({ query, focus, results: digest }, null, 2));

// --brief keeps a batch of searches readable in an agent transcript: title, URL
// and the first highlight only. The full digest still lands in --save.
if (args.includes('--brief')) {
  for (const r of digest) {
    const head = (r.highlights[0] ?? '').slice(0, 180);
    console.log(`${r.title} | ${r.url}\n    ${head}`);
  }
} else {
  console.log(JSON.stringify(digest, null, 2));
}
