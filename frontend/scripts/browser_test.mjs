import puppeteer from 'puppeteer';
import path from 'path';

const ARTIFACT_DIR = '/Users/mohi/.gemini/antigravity/brain/e9197b9a-a6b4-4a3d-b0ee-44954433e7eb';
const CHROME_PATH = '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';

async function delay(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function setupRebacState() {
  console.log('Setting up clean ReBAC demo state...');
  const docsRes = await fetch('http://localhost:8080/api/documents', { headers: { 'X-User-Id': 'admin' } });
  const docs = await docsRes.json();
  const q3 = docs.find(d => d.name === 'q3-financials.txt');
  const roadmap = docs.find(d => d.name === 'engineering-roadmap.txt');

  if (q3 && roadmap) {
    // 1. Reset group:finance to have Alice, but NOT Bob
    await fetch('http://localhost:8080/api/groups/finance/members', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-User-Id': 'admin' },
      body: JSON.stringify({ subject: 'user:alice' })
    });
    await fetch('http://localhost:8080/api/groups/finance/members?subject=user:bob', {
      method: 'DELETE',
      headers: { 'X-User-Id': 'admin' }
    });

    // 2. Grant group:finance#member VIEWER on Q3, remove direct alice grant
    await fetch(`http://localhost:8080/api/documents/${q3.id}/permissions`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-User-Id': 'admin' },
      body: JSON.stringify({ subject: 'group:finance#member', permission: 'VIEWER' })
    });
    await fetch(`http://localhost:8080/api/documents/${q3.id}/permissions/alice`, {
      method: 'DELETE',
      headers: { 'X-User-Id': 'admin' }
    });

    // 3. Reset project:apollo to have Bob, grant to roadmap
    await fetch('http://localhost:8080/api/projects/apollo/members', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-User-Id': 'admin' },
      body: JSON.stringify({ subject: 'user:bob' })
    });
    await fetch(`http://localhost:8080/api/documents/${roadmap.id}/permissions`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-User-Id': 'admin' },
      body: JSON.stringify({ subject: 'project:apollo#member', permission: 'EDITOR' })
    });
    await fetch(`http://localhost:8080/api/documents/${roadmap.id}/permissions/bob`, {
      method: 'DELETE',
      headers: { 'X-User-Id': 'admin' }
    });
  }
}

