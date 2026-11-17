// Browser journey against the real stack (Angular dev server + Spring API + PostgreSQL).
import puppeteer from 'puppeteer-core';

const BASE = 'http://localhost:4200';
const OUT = process.argv[2] ?? '.';
const email = `e2e-${Date.now()}@test.tn`;
const log = (...a) => console.log('•', ...a);
const errors = [];

const browser = await puppeteer.launch({
  executablePath: 'C:/Program Files/Google/Chrome/Application/chrome.exe',
  headless: true,
});
const page = await browser.newPage();
await page.setViewport({ width: 1366, height: 900 });
page.on('console', (m) => m.type() === 'error' && errors.push(m.text()));
page.on('pageerror', (e) => errors.push(String(e)));
await page.evaluateOnNewDocument(() => {
  localStorage.setItem('dp.theme', 'light');
  localStorage.setItem('dp.locale', 'fr');
});
await page.emulateMediaFeatures([{ name: 'prefers-reduced-motion', value: 'reduce' }]);

const shot = async (name, full = true) => page.screenshot({ path: `${OUT}/${name}.png`, fullPage: full });
const clickText = async (text, sel = 'button, a') => {
  const handle = await page.waitForFunction(
    (t, s) => [...document.querySelectorAll(s)].find((el) => el.textContent.trim().includes(t) && !el.disabled),
    { timeout: 10000 }, text, sel,
  );
  await new Promise((r) => setTimeout(r, 350)); // let route view-transitions settle
  await handle.asElement().click();
};
const waitText = (text) =>
  page.waitForFunction((t) => document.body.textContent.includes(t), { timeout: 15000 }, text);

