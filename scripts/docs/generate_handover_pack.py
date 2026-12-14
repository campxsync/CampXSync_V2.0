#!/usr/bin/env python3
"""
CampXSync Domain-Agnostic Handover Pack Generator
Usage:
  python scripts/docs/generate_handover_pack.py --version v2.4 --update-root
"""

import argparse
import csv
import datetime
import re
import subprocess
from collections import Counter, defaultdict
from pathlib import Path
from typing import Dict, List, Optional, Tuple


# ---------------------------------------------------------------------------
# Helpers: Git, CSV, Markdown, Section Parser
# ---------------------------------------------------------------------------

def run_git(repo: Path, args: List[str]) -> str:
    res = subprocess.run(
        ["git"] + args,
        cwd=str(repo),
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    return res.stdout.strip()


def read_csv_rows(path: Path) -> List[Dict[str, str]]:
    if not path.exists():
        return []
    with path.open("r", encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def esc_md(val: Optional[str]) -> str:
    if not val:
        return ""
    return val.replace("|", r"\|").replace("\r\n", " ").replace("\n", " ").strip()


def domain_of(code: str) -> str:
    code = (code or "").strip()
    if not code:
        return "OTHER"
    return code.split("-")[0].split(" ")[0].upper()


def parse_notes_sections(notes_path: Path) -> Dict[str, str]:
    """Parse level-2 markdown sections (## SECTION_NAME) from HANDOVER_NOTES.md."""
    if not notes_path.exists():
        return {}
    text = notes_path.read_text(encoding="utf-8", errors="replace")
    sections: Dict[str, List[str]] = {}
    current: Optional[str] = None
    for line in text.splitlines():
        m = re.match(r"^##\s+([A-Z0-9_]+)\s*$", line.strip())
        if m:
            current = m.group(1)
            sections[current] = []
        elif current is not None:
            sections[current].append(line)
    return {k: "\n".join(v).strip() for k, v in sections.items()}


def detect_previous_inspection_date(handover_root: Path, current_version: str, snapshot_date: str) -> str:
    """Detect the inspection/snapshot date of the most recent prior version folder, else 14 days before snapshot_date."""
    if handover_root.exists():
        ver_dirs = sorted(
            [d for d in handover_root.iterdir() if d.is_dir() and re.match(r"^v\d+(\.\d+)*$", d.name, re.I) and d.name.lower() != current_version.lower()],
            key=lambda d: [int(x) for x in re.findall(r"\d+", d.name)],
            reverse=True,
        )
        for d in ver_dirs:
            for md in sorted(d.glob("CAMPXSYNC_COMPLETE_PROJECT_HANDOVER*.md")):
                head = md.read_text(encoding="utf-8", errors="replace")[:1500]
                m = re.search(r"(?:Inspection date|Version & Date|Snapshot)[^0-9]*(20\d\d-\d\d-\d\d)", head, re.I)
                if m:
                    return m.group(1)
    dt = datetime.date.fromisoformat(snapshot_date) - datetime.timedelta(days=14)
    return dt.isoformat()


def list_archived_versions(handover_root: Path, current_version: str) -> List[str]:
    if not handover_root.exists():
        return []
    dirs = [
        d.name
        for d in handover_root.iterdir()
        if d.is_dir() and re.match(r"^v\d+(\.\d+)*$", d.name, re.I) and d.name.lower() != current_version.lower()
    ]
    return sorted(dirs, key=lambda n: [int(x) for x in re.findall(r"\d+", n)])


# ---------------------------------------------------------------------------
# Dynamic Repository Scanners (100% Domain-Agnostic)
# ---------------------------------------------------------------------------

def scan_services(repo: Path) -> List[Dict]:
    services_root = repo / "services"
    found = []
    if not services_root.exists():
        return found
    for domain_dir in sorted(services_root.iterdir()):
        if not domain_dir.is_dir():
            continue
        for svc_dir in sorted(domain_dir.iterdir()):
            if not svc_dir.is_dir():
                continue
            java_files = list(svc_dir.rglob("*.java"))
            test_files = [p for p in java_files if "/src/test/" in p.as_posix()]
            main_files = [p for p in java_files if p not in test_files]
            found.append(
                {
                    "domain": domain_dir.name,
                    "service": svc_dir.name,
                    "rel_path": svc_dir.relative_to(repo).as_posix(),
                    "pom": (svc_dir / "pom.xml").exists(),
                    "main_java": len(main_files),
                    "test_java": len(test_files),
                }
            )
    return found


def parse_gateway_config(repo: Path) -> Tuple[List[Tuple[str, str, int]], Dict[str, str]]:
    """Extract /api/v1/* route prefixes -> target port/env from GatewayConfig.java."""
    gw_path = repo / "api-gateway" / "src" / "main" / "java" / "com" / "campx" / "gateway" / "config" / "GatewayConfig.java"
    if not gw_path.exists():
        return [], {}
    text = gw_path.read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines()

    # Map constant/env names to default ports where declared in GatewayConfig
    const_ports: Dict[str, str] = {}
    for m in re.finditer(r'([A-Z0-9_]+(?:URL|PORT|BASE))\b[^;\n]*?(80\d\d|81\d\d|82\d\d)', text):
        const_ports[m.group(1)] = m.group(2)

    routes: List[Tuple[str, str, int]] = []
    seen = set()
    for idx, line in enumerate(lines, 1):
        if "/api/v1/" not in line:
            continue
        prefixes = re.findall(r'"(/api/v1/[^"]+)"', line)
        ctx = "\n".join(lines[max(0, idx - 3) : min(len(lines), idx + 4)])
        ports = re.findall(r'\b(80\d\d|81\d\d|82\d\d)\b', ctx)
        target = ports[0] if ports else ""
        if not target:
            for cname, cport in const_ports.items():
                if cname in ctx:
                    target = f":{cport} ({cname})"
                    break
        if not target:
            target = "env/config"
        else:
            if target.isdigit():
                target = f":{target}"
        for p in prefixes:
            if p not in seen:
                seen.add(p)
                routes.append((p, target, idx))
    return routes, const_ports


def parse_gateway_rate_limiters(repo: Path) -> List[Dict[str, str]]:
    """Dynamically extract rate-limiter group constants and default limits/bursts from GatewayRateLimiter.java."""
    rl_path = repo / "api-gateway" / "src" / "main" / "java" / "com" / "campx" / "gateway" / "security" / "GatewayRateLimiter.java"
    if not rl_path.exists():
        return []
    text = rl_path.read_text(encoding="utf-8", errors="replace")
    groups: List[Dict[str, str]] = []
    # Find public static final String GROUP_* = "group-name";
    group_consts = re.findall(r'public\s+static\s+final\s+String\s+(GROUP_[A-Z0-9_]+)\s*=\s*"([^"]+)"', text)
    for const_name, group_name in group_consts:
        # Look for GroupSpec or put(GROUP_..., ...) defaults in file
        m_spec = re.search(
            rf'{re.escape(const_name)}[^\n;]*?(\d+)\s*,\s*(\d+)',
            text,
        )
        if not m_spec:
            m_spec = re.search(
                rf'"{re.escape(group_name)}"[^\n;]*?(\d+)\s*,\s*(\d+)',
                text,
            )
        limit_info = f"{m_spec.group(1)}/window, burst {m_spec.group(2)}" if m_spec else "configured via env/default"
        groups.append({"constant": const_name, "group": group_name, "defaults": limit_info})
    return groups


def parse_start_stack_ports(repo: Path) -> List[Tuple[str, str]]:
    """Extract service name -> port mappings from scripts/dev/start_stack.ps1."""
    ps_path = repo / "scripts" / "dev" / "start_stack.ps1"
    if not ps_path.exists():
        return []
    text = ps_path.read_text(encoding="utf-8", errors="replace")
    found: List[Tuple[str, str]] = []
    seen = set()
    # Match patterns like Name = "..." ... Port = 81xx or -Port 81xx or service dirs near ports
    for m in re.finditer(r'Name\s*=\s*"([^"]+)"[^\n}]*?Port\s*=\s*(\d{4})', text):
        key = (m.group(1), m.group(2))
        if key not in seen:
            seen.add(key)
            found.append(key)
    if not found:
        # Fallback: match service directory + port on nearby lines
        lines = text.splitlines()
        for i, line in enumerate(lines):
            ms = re.search(r'([a-z0-9\-]+-service|api-gateway|frontend)', line)
            mp = re.search(r'\b(3000|80\d\d|81\d\d|82\d\d)\b', "\n".join(lines[max(0, i - 1) : min(len(lines), i + 3)]))
            if ms and mp:
                key = (ms.group(1), mp.group(1))
                if key not in seen:
                    seen.add(key)
                    found.append(key)
    return sorted(found, key=lambda x: int(x[1]))


def scan_migrations_and_rls(repo: Path) -> Tuple[List[Tuple[str, float, str]], List[Tuple[str, float, str]], List[str], Dict[str, List[str]]]:
    """Scan database/migrations/*.sql, classify untracked (??) as DRAFTED - NOT APPLIED TO DEV, and extract FORCE RLS tables per schema."""
    mig_dir = repo / "database" / "migrations"
    if not mig_dir.exists():
        return [], [], [], {}

    # Detect untracked migration files via git status --porcelain
    porcelain = run_git(repo, ["status", "--porcelain", "database/migrations/"])
    untracked_names = set()
    for line in porcelain.splitlines():
        if line.startswith("?? "):
            rel = line[3:].strip().strip('"')
            untracked_names.add(Path(rel).name)

    sql_files = sorted(mig_dir.glob("*.sql"))
    snap_files = sorted(f.name for f in mig_dir.glob("*.json"))
    applied: List[Tuple[str, float, str]] = []
    drafted: List[Tuple[str, float, str]] = []
    force_rls_by_schema: Dict[str, set] = defaultdict(set)

    force_rls_re = re.compile(
        r'ALTER\s+TABLE\s+(?:IF\s+EXISTS\s+)?(?:ONLY\s+)?([a-zA-Z_][a-zA-Z0-9_]*)\.([a-zA-Z_][a-zA-Z0-9_]*)\s+FORCE\s+ROW\s+LEVEL\s+SECURITY',
        re.I,
    )

    for f in sql_files:
        name = f.name
        size_kb = round(f.stat().st_size / 1024.0, 1)
        is_rollback = ".rollback." in name.lower()
        is_untracked = name in untracked_names
        if is_untracked:
            drafted.append((name, size_kb, "ROLLBACK (DRAFTED)" if is_rollback else "DRAFTED - NOT APPLIED TO DEV"))
        else:
            applied.append((name, size_kb, "ROLLBACK SCRIPT" if is_rollback else "APPLIED / REPO BASELINE"))
            if not is_rollback:
                sql_text = f.read_text(encoding="utf-8", errors="replace")
                for m in force_rls_re.finditer(sql_text):
                    force_rls_by_schema[m.group(1).lower()].add(f"{m.group(1).lower()}.{m.group(2).lower()}")

    rls_sorted = {schema: sorted(tables) for schema, tables in sorted(force_rls_by_schema.items())}
    return applied, drafted, snap_files, rls_sorted


def scan_frontend(repo: Path) -> Tuple[List[str], List[str], List[str], Dict[str, List[str]], Dict[str, List[str]]]:
    app_dir = repo / "frontend" / "src" / "app"
    pages = sorted(app_dir.rglob("page.tsx")) if app_dir.exists() else []
    bff_routes = sorted((app_dir / "api").rglob("route.ts")) if (app_dir / "api").exists() else []

    def to_route(p: Path) -> str:
        rel = p.parent.relative_to(app_dir)
        parts = [seg for seg in rel.parts if not (seg.startswith("(") and seg.endswith(")"))]
        return "/" + "/".join(parts) if parts else "/"

    page_routes = sorted(set(to_route(p) for p in pages))
    api_routes = sorted(set(to_route(r) for r in bff_routes))

    def group_key(route: str, is_api: bool = False) -> str:
        parts = [seg for seg in route.strip("/").split("/") if seg]
        if not parts:
            return "/"
        if is_api and parts[0] == "api" and len(parts) >= 2:
            return f"/api/{parts[1]}"
        if len(parts) >= 2:
            return f"/{parts[0]}/{parts[1]}"
        return f"/{parts[0]}"

    pages_by_group: Dict[str, List[str]] = defaultdict(list)
    for r in page_routes:
        pages_by_group[group_key(r, False)].append(r)

    api_by_group: Dict[str, List[str]] = defaultdict(list)
    for r in api_routes:
        api_by_group[group_key(r, True)].append(r)

    mw_path = repo / "frontend" / "src" / "middleware.ts"
    mw_text = mw_path.read_text(encoding="utf-8", errors="replace") if mw_path.exists() else ""
    allowlists = sorted(set(re.findall(r'CAMPX_[A-Z0-9_]+ALLOWLIST[A-Z0-9_]*', mw_text)))
    return page_routes, api_routes, allowlists, dict(sorted(pages_by_group.items())), dict(sorted(api_by_group.items()))


def scan_docs_and_evidence(repo: Path) -> Dict[str, List[str]]:
    docs_dir = repo / "docs"
    if not docs_dir.exists():
        return {"restart_proofs": [], "ui_results": [], "design_refs": [], "step0_reports": [], "reports": [], "user_stories": []}

    def rels(paths: List[Path]) -> List[str]:
        return sorted(set(p.relative_to(repo).as_posix() for p in paths if "/archive/" not in p.as_posix().lower()))

    return {
        "restart_proofs": rels(list(docs_dir.rglob("RESTART_PROOF.json"))),
        "ui_results": rels(list(docs_dir.rglob("RESULTS.json"))),
        "design_refs": rels(list(docs_dir.rglob("DESIGN_REFERENCE.md"))),
        "step0_reports": rels(list(docs_dir.rglob("STEP0_INVENTORY_REPORT.md"))),
        "reports": rels(list((docs_dir / "reports").glob("*.md"))) if (docs_dir / "reports").exists() else [],
        "user_stories": rels(list((docs_dir / "user-stories").glob("*.csv"))) if (docs_dir / "user-stories").exists() else [],
    }


# ---------------------------------------------------------------------------
# Generator Entrypoint
# ---------------------------------------------------------------------------

def main():
    parser = argparse.ArgumentParser(
        description="Generate a ground-truth CampXSync project handover pack (12 files) dynamically from repository sources."
    )
    parser.add_argument("--version", required=True, help="Handover pack version folder (e.g. v2.4)")
    parser.add_argument("--date", default=datetime.date.today().isoformat(), help="Inspection/snapshot date (YYYY-MM-DD, default: today)")
    parser.add_argument("--since", default=None, help="Git log --since date (YYYY-MM-DD, default: prior version date or 14 days prior)")
    parser.add_argument("--update-root", action="store_true", help="Also update root docs/project-handover/CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md")
    parser.add_argument("--repo", default=None, help="Repository root path (default: auto-detected from script location)")
    args = parser.parse_args()

    repo = Path(args.repo).resolve() if args.repo else Path(__file__).resolve().parents[2]
    version_slug = args.version.strip().lower()
    version_upper = version_slug.upper()
    snapshot_date = args.date.strip()
    handover_root = repo / "docs" / "project-handover"
    out_dir = handover_root / version_slug
    out_dir.mkdir(parents=True, exist_ok=True)

    since_date = args.since.strip() if args.since else detect_previous_inspection_date(handover_root, version_slug, snapshot_date)
    archived_versions = list_archived_versions(handover_root, version_slug)
    master_filename = f"CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_{version_upper}.md"

    # Load human-maintained wave notes (gracefully empty if absent)
    notes = parse_notes_sections(handover_root / "HANDOVER_NOTES.md")
    active_wave_summary = notes.get("ACTIVE_WAVE_SUMMARY", "_No active wave summary provided in `HANDOVER_NOTES.md`._")
    next_session_resume = notes.get("NEXT_SESSION_RESUME", "_No resume notes provided in `HANDOVER_NOTES.md`._")
    pre_registry_modules = notes.get("PRE_REGISTRY_MODULES", "_None currently tracked outside `MODULE_STATUS_REGISTRY.csv`._")
    open_discrepancies = notes.get("OPEN_DISCREPANCIES", "_No open discrepancies recorded in `HANDOVER_NOTES.md`._")
    external_dependencies = notes.get("EXTERNAL_DEPENDENCIES", "_No external dependencies recorded in `HANDOVER_NOTES.md`._")

    # Live Git data
    head_sha = run_git(repo, ["rev-parse", "--short", "HEAD"])
    active_branch = run_git(repo, ["rev-parse", "--abbrev-ref", "HEAD"])
    branch_vv = run_git(repo, ["branch", "-vv"])
    log_since = run_git(repo, ["log", f"--since={since_date}", "--oneline"])
    status_short = run_git(repo, ["status", "--short"])
    log_lines = [ln for ln in log_since.splitlines() if ln.strip()]
    status_lines = [ln for ln in status_short.splitlines() if ln.strip()]

    # Live CSV registries
    reg_rows = read_csv_rows(repo / "docs" / "MODULE_STATUS_REGISTRY.csv")
    pend_rows = read_csv_rows(repo / "docs" / "reports" / "PENDING_AND_BLOCKED_USER_STORIES.csv")

    # Group registry dynamically by domain prefix
    reg_by_domain: Dict[str, List[Dict[str, str]]] = defaultdict(list)
    for r in reg_rows:
        reg_by_domain[domain_of(r.get("code", ""))].append(r)

    status_counts = Counter(r.get("status", "Unknown") for r in reg_rows)

    # Group pending stories dynamically by domain & module
    pend_by_domain: Dict[str, List[Dict[str, str]]] = defaultdict(list)
    pend_by_mod = Counter()
    pend_by_cat = Counter()
    for r in pend_rows:
        mod = r.get("Module", "UNKNOWN")
        pend_by_domain[domain_of(mod)].append(r)
        pend_by_mod[mod] += 1
        pend_by_cat[r.get("Category", "Uncategorized")] += 1

    # Live code, DB, frontend, docs scans
    services = scan_services(repo)
    gw_routes, _ = parse_gateway_config(repo)
    rate_limiters = parse_gateway_rate_limiters(repo)
    stack_ports = parse_start_stack_ports(repo)
    applied_migs, drafted_migs, snap_migs, force_rls_by_schema = scan_migrations_and_rls(repo)
    page_routes, api_routes, allowlists, pages_by_group, api_by_group = scan_frontend(repo)
    evidence = scan_docs_and_evidence(repo)

    # Dynamic domain summary table
    domain_summary_rows = []
    for dom in sorted(reg_by_domain.keys()):
        rows = reg_by_domain[dom]
        st_c = Counter(r.get("status", "Unknown") for r in rows)
        st_str = ", ".join(f"{k}: {v}" for k, v in st_c.most_common())
        ports = sorted(set(re.findall(r':(80\d\d|81\d\d|82\d\d)', " ".join(r.get("what exists", "") for r in rows))))
        port_str = ", ".join(f"`:{p}`" for p in ports) if ports else "—"
        domain_summary_rows.append(f"| **`{dom}`** | {len(rows)} | {port_str} | {esc_md(st_str)} |")
    domain_summary_table = "\n".join(domain_summary_rows)

    # Dynamic port map table from start_stack.ps1
    port_map_rows = "\n".join(f"| `{svc}` | `:{port}` |" for svc, port in stack_ports) if stack_ports else "| _(Run `scripts/dev/start_stack.ps1` inspection)_ | — |"

    archived_str = ", ".join(f"`docs/project-handover/{v}/`" for v in archived_versions) if archived_versions else "_None_"

    # -----------------------------------------------------------------------
    # FILE 1: CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md
    # (With context-appropriate relative link to master snapshot)
    # -----------------------------------------------------------------------
    def render_manual(master_link: str, index_link: str) -> str:
        return f"""# CampXSync Project Handover & User / Operator Manual ({version_upper})

- **Version & Snapshot:** `{version_upper}`
- **Inspection date:** `{snapshot_date}`
- **Working Branch & HEAD:** `{active_branch}` @ `{head_sha}`
- **Target Environment:** DEV Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)
- **Forbidden Environments:** Production `ekspahbsbwdpraaqfqui` · Legacy Staging `kpwdvvcschankgggitnj` (BANNED)
- **Authoritative Full Handover:** [{master_filename}]({master_link}) · **Index:** [PROJECT_DOCUMENTATION_INDEX.md]({index_link})
- **Archived Packs:** {archived_str}

---

## 1. Executive Summary (As of {snapshot_date})

CampXSync is a multi-tenant College ERP & Student Lifecycle Management platform following the transactional architecture:
`Next.js 15 UI / BFF (zero @/lib/db for new work) -> API Gateway (:8080, JWT + HMAC) -> Java 1.8 Microservices (JDK HttpServer) -> Supabase PostgreSQL (azulbaxszsqxymqmlwfe, FORCE RLS) -> Intelligence Layer / sys.outbox_events`

### Active Wave Highlights
{active_wave_summary}

### Registered Domain Summary (`docs/MODULE_STATUS_REGISTRY.csv`: {len(reg_rows)} Modules)
| Domain | Modules | Discovered Ports | Status Breakdown |
|---|---:|---|---|
{domain_summary_table}

### Pre-Registry / In-Flight Modules
{pre_registry_modules}

---

## 2. Local Stack Operations & Discovered Port Map

```powershell
# Start full DEV stack via supervisor (requires >= 3 GB free RAM)
powershell -ExecutionPolicy Bypass -File scripts/dev/start_stack.ps1

# Check stack health
powershell -ExecutionPolicy Bypass -File scripts/dev/check_stack.ps1

# Stop stack safely (always kills supervisor before ports)
powershell -ExecutionPolicy Bypass -File scripts/dev/stop_stack.ps1

# Restart a single service
powershell -ExecutionPolicy Bypass -File scripts/dev/restart_service.ps1 <service-name>
```

### Discovered Stack Services & Ports (`scripts/dev/start_stack.ps1`)
| Service | Port |
|---|---:|
{port_map_rows}

### Fail-Closed Middleware Allowlists (`frontend/src/middleware.ts` — {len(allowlists)} Guards)
{chr(10).join(f"- `{a}`" for a in allowlists)}

---

## 3. Next-Session Resume Steps

{next_session_resume}
"""

    (out_dir / "CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md").write_text(
        render_manual(f"./{master_filename}", "./PROJECT_DOCUMENTATION_INDEX.md"),
        encoding="utf-8",
    )
    if args.update_root:
        (handover_root / "CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md").write_text(
            render_manual(f"./{version_slug}/{master_filename}", f"./{version_slug}/PROJECT_DOCUMENTATION_INDEX.md"),
            encoding="utf-8",
        )

    # -----------------------------------------------------------------------
    # FILE 2: CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_<VERSION_UPPER>.md
    # -----------------------------------------------------------------------
    total_rls_tables = sum(len(v) for v in force_rls_by_schema.values())
    master_md = f"""# CampXSync Complete Project Handover {version_upper}

- **Version & Snapshot:** `{version_upper}`
- **Inspection date:** `{snapshot_date}`
- **Working Branch & HEAD:** `{active_branch}` @ `{head_sha}`
- **Target Database:** DEV Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`) · **Banned:** `kpwdvvcschankgggitnj` · **Forbidden:** `ekspahbsbwdpraaqfqui`
- **Archived Prior Packages:** {archived_str}
- **Package Index:** [PROJECT_DOCUMENTATION_INDEX.md](./PROJECT_DOCUMENTATION_INDEX.md)

---

## 1. Executive Summary & Live Repository Metrics ({snapshot_date})

| Metric | Live Ground-Truth Value |
|---|---|
| **Registered Modules (`MODULE_STATUS_REGISTRY.csv`)** | `{len(reg_rows)}` across `{len(reg_by_domain)}` domain prefixes |
| **Service Directories (`services/*/*`)** | `{len(services)}` |
| **API Gateway Route Prefixes (`GatewayConfig.java`)** | `{len(gw_routes)}` |
| **Gateway Rate-Limiter Groups (`GatewayRateLimiter.java`)** | `{len(rate_limiters)}` |
| **SQL Migrations (`database/migrations/*.sql`)** | `{len(applied_migs)}` applied/baseline · `{len(drafted_migs)}` drafted/unapplied |
| **Verified `FORCE RLS` Tables in Applied SQL** | `{total_rls_tables}` across `{len(force_rls_by_schema)}` schemas |
| **Frontend Pages / BFF Routes** | `{len(page_routes)}` pages · `{len(api_routes)}` `/api` routes · `{len(allowlists)}` allowlists |
| **Pending/Partial/Held Stories (`PENDING_AND_BLOCKED_USER_STORIES.csv`)** | `{len(pend_rows)}` across `{len(pend_by_mod)}` modules |

### Active Wave Summary
{active_wave_summary}

---

## 2. Domain Status Matrix (Auto-Reconciled from `MODULE_STATUS_REGISTRY.csv`)

| Domain | Modules | Discovered Ports | Status Breakdown |
|---|---:|---|---|
{domain_summary_table}

### Pre-Registry / In-Flight Modules
{pre_registry_modules}

---

## 3. Next-Session Resume Block

{next_session_resume}

---

## 4. Package Navigation ({version_upper})
See [PROJECT_DOCUMENTATION_INDEX.md](./PROJECT_DOCUMENTATION_INDEX.md) for all 12 documents in `docs/project-handover/{version_slug}/`.
"""
    (out_dir / master_filename).write_text(master_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 3: PROJECT_BRANCH_RECONCILIATION.md
    # -----------------------------------------------------------------------
    branch_md = f"""# CampXSync Project Branch Reconciliation ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Active Branch:** `{active_branch}`
- **Current HEAD:** `{head_sha}`
- **Commit Window Inspected:** Since `{since_date}` (`{len(log_lines)}` commits)
- **Remote Sync Policy:** Local commits only; **NO push** without explicit owner authorization.

---

## 1. Local & Tracking Branches (`git branch -vv`)

```text
{branch_vv}
```

---

## 2. Commits Since `{since_date}` ({len(log_lines)} Commits)

```text
{log_since}
```

---

## 3. Working Tree (`git status --short` — {len(status_lines)} Entries)

```text
{status_short}
```
"""
    (out_dir / "PROJECT_BRANCH_RECONCILIATION.md").write_text(branch_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 4: PROJECT_CROSS_REPORT_DISCREPANCY_REGISTER.md
    # -----------------------------------------------------------------------
    discrepancy_md = f"""# CampXSync Cross-Report Discrepancy Register ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Baseline HEAD:** `{head_sha}` (`{active_branch}`)
- **Source of Human-Tracked Items:** `docs/project-handover/HANDOVER_NOTES.md` (`OPEN_DISCREPANCIES`)

---

## 1. Automated Reconciliation Status ({snapshot_date})
- All 12 documents in `docs/project-handover/{version_slug}/` were generated programmatically by `scripts/docs/generate_handover_pack.py` from live repository CSVs, `GatewayConfig.java`, `GatewayRateLimiter.java`, `database/migrations/`, `frontend/src/app/`, `frontend/src/middleware.ts`, and `git` metadata.
- Untracked SQL migrations in `database/migrations/` (`{len(drafted_migs)}` files) are automatically separated and tagged `DRAFTED - NOT APPLIED TO DEV`.

---

## 2. Open / Tracked Discrepancies & Carry-Overs

{open_discrepancies}
"""
    (out_dir / "PROJECT_CROSS_REPORT_DISCREPANCY_REGISTER.md").write_text(discrepancy_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 5: PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md
    # -----------------------------------------------------------------------
    drafted_rows_md = "\n".join(f"| `{n}` | {kb} KB | **{st}** |" for n, kb, st in drafted_migs) or "| _(None)_ | — | — |"
    applied_rows_md = "\n".join(f"| `{n}` | {kb} KB | {st} |" for n, kb, st in applied_migs) or "| _(None)_ | — | — |"
    snap_rows_md = "\n".join(f"- `database/migrations/{s}`" for s in snap_migs) or "- _(None)_"

    db_md = f"""# CampXSync Database & Migration Inventory ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Target DEV Database:** Supabase PostgreSQL `azulbaxszsqxymqmlwfe` (`CampXSync-Architecture-Dev`)
- **Total SQL Files in `database/migrations/`:** `{len(applied_migs) + len(drafted_migs)}` (`{len(applied_migs)}` applied/baseline + `{len(drafted_migs)}` untracked/drafted)
- **Snapshot JSONs:** `{len(snap_migs)}`

---

## 1. DRAFTED — NOT APPLIED TO DEV (Untracked SQL Files Detected via `git status`)

| Migration File | Size | DEV Execution Status |
|---|---:|---|
{drafted_rows_md}

---

## 2. Applied / Baseline Migrations (`database/migrations/*.sql`)

| Migration File | Size | Status |
|---|---:|---|
{applied_rows_md}

---

## 3. Schema & IAM Snapshot JSONs (`database/migrations/*.json`)

{snap_rows_md}
"""
    (out_dir / "PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md").write_text(db_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 6: PROJECT_DEMO_AND_OPERATIONAL_READINESS.md
    # -----------------------------------------------------------------------
    demo_md = f"""# CampXSync Demo & Operational Readiness ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Baseline HEAD:** `{head_sha}` (`{active_branch}`)
- **DEV Target:** `azulbaxszsqxymqmlwfe`

---

## 1. Active Wave Verification Highlights
{active_wave_summary}

---

## 2. Dynamically Discovered Evidence Artifacts (All Domains)

### Restart Proofs (`RESTART_PROOF.json` — {len(evidence['restart_proofs'])} files)
{chr(10).join(f"- `{p}`" for p in evidence['restart_proofs']) or "- _(None found)_"}

### Headed / UI Verification Results (`RESULTS.json` — {len(evidence['ui_results'])} files)
{chr(10).join(f"- `{p}`" for p in evidence['ui_results']) or "- _(None found)_"}

### Step-0 Read-Only Inventory Reports (`STEP0_INVENTORY_REPORT.md` — {len(evidence['step0_reports'])} files)
{chr(10).join(f"- `{p}`" for p in evidence['step0_reports']) or "- _(None found)_"}

### Stitch / Design Reference Packs (`DESIGN_REFERENCE.md` — {len(evidence['design_refs'])} files)
{chr(10).join(f"- `{p}`" for p in evidence['design_refs']) or "- _(None found)_"}

---

## 3. Operational Stack Guardrails
- Require >= 3 GB free host RAM before running `scripts/dev/start_stack.ps1`.
- Stop stack via `scripts/dev/stop_stack.ps1` (kills supervisor before ports).
- Use `scripts/dev/restart_service.ps1 <service-name>` for surgical single-service restarts.
"""
    (out_dir / "PROJECT_DEMO_AND_OPERATIONAL_READINESS.md").write_text(demo_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 7: PROJECT_DOCUMENTATION_INDEX.md
    # -----------------------------------------------------------------------
    us_rows_md = []
    for rel_csv in evidence["user_stories"]:
        cnt = len(read_csv_rows(repo / rel_csv))
        us_rows_md.append(f"| `{rel_csv}` | {cnt} |")

    doc_index_md = f"""# CampXSync Project Documentation Index ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Active Handover Package:** `docs/project-handover/{version_slug}/` (12 files)
- **Archived Handover Packs:** {archived_str}
- **Generator CLI:** `python scripts/docs/generate_handover_pack.py --version <vX.Y> --update-root`
- **Human Wave Notes:** `docs/project-handover/HANDOVER_NOTES.md`

---

## 1. Handover Pack {version_upper} Files (`docs/project-handover/{version_slug}/`)

| # | Document | Purpose |
|---:|---|---|
| 1 | [CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md](./CAMPXSYNC_COMPLETE_PROJECT_HANDOVER_AND_USER_MANUAL.md) | Operator manual, port map, stack commands, domain summary & resume steps |
| 2 | [{master_filename}](./{master_filename}) | Master {version_upper} handover snapshot, live metrics & resume block |
| 3 | [PROJECT_BRANCH_RECONCILIATION.md](./PROJECT_BRANCH_RECONCILIATION.md) | Live git branches, commits since `{since_date}`, and working tree |
| 4 | [PROJECT_CROSS_REPORT_DISCREPANCY_REGISTER.md](./PROJECT_CROSS_REPORT_DISCREPANCY_REGISTER.md) | Reconciliation posture & open discrepancies |
| 5 | [PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md](./PROJECT_DATABASE_AND_MIGRATION_INVENTORY.md) | Live `database/migrations/` inventory (applied vs. drafted/unapplied) |
| 6 | [PROJECT_DEMO_AND_OPERATIONAL_READINESS.md](./PROJECT_DEMO_AND_OPERATIONAL_READINESS.md) | Dynamically discovered restart proofs, Playwright results, Step-0 & Stitch references |
| 7 | [PROJECT_DOCUMENTATION_INDEX.md](./PROJECT_DOCUMENTATION_INDEX.md) | This index |
| 8 | [PROJECT_MODULE_IMPLEMENTATION_REGISTER.md](./PROJECT_MODULE_IMPLEMENTATION_REGISTER.md) | All {len(reg_rows)} rows reconciled from `docs/MODULE_STATUS_REGISTRY.csv` + pre-registry modules |
| 9 | [PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md](./PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md) | All {len(pend_rows)} rows from `PENDING_AND_BLOCKED_USER_STORIES.csv` grouped by domain + external dependencies |
| 10 | [PROJECT_SCREEN_AND_ROUTE_INVENTORY.md](./PROJECT_SCREEN_AND_ROUTE_INVENTORY.md) | Live `frontend/src/app/` pages ({len(page_routes)}), BFF routes ({len(api_routes)}), allowlists ({len(allowlists)}) |
| 11 | [PROJECT_SECURITY_AND_RBAC_AUDIT.md](./PROJECT_SECURITY_AND_RBAC_AUDIT.md) | Dynamically parsed `FORCE RLS` table inventory ({total_rls_tables} tables), Gateway limiters & RBAC posture |
| 12 | [PROJECT_SERVICE_AND_API_INVENTORY.md](./PROJECT_SERVICE_AND_API_INVENTORY.md) | Live `services/` ({len(services)} dirs), `GatewayConfig.java` ({len(gw_routes)} routes) & `GatewayRateLimiter.java` |

---

## 2. Reports in `docs/reports/` ({len(evidence['reports'])} Markdown Reports)
{chr(10).join(f"- `{p}`" for p in evidence['reports']) or "- _(None found)_"}

---

## 3. User Story CSV Backlogs (`docs/user-stories/` — {len(evidence['user_stories'])} Files)

| File | Story Rows |
|---|---:|
{chr(10).join(us_rows_md) or "| _(None found)_ | 0 |"}
"""
    (out_dir / "PROJECT_DOCUMENTATION_INDEX.md").write_text(doc_index_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 8: PROJECT_MODULE_IMPLEMENTATION_REGISTER.md
    # -----------------------------------------------------------------------
    status_summary_md = "\n".join(f"- **{k}:** `{v}`" for k, v in sorted(status_counts.items()))
    reg_table_rows = [
        f"| `{esc_md(r.get('code'))}` | {esc_md(r.get('plain-language name'))} | **{esc_md(r.get('status'))}** | {esc_md(r.get('last checked date'))} | {esc_md(r.get('what exists'))} | {esc_md(r.get('known gaps'))} |"
        for r in reg_rows
    ]

    mod_reg_md = f"""# CampXSync Module Implementation Register ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Authoritative Source:** `docs/MODULE_STATUS_REGISTRY.csv` (`{len(reg_rows)}` registered rows across `{len(reg_by_domain)}` domain prefixes)

### Status Breakdown
{status_summary_md}

### Domain Summary
| Domain | Modules | Discovered Ports | Status Breakdown |
|---|---:|---|---|
{domain_summary_table}

---

## 1. Pre-Registry / In-Flight Modules (from `HANDOVER_NOTES.md`)
{pre_registry_modules}

---

## 2. Complete Registered Module Table ({len(reg_rows)} Rows)

| Code | Module Name | Status | Last Checked | What Exists | Known Gaps / Carry-Overs |
|---|---|---|---|---|---|
{chr(10).join(reg_table_rows)}
"""
    (out_dir / "PROJECT_MODULE_IMPLEMENTATION_REGISTER.md").write_text(mod_reg_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 9: PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md
    # -----------------------------------------------------------------------
    pend_dom_summary = "\n".join(
        f"| `{dom}` | {len(rows)} | {len(set(r.get('Module', '') for r in rows))} |"
        for dom, rows in sorted(pend_by_domain.items())
    )
    pend_mod_summary = "\n".join(f"| `{mod}` | {cnt} |" for mod, cnt in sorted(pend_by_mod.items()))
    pend_cat_summary = "\n".join(
        f"| {esc_md(cat)} | {cnt} |" for cat, cnt in sorted(pend_by_cat.items(), key=lambda x: -x[1])
    )

    per_domain_sections = []
    for dom, rows in sorted(pend_by_domain.items()):
        t_rows = "\n".join(
            f"| `{esc_md(r.get('Module'))}` | `{esc_md(r.get('Story ID'))}` | {esc_md(r.get('Current Status'))} | {esc_md(r.get('Category'))} | {esc_md(r.get('Plain-Language Reason Not Completed'))} | {esc_md(r.get('What Unblocks It'))} |"
            for r in rows
        )
        per_domain_sections.append(
            f"### Domain `{dom}` ({len(rows)} Rows)\n\n"
            f"| Module | Story ID | Status | Category | Reason | What Unblocks It |\n"
            f"|---|---|---|---|---|---|\n"
            f"{t_rows}"
        )

    pending_md = f"""# CampXSync Pending Work & Dependency Register ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Authoritative Source:** `docs/reports/PENDING_AND_BLOCKED_USER_STORIES.csv` (**{len(pend_rows)} total rows** across {len(pend_by_domain)} domains / {len(pend_by_mod)} modules)

---

## 1. Next-Session Resume Checkpoint
{next_session_resume}

---

## 2. External Service Dependencies & Carry-Overs
{external_dependencies}

---

## 3. Pending / Partial / Held Summary Across All Domains

### By Domain
| Domain | Rows | Modules Affected |
|---|---:|---:|
{pend_dom_summary}

### By Module
| Module | Rows |
|---|---:|
{pend_mod_summary}

### By Category
| Category | Count |
|---|---:|
{pend_cat_summary}

---

## 4. Complete Per-Domain Pending / Partial / Held Breakdown ({len(pend_rows)} Rows)

{chr(10).join(per_domain_sections)}
"""
    (out_dir / "PROJECT_PENDING_WORK_AND_DEPENDENCY_REGISTER.md").write_text(pending_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 10: PROJECT_SCREEN_AND_ROUTE_INVENTORY.md
    # -----------------------------------------------------------------------
    page_group_summary = "\n".join(f"| `{grp}` | {len(routes)} |" for grp, routes in pages_by_group.items())
    api_group_summary = "\n".join(f"| `{grp}` | {len(routes)} |" for grp, routes in api_by_group.items())

    screen_md = f"""# CampXSync Screen, BFF Route & Middleware Inventory ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Live Frontend Scan (`frontend/src/app/`):** `{len(page_routes)}` Next.js `page.tsx` routes · `{len(api_routes)}` `/api/**/route.ts` BFF routes
- **Middleware (`frontend/src/middleware.ts`):** `{len(allowlists)}` fail-closed `CAMPX_*_ALLOWLIST` env guards

---

## 1. Pre-Registry Planned Workspaces (from `HANDOVER_NOTES.md`)
{pre_registry_modules}

---

## 2. Fail-Closed Middleware Allowlists (`frontend/src/middleware.ts`)
{chr(10).join(f"- `{a}`" for a in allowlists) or "- _(None found)_"}

---

## 3. Page Route Distribution by Prefix ({len(pages_by_group)} Groups)
| Route Prefix | Pages |
|---|---:|
{page_group_summary}

### All Live Next.js Pages ({len(page_routes)} Routes)
{chr(10).join(f"- `{p}`" for p in page_routes)}

---

## 4. BFF Route Distribution by Prefix ({len(api_by_group)} Groups)
| API Prefix | Routes |
|---|---:|
{api_group_summary}

### All Live Next.js BFF Routes ({len(api_routes)} Routes)
{chr(10).join(f"- `{a}`" for a in api_routes)}
"""
    (out_dir / "PROJECT_SCREEN_AND_ROUTE_INVENTORY.md").write_text(screen_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 11: PROJECT_SECURITY_AND_RBAC_AUDIT.md
    # -----------------------------------------------------------------------
    rls_schema_rows = []
    for schema, tables in force_rls_by_schema.items():
        rls_schema_rows.append(f"| `{schema}` | {len(tables)} | {', '.join(f'`{t}`' for t in tables)} |")
    rl_rows = "\n".join(f"| `{g['group']}` | `{g['constant']}` | {g['defaults']} |" for g in rate_limiters) or "| _(None)_ | — | — |"

    sec_md = f"""# CampXSync Security & RBAC Audit ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Authoritative RBAC Matrix:** `docs/architecture/Security/CampXSync_Enterprise_RBAC_Matrix_IADM_CADM_v3_0.md`
- **Database Isolation Posture:** **RLS enabled and FORCED (`FORCE ROW LEVEL SECURITY`) on `{total_rls_tables}` tables discovered across `{len(force_rls_by_schema)}` schemas in applied migrations; cross-tenant penetration suite not yet run.**

---

## 1. Active Wave Security & RBAC Highlights
{active_wave_summary}

---

## 2. Dynamically Parsed `FORCE ROW LEVEL SECURITY` Inventory ({total_rls_tables} Tables)

| Schema | `FORCE RLS` Count | Tables Discovered in Applied `database/migrations/*.sql` |
|---|---:|---|
{chr(10).join(rls_schema_rows) or "| _(None)_ | 0 | — |"}

---

## 3. API Gateway Rate-Limiter Groups (`GatewayRateLimiter.java` — {len(rate_limiters)} Groups)

| Rate-Limiter Group | Java Constant | Default Limit / Burst |
|---|---|---|
{rl_rows}

---

## 4. Fail-Closed Middleware Allowlists (`frontend/src/middleware.ts` — {len(allowlists)} Guards)
{chr(10).join(f"- `{a}`" for a in allowlists)}

---

## 5. Pre-Registry Security Notes & Open Discrepancies
{open_discrepancies}
"""
    (out_dir / "PROJECT_SECURITY_AND_RBAC_AUDIT.md").write_text(sec_md, encoding="utf-8")

    # -----------------------------------------------------------------------
    # FILE 12: PROJECT_SERVICE_AND_API_INVENTORY.md
    # -----------------------------------------------------------------------
    svc_table = "\n".join(
        f"| `{s['domain']}` | `{s['service']}` | `{s['rel_path']}` | {'YES' if s['pom'] else 'NO'} | {s['main_java']} | {s['test_java']} |"
        for s in services
    )
    gw_table = "\n".join(
        f"| `{prefix}` | `{target}` | `GatewayConfig.java:L{ln}` |"
        for prefix, target, ln in gw_routes
    )

    svc_md = f"""# CampXSync Service & API Gateway Inventory ({version_upper})

- **Inspection date:** `{snapshot_date}`
- **Live `services/` Scan:** `{len(services)}` service directories
- **Live `GatewayConfig.java` Scan:** `{len(gw_routes)}` distinct `/api/v1/*` route prefixes
- **Live `GatewayRateLimiter.java` Scan:** `{len(rate_limiters)}` rate-limiter groups

---

## 1. Pre-Registry / Reserved Services (from `HANDOVER_NOTES.md`)
{pre_registry_modules}

---

## 2. Live `services/` Directory Inventory ({len(services)} Directories)

| Domain Folder | Service Directory | Relative Path | `pom.xml` | Main `.java` | Test `.java` |
|---|---|---|---:|---:|---:|
{svc_table}

---

## 3. Live `GatewayConfig.java` Route Prefixes ({len(gw_routes)} Prefixes)

| Gateway Prefix | Target Port / Env | Source Line |
|---|---|---|
{gw_table}

---

## 4. Live `GatewayRateLimiter.java` Groups ({len(rate_limiters)} Groups)

| Rate-Limiter Group | Java Constant | Default Limit / Burst |
|---|---|---|
{rl_rows}
"""
    (out_dir / "PROJECT_SERVICE_AND_API_INVENTORY.md").write_text(svc_md, encoding="utf-8")

    print(f"Generated 12 handover files in {out_dir}" + (" + updated root manual." if args.update_root else "."))


if __name__ == "__main__":
    main()
