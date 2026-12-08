/**
 * One-shot headed walkthrough of merged redesign (no video, no screenshots, no report).
 * Usage: node scripts/demo/merge_redesign_walkthrough_headed.mjs
 */
import fs from 'fs';
import path from 'path';
import { fileURLToPath } from 'url';
import { createRequire } from 'module';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const require = createRequire(path.join(ROOT, 'frontend/package.json'));
const { chromium } = require('playwright');
const BASE = process.env.CAMPX_UI_BASE || 'http://127.0.0.1:3000';
const DWELL_MS = 3000;

function loadEnv(rel) {
  const p = path.join(ROOT, rel);
  if (!fs.existsSync(p)) return;
  for (const line of fs.readFileSync(p, 'utf8').split(/\r?\n/)) {
    const m = line.match(/^([A-Z0-9_]+)=(.*)$/);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^['"]|['"]$/g, '');
  }
}
loadEnv('.env.audit');
loadEnv('frontend/.env.local');

const ACCOUNTS = {
  platform: {
    email: process.env.PLATFORM_ADMIN_EMAIL || 'platformadmin.campx@gmail.com',
    password: process.env.PLATFORM_ADMIN_PW || '',
  },
  college: {
    email: process.env.COLLEGE_ADMIN_EMAIL || 'campxsync@gmail.com',
    password: process.env.COLLEGE_ADMIN_PW || '',
  },
  faculty: {
    email: process.env.FACULTY_EMAIL || 'faculty.campx@gmail.com',
    password: process.env.FACULTY_PW || '',
  },
  student: {
    email: process.env.STUDENT1_EMAIL || 'student1.campx@gmail.com',
    password: process.env.STUDENT1_PW || '',
  },
};

const shown = [];
const skipped = [];

async function dwell(page, label) {
  shown.push(label);
  console.log(`SHOW | ${label} | ${page.url()}`);
  await page.waitForTimeout(DWELL_MS);
}

async function safeGoto(page, url) {
  try {
    await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 60000 });
  } catch (e) {
    const msg = String(e.message || e);
    if (!/ERR_ABORTED|interrupted/i.test(msg)) throw e;
  }
  await page.waitForTimeout(600);
}

async function loginUi(page, email, password) {
  if (!password) throw new Error(`Missing password for ${email}`);
  await page.context().clearCookies();
  await safeGoto(page, `${BASE}/login`);
  await page.fill('#institutional-email, input[type="email"]', email);
  await page.fill('#password, input[type="password"]', password);
  await Promise.all([
    page.waitForNavigation({ waitUntil: 'domcontentloaded', timeout: 60000 }).catch(() => {}),
    page.click('button[type="submit"]'),
  ]);
  await page.waitForTimeout(2000);
  if (page.url().includes('/login')) {
    throw new Error(`Still on login after submit (${email})`);
  }
}

async function signOut(page) {
  try {
    const logout = page.getByTestId('student-secure-logout');
    if (await logout.count()) {
      await logout.click({ timeout: 5000 }).catch(async () => {
        await page.locator('header button').filter({ hasText: /@|CampX|Admin|Faculty|Student|Dr\./ }).first().click().catch(() => {});
        await page.waitForTimeout(400);
        await logout.click({ timeout: 5000 });
      });
    } else {
      await page.locator('header button').first().click().catch(() => {});
      await page.waitForTimeout(400);
      await page.getByRole('button', { name: /Sign Out/i }).click({ timeout: 5000 });
    }
    await page.waitForTimeout(1500);
  } catch {
    await safeGoto(page, `${BASE}/login`);
  }
  await page.context().clearCookies();
}

async function showOrSkip(page, label, url) {
  try {
    await safeGoto(page, url);
    if (page.url().includes('/access-denied') || page.url().includes('/login')) {
      skipped.push(`${label}: landed ${page.url()}`);
      console.log(`SKIP | ${label}: landed ${page.url()}`);
      return false;
    }
    await dwell(page, label);
    return true;
  } catch (e) {
    skipped.push(`${label}: ${e.message || e}`);
    console.log(`SKIP | ${label}: ${e.message || e}`);
    return false;
  }
}

const browser = await chromium.launch({
  headless: false,
  slowMo: 80,
  args: ['--start-maximized'],
});
const context = await browser.newContext({ viewport: null });
const page = await context.newPage();

try {
  await showOrSkip(page, 'Landing /', `${BASE}/`);

  try {
    await loginUi(page, ACCOUNTS.platform.email, ACCOUNTS.platform.password);
    await showOrSkip(page, 'Platform home', `${BASE}/platform`);
    await showOrSkip(page, 'Platform Analytics', `${BASE}/platform/analytics`);
    await showOrSkip(page, 'Institute onboarding wizard', `${BASE}/platform/institutes/new`);
    await signOut(page);
    await dwell(page, 'Login after platform sign-out');
  } catch (e) {
    skipped.push(`Platform Admin sign-in: ${e.message || e}`);
    console.log(`SKIP | Platform Admin: ${e.message || e}`);
  }

  try {
    await loginUi(page, ACCOUNTS.college.email, ACCOUNTS.college.password);
    await showOrSkip(page, 'College Admin dashboard', `${BASE}/college`);
    await showOrSkip(page, 'College security (no finding details)', `${BASE}/college/security`);
    await signOut(page);
  } catch (e) {
    skipped.push(`College Admin sign-in: ${e.message || e}`);
    console.log(`SKIP | College Admin: ${e.message || e}`);
  }

  try {
    await loginUi(page, ACCOUNTS.faculty.email, ACCOUNTS.faculty.password);
    await showOrSkip(page, 'Faculty dashboard', `${BASE}/faculty`);
    await signOut(page);
  } catch (e) {
    skipped.push(`Faculty sign-in: ${e.message || e}`);
    console.log(`SKIP | Faculty: ${e.message || e}`);
  }

  try {
    await loginUi(page, ACCOUNTS.student.email, ACCOUNTS.student.password);
    await showOrSkip(page, 'Student dashboard', `${BASE}/student`);
    await showOrSkip(page, 'Student documents', `${BASE}/student/documents`);
    await signOut(page);
  } catch (e) {
    skipped.push(`Student sign-in: ${e.message || e}`);
    console.log(`SKIP | Student: ${e.message || e}`);
  }
} finally {
  await browser.close();
}

console.log('---');
console.log(`SHOWN: ${shown.join(' | ')}`);
if (skipped.length) console.log(`SKIPPED: ${skipped.join(' | ')}`);
else console.log('SKIPPED: none');
