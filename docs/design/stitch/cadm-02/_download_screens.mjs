import { spawnSync } from "node:child_process";
import { mkdirSync, existsSync, statSync } from "node:fs";
import { join } from "node:path";

const proj = "7813714091171467349";
const base = new URL(".", import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, "$1");
// On Windows file URL may be /d:/... — normalize
const root = decodeURIComponent(base.startsWith("/") && /^\/[A-Za-z]:/.test(base) ? base.slice(1) : base);

const screens = [
  { id: "47c5f1265f8f4caf827c18aa59da2631", dir: "s07_action_result_conflict" },
  { id: "0d8036fefabb4aee8b86579b44a0fd71", dir: "s07_action_result_failure" },
];

function run(args) {
  const r = spawnSync("stitch", args, { encoding: "utf8", shell: true });
  if (r.status !== 0) {
    console.error("FAIL", args.join(" "), r.stderr || r.stdout);
  }
  return r.status === 0;
}

for (const s of screens) {
  const d = join(root, s.dir);
  mkdirSync(d, { recursive: true });
  const html = join(d, "code.html");
  const png = join(d, "screen.png");
  console.log("===", s.dir, s.id);
  run(["download", "screen", s.id, "--project", proj, "-o", html]);
  run(["download", "screen", s.id, "--project", proj, "--format", "png", "-o", png]);
  for (const f of [html, png]) {
    if (existsSync(f)) console.log(" ", f, statSync(f).size);
    else console.log("  MISSING", f);
  }
}
console.log("DOWNLOAD_COMPLETE");
