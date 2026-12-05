import fs from "fs";
import path from "path";

const repoRoot = path.resolve(import.meta.dirname, "../..");
const storiesDir = path.join(repoRoot, "docs/user-stories");
const reportsDir = path.join(repoRoot, "docs/reports");
const outPath = path.join(reportsDir, "_acd_mongo_inventory.json");

const mongoCellRe =
  /MongoDB|Mongo\b|ObjectId|BSON|TTL index|time-to-live|aggregation pipeline|document store|MongoClient|mongoc|collection name|"collection"/i;

const storyFiles = [
  ["ACD-01", "ACD-01_Course_Management_User_Stories.csv"],
  ["ACD-02", "ACD-02_Curriculum_Management_User_Stories.csv"],
  ["ACD-03", "ACD-03_Subject_Management_User_Stories.csv"],
  ["ACD-04", "ACD-04_Batch_Management_User_Stories.csv"],
  ["ACD-05", "ACD-05_Timetable_Management_User_Stories.csv"],
  ["ACD-06", "ACD-06_Attendance_Management_User_Stories.csv"],
  ["ACD-07", "ACD-07_Authoritative_User_Stories.csv"],
  ["ACD-08", "ACD-08_learning_resources_user_stories_REFINED.csv"],
  ["ACD-09", "ACD-09_assessment_mapping_user_stories.csv"],
  ["ACD-10", "ACD-10_Reporting_Analytics_User_Stories.csv"],
];

const modules = [
  {
    id: "ACD-01",
    port: 8083,
    serviceDir: "services/academic-services/course-management-service",
    mainApplication: "com.campx.academic.course.CourseManagementApplication",
    acdModule: "ACD01",
  },
  {
    id: "ACD-02",
    port: 8084,
    serviceDir: "services/academic-services/curriculum-service",
    mainApplication: "com.campx.academic.curriculum.CurriculumManagementApplication",
    acdModule: "ACD02",
  },
  {
    id: "ACD-03",
    port: 8085,
    serviceDir: "services/academic-services/subject-management-service",
    mainApplication: "com.campx.academic.subject.SubjectManagementApplication",
    acdModule: "ACD03",
  },
  {
    id: "ACD-04",
    port: 8086,
    serviceDir: "services/academic-services/batch-management-service",
    mainApplication: "com.campx.academic.batch.BatchManagementApplication",
    acdModule: "ACD04",
  },
  {
    id: "ACD-05",
    port: 8087,
    serviceDir: "services/academic-services/timetable-management-service",
    mainApplication: "com.campx.academic.timetable.TimetableManagementApplication",
    acdModule: "ACD05",
  },
  {
    id: "ACD-06",
    port: 8088,
    serviceDir: "services/attendance-services/attendance-service",
    mainApplication: "com.campx.academic.attendance.AttendanceManagementApplication",
    acdModule: "ACD06",
  },
  {
    id: "ACD-07",
    port: 8089,
    serviceDir: "services/academic-services/academic-calendar-service",
    mainApplication: "com.campx.academic.calendar.AcademicCalendarApplication",
    acdModule: "ACD07",
  },
  {
    id: "ACD-08",
    port: 8090,
    serviceDir: "services/lms-services/learning-resource-service",
    mainApplication: "com.campx.academic.resource.LearningResourceApplication",
    acdModule: "ACD08",
  },
  {
    id: "ACD-09",
    port: 8091,
    serviceDir: "services/academic-services/assessment-mapping-service",
    mainApplication: "com.campx.academic.assessment.AssessmentMappingApplication",
    acdModule: "ACD09",
  },
  {
    id: "ACD-10",
    port: 8092,
    serviceDir: "services/analytics-services/analytics-service",
    mainApplication: "com.campx.academic.analytics.AnalyticsApplication",
    acdModule: "ACD10",
  },
];

function parseCsvLine(line) {
  const cells = [];
  let cur = "";
  let inQ = false;
  for (let i = 0; i < line.length; i++) {
    const c = line[i];
    if (inQ) {
      if (c === '"' && line[i + 1] === '"') {
        cur += '"';
        i++;
      } else if (c === '"') inQ = false;
      else cur += c;
    } else {
      if (c === '"') inQ = true;
      else if (c === ",") {
        cells.push(cur);
        cur = "";
      } else cur += c;
    }
  }
  cells.push(cur);
  return cells;
}

function parseCsv(text) {
  const lines = text.split(/\r?\n/).filter((l) => l.trim());
  if (!lines.length) return { header: [], rows: [] };
  const header = parseCsvLine(lines[0]);
  const rows = [];
  for (let i = 1; i < lines.length; i++) {
    const cells = parseCsvLine(lines[i]);
    const row = {};
    header.forEach((h, idx) => {
      row[h] = cells[idx] ?? "";
    });
    rows.push(row);
  }
  return { header, rows };
}

