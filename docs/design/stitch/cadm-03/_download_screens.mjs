import { spawnSync } from "node:child_process";
import { mkdirSync, existsSync, statSync, writeFileSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const proj = "1979142168471990840";
const root = dirname(fileURLToPath(import.meta.url));

const screens = [
  { id: "960eb89c6faf48caab5622d69e323332", dir: "s01_access_overview", title: "Access overview" },
  { id: "fdaa0b8af67447dcbd7b7ea995f52361", dir: "s02_role_catalogue", title: "Role catalogue" },
  { id: "f3e547ba14cb4370873d54668a334bee", dir: "s03_assignments", title: "Assignments list + detail" },
  { id: "7287c551c2794f758d3e81159ab882ec", dir: "s04_new_request", title: "New request" },
  { id: "53ce167d719948608eff2edc4ceb00b8", dir: "s05_approval_queue", title: "Approval queue" },
  { id: "0b434629f6fe4402a8784c33d1530fd7", dir: "s06_delegations", title: "Delegations" },
  { id: "3a0705db4aaa44519c968ec132a0f916", dir: "s07_effective_access", title: "Effective access" },
  { id: "a5961aafea7449cc827cbdbc528c9c22", dir: "s08_access_review", title: "Access review" },
];

function run(args) {
  const r = spawnSync("stitch", args, { encoding: "utf8", shell: true });
  if (r.status !== 0) {
    console.error("FAIL", args.join(" "), r.stderr || r.stdout);
  }
  return r.status === 0;
}

const indexRows = [];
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
  indexRows.push(
    `| ${s.dir} | ${s.title} | \`${s.id}\` | [canvas](https://stitch.google.com/projects/${proj}?node-id=${s.id}) |`
  );
}

const index = `# CADM-03 Stitch pack — eight first-release screens (US-009)

**Stitch project:** \`${proj}\` (CADM-03 Access Admin)  
**Canvas:** https://stitch.google.com/projects/${proj}  
**Design system:** \`2250471036774923558\` CampXSync CADM-03 Access Admin (primary \`#1F6FEB\`, canvas \`#F4F7FB\`)  
**Generated:** 2026-12-02 via Stitch MCP (\`GEMINI_3_5_FLASH_LITE\`)

| Folder | Screen | Stitch screen id | Link |
|---|---|---|---|
${indexRows.join("\n")}

Each folder contains \`code.html\` + \`screen.png\` (downloaded via authenticated \`stitch download\`).

**Required wording:** every screen includes **Assigned — takes effect at next sign-in/refresh** and Pending vs Active distinction.

**Owner review:** screen UI build for S1 may proceed after this pack is filed; Checkpoint 1 includes these designs for owner review.
`;
writeFileSync(join(root, "INDEX.md"), index, "utf8");
console.log("DOWNLOAD_COMPLETE");
