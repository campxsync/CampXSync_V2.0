import { createRequire } from 'module';
import fs from 'fs';
import path from 'path';

const require = createRequire(path.join(process.cwd(), 'frontend', 'package.json'));
const { chromium } = require('playwright');

const targets = [
  { url: 'http://localhost:3000/login', out: 'docs/design/evidence/shared-shell-public/after_login.png', testid: null },
  {
    url: 'http://localhost:3000/api/auth/test-session?role=student&returnTo=/student',
    out: 'docs/design/evidence/student/after_student_home.png',
    testid: 'student-dashboard',
  },
  {
    url: 'http://localhost:3000/api/auth/test-session?role=faculty&returnTo=/faculty',
    out: 'docs/design/evidence/faculty/after_faculty_home.png',
    testid: null,
  },
  {
    url: 'http://localhost:3000/api/auth/test-session?role=college_admin&returnTo=/college',
    out: 'docs/design/evidence/college-admin/after_college_home.png',
    testid: null,
  },
];

const browser = await chromium.launch({ headless: true });
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } });

for (const t of targets) {
  fs.mkdirSync(path.dirname(t.out), { recursive: true });
  try {
    await page.goto(t.url, { waitUntil: 'domcontentloaded', timeout: 90000 });
    await page.waitForTimeout(2500);
    if (t.testid) {
      await page.waitForSelector(`[data-testid="${t.testid}"]`, { timeout: 30000 }).catch(() => null);
    }
    await page.screenshot({ path: t.out });
    const count = t.testid ? await page.locator(`[data-testid="${t.testid}"]`).count() : -1;
    console.log(`OK ${t.out} url=${page.url()} testidCount=${count}`);
  } catch (e) {
    console.log(`FAIL ${t.out}: ${e.message}`);
  }
}

await browser.close();