function storyIdFromRow(row) {
  const keys = ["Story_ID", "Story ID", "story_id", "Story Id"];
  for (const k of keys) {
    const hit = row[k];
    if (hit?.trim()) return hit.trim();
  }
  for (const [k, v] of Object.entries(row)) {
    if (/story.?id/i.test(k) && v?.trim()) return v.trim();
  }
  const summary = row["Summary"] || row["User_Story"] || row["Description"];
  if (summary?.trim()) return summary.trim();
  return "(no-id)";
}

function scanStoryCsvs() {
  const modules = {};
  for (const [mod, fname] of storyFiles) {
    const fp = path.join(storiesDir, fname);
    if (!fs.existsSync(fp)) {
      modules[mod] = { authoritativeFile: fname, error: "file not found", matchingRowCount: 0, storyIds: [] };
      continue;
    }
    const { rows } = parseCsv(fs.readFileSync(fp, "utf8"));
    const storyIds = [];
    for (const row of rows) {
      const joined = Object.values(row).join("\u0001");
      if (!mongoCellRe.test(joined)) continue;
      storyIds.push(storyIdFromRow(row));
    }
    modules[mod] = {
      authoritativeFile: fname,
      matchingRowCount: storyIds.length,
      storyIds,
    };
  }
  return modules;
}

function walkFiles(dir, acc = []) {
  if (!fs.existsSync(dir)) return acc;
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, ent.name);
    if (ent.isDirectory()) walkFiles(p, acc);
    else acc.push(p);
  }
  return acc;
}

function rel(p) {
  return path.relative(repoRoot, p).replace(/\\/g, "/");
}

function scanServiceRuntime(mod) {
  const absDir = path.join(repoRoot, mod.serviceDir);
  const files = walkFiles(absDir).filter((f) => /\.(java|sql|properties|md|js)$/i.test(f));

  let mainApplicationFile = null;
  const appSuffix = mod.mainApplication.split(".").pop() + ".java";
  for (const f of files) {
    if (f.endsWith(appSuffix)) {
      mainApplicationFile = rel(f);
      break;
    }
  }

  const mongoLeftoverClasses = [];
  const postgresRepositories = [];
  const postgresTests = [];
  let persistenceEvidence = [];

  const tableNames = new Set();

  for (const f of files) {
    const base = path.basename(f);
    const content = fs.readFileSync(f, "utf8");

    if (/\.java$/.test(f)) {
      if (/^(public\s+)?class\s+Mongo\w+/m.test(content) || /import\s+com\.mongodb\./.test(content)) {
        mongoLeftoverClasses.push(rel(f));
      }
      if (/public\s+class\s+Postgres\w+Repository\b/.test(content)) {
        postgresRepositories.push(base.replace(".java", ""));
      }
      if (/LivePostgres\w+/.test(base) || (/Postgres\w+/.test(base) && /Test\.java$/.test(f))) {
        postgresTests.push(base.replace(".java", ""));
      }
    }

    const tableMatches = content.match(/\b(?:acd|lms|core|stu|sys|audit)\.[a-z][a-z0-9_]+\b/g);
    if (tableMatches) {
      const rejectTable = new Set([
        "get",
        "put",
        "id",
        "or",
        "and",
        "not",
        "set",
        "map",
      ]);
      for (const t of tableMatches) {
        const leaf = t.split(".")[1];
        if (t.endsWith("_") || t.includes("*") || rejectTable.has(leaf) || leaf.length < 4) continue;
        tableNames.add(t);
      }
    }

    if (/campx\.persistence\.mode|CAMPX_PERSISTENCE_MODE|DatabaseConfig/.test(content)) {
      if (/Application\.java$/.test(f) || /DomainService\.java$/.test(f)) {
        persistenceEvidence.push(rel(f));
      }
    }
  }

  postgresRepositories.sort();
  postgresTests.sort();
  persistenceEvidence = [...new Set(persistenceEvidence)].sort();

  // collection_mapping.csv supplemental tables when service has no JDBC SQL
  const mappingPath = path.join(repoRoot, "database/migrations/Scripts_V3.0/collection_mapping.csv");
  if (fs.existsSync(mappingPath)) {
    const mapText = fs.readFileSync(mappingPath, "utf8");
    const mapLines = mapText.split(/\r?\n/).slice(1);
    for (const line of mapLines) {
      if (!line.trim()) continue;
      const cols = parseCsvLine(line);
      if (cols[1] !== mod.acdModule) continue;
      const target = cols[4];
      if (target && /^[a-z]+\.[a-z][a-z0-9_]*$/i.test(target)) {
        tableNames.add(target.toLowerCase());
      }
    }
  }

  // migrations under database/migrations mentioning module tables in service repo only
  const migDir = path.join(repoRoot, "database/migrations");
  if (fs.existsSync(migDir)) {
    for (const f of walkFiles(migDir).filter((x) => /\.sql$/i.test(x))) {
      const base = path.basename(f).toLowerCase();
      const modHint = mod.id.toLowerCase().replace("-", "");
      if (!base.includes(modHint) && !base.includes(mod.acdModule.toLowerCase())) continue;
      const content = fs.readFileSync(f, "utf8");
      const m = content.match(/\b(?:acd|lms)\.[a-z][a-z0-9_]*\b/g);
      if (m) m.forEach((t) => tableNames.add(t));
    }
  }

  let defaultPersistencePostgres = null;
  let persistenceNotes = [];

  const domFiles = files.filter((f) => f.endsWith("DomainService.java") || f.endsWith("Application.java"));
  const appFiles = files.filter((f) => /Application\.java$/.test(f));
  const appText = appFiles.map((f) => fs.readFileSync(f, "utf8")).join("\n");
  const domText = domFiles.map((f) => fs.readFileSync(f, "utf8")).join("\n");

  if (/Missing required persistence configuration.*campx\.persistence\.mode/.test(appText)) {
    defaultPersistencePostgres = "explicit_postgres_required";
    persistenceNotes.push("Application main() requires explicit campx.persistence.mode (or CAMPX_PERSISTENCE_MODE) at startup.");
  } else if (/new Postgres\w+Repository\(\)/.test(domText) && !/campx\.persistence\.mode/.test(domText)) {
    defaultPersistencePostgres = true;
    persistenceNotes.push("No-arg domain service constructor wires Postgres*Repository directly.");
  } else if (
    /ConcurrentHashMap|in-memory|InMemory\w+Repository/.test(domText) &&
    !/isPostgresMode|resolveDefault.*Repository|Postgres\w+Repository/.test(domText)
  ) {
    defaultPersistencePostgres = false;
    persistenceNotes.push("Domain service is in-memory only (no Postgres repository wiring).");
  } else if (/isPostgresMode|resolveDefault.*Repository|getPersistenceMode|resolveRepository/.test(domText)) {
    if (/return "inmemory"/.test(domText)) {
      defaultPersistencePostgres = false;
      persistenceNotes.push("campx.persistence.mode unset defaults to inmemory; postgres when mode=postgres.");
    } else {
      defaultPersistencePostgres = "mode_gated";
      persistenceNotes.push("Postgres repository selected only when campx.persistence.mode=postgres (or relational).");
    }
  } else if (domFiles.length === 0) {
    defaultPersistencePostgres = false;
    persistenceNotes.push("No DomainService persistence gate found in service tree.");
  }

  const mongoCommentFiles = files
    .filter((f) => f.endsWith(".java"))
    .filter((f) => /MongoDB|simulating MongoDB|Mongo collections/i.test(fs.readFileSync(f, "utf8")))
    .map(rel)
    .filter((f) => !mongoLeftoverClasses.includes(f));

  return {
    port: mod.port,
    serviceDir: mod.serviceDir,
    mainApplicationClass: mod.mainApplication,
    mainApplicationFile,
    defaultPersistencePostgres,
    persistenceNotes,
    persistenceEvidenceFiles: persistenceEvidence,
    mongoLeftoverJavaClasses: mongoLeftoverClasses,
    mongoWordingInJavaComments: mongoCommentFiles,
    postgresRepositoryClasses: postgresRepositories,
    postgresLiveOrIntegrationTests: postgresTests,
    verifiedSchemaTables: [...tableNames].sort(),
    noMongoDriverDependency: mongoLeftoverClasses.length === 0,
  };
}