async function run() {
  await setupRebacState();

  console.log('Launching browser with Chrome...');
  const browser = await puppeteer.launch({
    executablePath: CHROME_PATH,
    headless: true,
    args: ['--no-sandbox', '--disable-setuid-sandbox', '--window-size=1440,1000']
  });

  const page = await browser.newPage();
  await page.setViewport({ width: 1440, height: 1000, deviceScaleFactor: 2 });

  // 1. Landing Page
  console.log('1. Navigating to landing page...');
  await page.goto('http://localhost:3000', { waitUntil: 'networkidle0' });
  await delay(1000);
  await page.screenshot({ path: path.join(ARTIFACT_DIR, '01_landing_page.png'), fullPage: false });
  console.log('Saved 01_landing_page.png');

  // 2. Admin Dashboard (Logged in as Admin)
  console.log('2. Navigating to Admin Dashboard as Admin...');
  await page.evaluate(() => localStorage.setItem('securerag.userId', 'admin'));
  await page.goto('http://localhost:3000/admin', { waitUntil: 'networkidle0' });
  await delay(1500);

  // Click "Load Members" on Group finance
  const loadBtn = await page.$('button[type="submit"]');
  const allBtns = await page.$$('button');
  for (const b of allBtns) {
    const text = await page.evaluate(el => el.textContent, b);
    if (text && text.includes('Load Members')) {
      await b.click();
      await delay(1000);
      break;
    }
  }

  await page.screenshot({ path: path.join(ARTIFACT_DIR, '02_admin_dashboard.png'), fullPage: true });
  console.log('Saved 02_admin_dashboard.png');

  // 3. Chat Page - Alice Query (Authorized via group:finance#member)
  console.log('3. Navigating to Chat as Alice (Authorized via group:finance)...');
  await page.evaluate(() => localStorage.setItem('securerag.userId', 'alice'));
  await page.goto('http://localhost:3000/chat', { waitUntil: 'networkidle0' });
  await delay(1000);

  const aliceInput = await page.$('input[placeholder*="Ask a question"], textarea, input[type="text"]');
  if (aliceInput) {
    await aliceInput.click();
    await aliceInput.type("What were the company's Q3 results?");
    await delay(300);
    const submitBtn = await page.$('button[type="submit"]');
    if (submitBtn) await submitBtn.click();
  }
  await delay(3500);

  // Expand authorization trace
  const traceBtns = await page.$$('button');
  for (const b of traceBtns) {
    const text = await page.evaluate(el => el.textContent, b);
    if (text && text.includes('authorization trace')) {
      await b.click();
      await delay(500);
      break;
    }
  }

  await page.screenshot({ path: path.join(ARTIFACT_DIR, '03_alice_query_authorized.png'), fullPage: true });
  console.log('Saved 03_alice_query_authorized.png');

  // 4. Chat Page - Bob Query (Blocked for Q3 Financials)
  console.log('4. Navigating to Chat as Bob (Blocked for Q3 Financials)...');
  await page.evaluate(() => localStorage.setItem('securerag.userId', 'bob'));
  await page.goto('http://localhost:3000/chat', { waitUntil: 'networkidle0' });
  await delay(1000);

  const bobInput = await page.$('input[placeholder*="Ask a question"], textarea, input[type="text"]');
  if (bobInput) {
    await bobInput.click();
    await bobInput.type("What were the company's Q3 results?");
    await delay(300);
    const submitBtn = await page.$('button[type="submit"]');
    if (submitBtn) await submitBtn.click();
  }
  await delay(3500);

  const bobTraceBtns = await page.$$('button');
  for (const b of bobTraceBtns) {
    const text = await page.evaluate(el => el.textContent, b);
    if (text && text.includes('authorization trace')) {
      await b.click();
      await delay(500);
      break;
    }
  }

  await page.screenshot({ path: path.join(ARTIFACT_DIR, '04_bob_query_blocked.png'), fullPage: true });
  console.log('Saved 04_bob_query_blocked.png');

  // 5. Dynamic Revocation - Remove Alice from group:finance
  console.log('5. Revoking Alice from group:finance and verifying instant denial...');
  await fetch('http://localhost:8080/api/groups/finance/members?subject=user:alice', {
    method: 'DELETE',
    headers: { 'X-User-Id': 'admin' }
  });

  await page.evaluate(() => localStorage.setItem('securerag.userId', 'alice'));
  await page.goto('http://localhost:3000/chat', { waitUntil: 'networkidle0' });
  await delay(1000);

  const aliceRevokedInput = await page.$('input[placeholder*="Ask a question"], textarea, input[type="text"]');
  if (aliceRevokedInput) {
    await aliceRevokedInput.click();
    await aliceRevokedInput.type("What were the company's Q3 results?");
    await delay(300);
    const submitBtn = await page.$('button[type="submit"]');
    if (submitBtn) await submitBtn.click();
  }
  await delay(3500);

  const aliceRevTraceBtns = await page.$$('button');
  for (const b of aliceRevTraceBtns) {
    const text = await page.evaluate(el => el.textContent, b);
    if (text && text.includes('authorization trace')) {
      await b.click();
      await delay(500);
      break;
    }
  }

  await page.screenshot({ path: path.join(ARTIFACT_DIR, '05_alice_revoked_instant_denial.png'), fullPage: true });
  console.log('Saved 05_alice_revoked_instant_denial.png');

  // 6. Dynamic Grant - Add Bob to group:finance and verify instant access
  console.log('6. Adding Bob to group:finance and verifying instant access...');
  await fetch('http://localhost:8080/api/groups/finance/members', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-User-Id': 'admin' },
    body: JSON.stringify({ subject: 'user:bob' })
  });

  await page.evaluate(() => localStorage.setItem('securerag.userId', 'bob'));
  await page.goto('http://localhost:3000/chat', { waitUntil: 'networkidle0' });
  await delay(1000);

  const bobGrantedInput = await page.$('input[placeholder*="Ask a question"], textarea, input[type="text"]');
  if (bobGrantedInput) {
    await bobGrantedInput.click();
    await bobGrantedInput.type("What were the company's Q3 results?");
    await delay(300);
    const submitBtn = await page.$('button[type="submit"]');
    if (submitBtn) await submitBtn.click();
  }
  await delay(3500);

  const bobGrantedTraceBtns = await page.$$('button');
  for (const b of bobGrantedTraceBtns) {
    const text = await page.evaluate(el => el.textContent, b);
    if (text && text.includes('authorization trace')) {
      await b.click();
      await delay(500);
      break;
    }
  }

  await page.screenshot({ path: path.join(ARTIFACT_DIR, '06_bob_granted_via_finance_group.png'), fullPage: true });
  console.log('Saved 06_bob_granted_via_finance_group.png');

  await browser.close();
  console.log('All browser tests and screenshots completed successfully!');
}

run().catch(err => {
  console.error('Error running browser test:', err);
  process.exit(1);
});
