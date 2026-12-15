// Runs assets/adblock.js against stand-in YouTube and Spotify pages in Chromium (not the real sites).
const { chromium } = require('playwright');
const fs = require('fs');
const script = fs.readFileSync('assets/adblock.js', 'utf8');
(async () => {
  const b = await chromium.launch();
  const page = await b.newPage();
  await page.route('**/*', r => r.fulfill({ contentType: 'text/html', body:
    '<div class="html5-video-player ad-showing"><video></video><button class="ytp-ad-skip-button" onclick="window.skipped=1">Skip</button></div>' +
    '<ad-slot-renderer>AD</ad-slot-renderer><div data-testadtype="ad-type-ad">x</div><audio></audio>' }));
  const check = (c, m) => { if (!c) throw new Error('FAIL: ' + m); console.log('ok:', m); };
  await page.goto('https://m.youtube.com/watch');
  await page.evaluate(script); await page.evaluate(script);
  await page.waitForTimeout(700);
  const r = await page.evaluate(async () => ({
    parsed: Object.keys(JSON.parse('{"adPlacements":[1],"playerAds":[1],"videoDetails":1}')),
    nested: Object.keys(JSON.parse('{"playerResponse":{"adSlots":[1],"a":1}}').playerResponse),
    fetched: Object.keys(await new Response('{"adPlacements":[1],"ok":1}').json()),
    muted: document.querySelector('video').muted, skipped: window.skipped,
    hidden: getComputedStyle(document.querySelector('ad-slot-renderer')).display }));
  check(r.parsed.join() === 'videoDetails' && r.nested.join() === 'a', 'ad data removed from JSON.parse');
  check(r.fetched.join() === 'ok', 'ad data removed from fetch response');
  check(r.muted && r.skipped === 1 && r.hidden === 'none', 'playing ad muted, skip pressed, banner hidden');
  await page.evaluate(() => document.querySelector('.html5-video-player').classList.remove('ad-showing'));
  await page.waitForTimeout(500);
  check(await page.evaluate(() => !document.querySelector('video').muted), 'sound restored after ad');
  await page.goto('https://open.spotify.com/');
  await page.evaluate(script); await page.waitForTimeout(700);
  check(await page.evaluate(() => document.querySelector('audio').muted), 'spotify ad muted');
  await page.evaluate(() => document.querySelector('[data-testadtype]').remove()); await page.waitForTimeout(700);
  check(await page.evaluate(() => !document.querySelector('audio').muted), 'spotify sound restored');
  await b.close();
})().catch(e => { console.error(e.message); process.exit(1); });