try {
  // 1. Landing
  await page.goto(BASE, { waitUntil: 'networkidle0' });
  await waitText('Willkommen');
  await shot('01-landing');
  log('landing ok');

  // 2. Register: validation first, then success
  await clickText('Commencer gratuitement');
  await page.waitForSelector('form');
  await clickText('Créer mon compte', 'button');
  await waitText('Ce champ est obligatoire.');
  await shot('02-register-errors', false);
  await page.type('input[autocomplete="given-name"]', 'Amira');
  await page.type('input[type="email"]', email);
  await page.type('input[autocomplete="new-password"]', 'Passwort123');
  await clickText('Créer mon compte', 'button');
  await page.waitForFunction(() => location.pathname === '/welcome', { timeout: 15000 });
  log('register ok →', email);

  // 3. Onboarding
  await waitText('Pourquoi apprends-tu');
  await shot('03-onboarding', false);
  await clickText('Ausbildung', '[role=radio]');
  await clickText('Continuer', 'button');
  await clickText('Régulier', '[role=radio]');
  await clickText('Continuer', 'button');
  await clickText('Je débute complètement', '[role=radio]');
  await clickText('Commencer mon parcours', 'button');
  await page.waitForFunction(() => location.pathname === '/app', { timeout: 15000 });
  await waitText('Commencer la leçon');
  await shot('04-dashboard-new');
  log('onboarding ok, dashboard shows first lesson');

  // 4. Lesson
  await clickText('Commencer la leçon');
  await waitText('Bonjour selon l');
  await shot('05-lesson-learn');
  log('lesson content ok');

  // 5. Practice: first exercise MC, correct answer is "Guten Morgen!"
  await clickText('Passer à la pratique', 'button');
  await waitText('Exercice 1 sur 2');
  await new Promise((r) => setTimeout(r, 400));
  const probe = await page.evaluate(() => {
    const opts = [...document.querySelectorAll('[role=radio]')];
    const target = opts.find((e) => e.textContent.includes('Guten Morgen!'));
    target.click();
    return { count: opts.length, disabled: target.disabled, labels: opts.map((o) => o.textContent.trim()) };
  });
  await new Promise((r) => setTimeout(r, 300));
  const state = await page.evaluate(() => [...document.querySelectorAll('[role=radio]')].map((e) => e.getAttribute('aria-checked')));
  log('probe', JSON.stringify(probe), 'aria-checked after click', JSON.stringify(state));
  await clickText('Vérifier', 'button');
  await waitText('Correct !');
  await shot('06-practice-feedback', false);
  log('practice feedback ok');

  // 6. Lesson check (4 questions)
  await clickText('Exercice suivant', 'button');
  await waitText('Exercice 2 sur 2');
  await page.evaluate(() => window.scrollTo(0, 0));
  await clickText('Contrôle', '.dp-step__btn');
  await clickText('Commencer le contrôle', 'button');
  await waitText('Question 1 sur 4');
  const answer = (q, label) =>
    page.evaluate((q, label) => {
      const card = document.querySelectorAll('dp-exercise-player')[q];
      [...card.querySelectorAll('[role=radio]')].find((o) => o.textContent.trim().endsWith(label)).click();
    }, q, label);
  await answer(0, 'Faux');
  await answer(1, 'Auf Wiedersehen!');
  await page.type('input.ex-blank', 'Tag');
  await answer(3, 'Hallo');
  await clickText('Envoyer mes réponses', 'button');
  await waitText('Contrôle réussi');
  await shot('07-check-result');
  log('check passed, lesson completed');

  // 7. Reload: session restored from the HttpOnly refresh cookie, progress persisted
  await page.goto(`${BASE}/app`, { waitUntil: 'networkidle0' });
  await waitText('1 / 5 leçons');
  await waitText('Première leçon terminée');
  await shot('08-dashboard-after');
  log('reload ok: session restored, progress persisted');

  // 8. Revision session
  await page.goto(`${BASE}/app/revision`, { waitUntil: 'networkidle0' });
  await clickText('Réviser 4 cartes', 'button');
  await clickText('Afficher la réponse', 'button');
  await shot('09-revision-card', false);
  await clickText('Bien', 'button');
  await waitText('Carte 2 sur 4');
  log('revision ok');

  // 9. Locked lesson is not reachable as content
  await page.goto(`${BASE}/app/lessons/40000000-0000-4000-8000-000000000003`, { waitUntil: 'networkidle0' });
  await waitText('Cette leçon est verrouillée');
  log('locked lesson ok');

  // 10. Mobile, Arabic, dark
  await page.evaluate(() => {
    localStorage.setItem('dp.theme', 'dark');
    localStorage.setItem('dp.locale', 'ar');
  });
  await page.evaluateOnNewDocument(() => {
    localStorage.setItem('dp.theme', 'dark');
    localStorage.setItem('dp.locale', 'ar');
  });
  await page.setViewport({ width: 390, height: 844 });
  await page.goto(`${BASE}/app`, { waitUntil: 'networkidle0' });
  await page.waitForFunction(() => document.documentElement.dir === 'rtl');
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  await shot('10-mobile-ar-dark');
  await page.goto(`${BASE}/app/lessons/40000000-0000-4000-8000-000000000002`, { waitUntil: 'networkidle0' });
  await shot('11-mobile-lesson-ar');
  log('mobile rtl ok, horizontal overflow px =', overflow);

  // 11. Logout → protected route redirects to login
  await page.goto(`${BASE}/app/profile`, { waitUntil: 'networkidle0' });
  await page.evaluate(() => [...document.querySelectorAll('button')].find((b) => b.className.includes('dp-btn--danger')).click());
  await page.waitForFunction(() => location.pathname === '/login', { timeout: 10000 });
  await page.goto(`${BASE}/app`, { waitUntil: 'networkidle0' });
  await page.waitForFunction(() => location.pathname === '/login');
  log('logout ok, guard redirects to /login');
} catch (e) {
  console.error('FAILED:', e.message);
  await shot('zz-failure');
  process.exitCode = 1;
} finally {
  console.log(errors.length ? 'console errors:\n  ' + errors.join('\n  ') : 'no console errors');
  await browser.close();
}
