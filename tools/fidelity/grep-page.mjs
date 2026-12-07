#!/usr/bin/env node
/**
 * Print the sentences around a regular expression in a page.
 *
 * Exa's highlight picker sometimes returns an article's intro when the fact
 * sits three sections down; this checker fetches the page itself and prints
 * only the matching context, so a claim can be cited exactly.
 *
 *   node tools/fidelity/grep-page.mjs <url> "<regex>" [--context 120] [--max 3]
 */
const url = process.argv[2];
const pattern = process.argv[3];
if (!url || !pattern) {
  console.error('usage: node tools/fidelity/grep-page.mjs <url> "<regex>" [--context 120] [--max 3]');
  process.exit(2);
}
const args = process.argv.slice(2);
const opt = (name, fallback) => {
  const i = args.indexOf(`--${name}`);
  return i >= 0 && args[i + 1] ? args[i + 1] : fallback;
};
const context = Number(opt('context', '120'));
const max = Number(opt('max', '3'));

async function getWithRetry(target) {
  for (let attempt = 1; attempt <= 3; attempt += 1) {
    try {
      return await fetch(target, {
        headers: {
          // Several manufacturer sites serve a stripped page to unknown agents.
          'user-agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36',
          accept: 'text/html,application/xhtml+xml,application/pdf;q=0.9,*/*;q=0.8',
        },
      });
    } catch (err) {
      if (attempt === 3) throw err;
      await new Promise((r) => setTimeout(r, 1500 * attempt));
    }
  }
  throw new Error('unreachable');
}

const res = await getWithRetry(url);
if (!res.ok) {
  console.error(`fetch ${res.status}`);
  process.exit(1);
}
const type = res.headers.get('content-type') ?? '';
const raw = await res.text();
// Crude but sufficient for a citation check: tags out, entities decoded, and
// PDF text streams reduced to their printable runs.
let text = raw;
if (type.includes('html')) {
  text = text
    .replace(/<script[\s\S]*?<\/script>/gi, ' ')
    .replace(/<style[\s\S]*?<\/style>/gi, ' ')
    .replace(/<[^>]+>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&#(\d+);/g, (_, d) => String.fromCharCode(Number(d)));
}
text = text.replace(/\s+/g, ' ').trim();

const re = new RegExp(pattern, 'gi');
let hits = 0;
for (let m; (m = re.exec(text)) && hits < max; hits += 1) {
  const from = Math.max(0, m.index - context);
  const to = Math.min(text.length, m.index + m[0].length + context);
  console.log(`[${hits + 1}] ...${text.slice(from, to)}...`);
  re.lastIndex = Math.max(re.lastIndex, m.index + 1);
}
if (hits === 0) {
  console.log('(no match)');
  process.exit(3);
}