function scanReconciliationPartials() {
  const fp = path.join(reportsDir, "ACD_RECONCILIATION.csv");
  const { rows } = parseCsv(fs.readFileSync(fp, "utf8"));
  const partials = rows.filter((r) => (r.Status || "").trim() === "Partial");
  const items = partials.map((r) => ({
    storyId: r["Story ID"],
    module: r.Module,
    storyName: r["Plain-language story name"],
    note: r["Note / carry-over"],
    collegePage: r["College page"],
    evidenceSnippet: (r.Evidence || "").slice(0, 200),
  }));

  const mongoPartials = items.filter(
    (i) => /mongo/i.test(i.note) || /mongo/i.test(i.evidenceSnippet),
  );
  const noPagePartials = items.filter((i) => /no module-owned/i.test(i.note));

  return {
    totalPartialRows: items.length,
    summary: {
      partialDueToMongoWording: mongoPartials.length,
      partialDueToNoCollegePage: noPagePartials.length,
      otherPartial: items.length - mongoPartials.length - noPagePartials.length,
    },
    partialRows: items,
  };
}

const storyModules = scanStoryCsvs();
const runtime = {};
for (const mod of modules) {
  runtime[mod.id] = scanServiceRuntime(mod);
}

const inventory = {
  generatedAt: new Date().toISOString(),
  branch: "feature/java-backend-integration",
  purpose: "ACD-01..ACD-10 MongoDB→PostgreSQL wording fix inventory (documents + runtime evidence)",
  storyCsvMongoMatches: storyModules,
  runtime,
  reconciliationPartials: scanReconciliationPartials(),
};

fs.mkdirSync(reportsDir, { recursive: true });
fs.writeFileSync(outPath, JSON.stringify(inventory, null, 2) + "\n");
console.log("Wrote", outPath);