/**
 * Surgical CSS-token class remap for redesign areas.
 * Usage: node scripts/demo/redesign_token_remap.mjs <dirRel> [<dirRel>...]
 */
import fs from 'fs';
import path from 'path';

const replacements = [
  [/text-\[#0B1F3A\]/g, 'text-cx-ink'],
  [/text-\[#1B2433\]/g, 'text-cx-ink'],
  [/text-\[#6B7688\]/g, 'text-cx-muted'],
  [/text-\[#475569\]/g, 'text-cx-muted'],
  [/border-\[#E3E8EF\]/g, 'border-cx-line'],
  [/bg-\[#F6F8FB\]/g, 'bg-cx-canvas'],
  [/bg-\[#F8FAFC\]/g, 'bg-cx-canvas'],
  [/text-\[#1F6FEB\]/g, 'text-cx-primary'],
  [/bg-\[#1F6FEB\]/g, 'bg-cx-primary'],
  [/hover:bg-\[#1F6FEB\]/g, 'hover:bg-cx-primary'],
  [/focus:ring-\[#1F6FEB\]/g, 'focus:ring-cx-primary'],
  [/focus-visible:ring-\[#1F6FEB\]/g, 'focus-visible:ring-cx-primary'],
  [/focus:border-\[#1F6FEB\]/g, 'focus:border-cx-primary'],
  [/hover:bg-\[#F6F8FB\]/g, 'hover:bg-cx-canvas'],
  [/hover:text-\[#1F6FEB\]/g, 'hover:text-cx-primary'],
  [/bg-white(?![/\w-])/g, 'bg-cx-surface'],
  [/text-slate-600/g, 'text-cx-muted'],
  [/text-slate-500/g, 'text-cx-muted'],
  [/text-slate-700/g, 'text-cx-ink'],
  [/bg-slate-50/g, 'bg-cx-canvas'],
  [/bg-slate-100/g, 'bg-cx-canvas'],
  [/bg-slate-200/g, 'bg-cx-line'],
  [/bg-slate-800/g, 'bg-cx-primary'],
  [/border-slate-100/g, 'border-cx-line'],
  [/border-slate-200/g, 'border-cx-line'],
  [/text-2xl font-semibold(?! text-cx)/g, 'text-2xl font-semibold font-display text-cx-ink'],
];

function walk(dir, out = []) {
  if (!fs.existsSync(dir)) return out;
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, ent.name);
    if (ent.isDirectory()) walk(p, out);
    else if (/\.(tsx|ts|css)$/.test(ent.name)) out.push(p);
  }
  return out;
}

function remapFile(file) {
  let src = fs.readFileSync(file, 'utf8');
  const orig = src;
  for (const [re, to] of replacements) src = src.replace(re, to);
  if (src !== orig) {
    fs.writeFileSync(file, src);
    console.log('updated', path.relative(process.cwd(), file));
    return 1;
  }
  return 0;
}

let updated = 0;
for (const rel of process.argv.slice(2)) {
  const abs = path.join(process.cwd(), rel);
  const st = fs.statSync(abs);
  const files = st.isDirectory() ? walk(abs) : [abs];
  for (const file of files) updated += remapFile(file);
}
console.log(`files_updated=${updated}`);
