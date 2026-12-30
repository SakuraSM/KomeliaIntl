import assert from 'node:assert/strict';
import {createRequire} from 'node:module';
import {test} from 'node:test';

const {chromium} = createRequire(import.meta.url)('playwright');

test('embedded Komga reader mounts and requests the initial book', async () => {
  const browser = await chromium.launch({executablePath: process.env.CHROME_BIN});
  try {
    const page = await browser.newPage();
    const errors = [];
    page.on('pageerror', error => errors.push(error.message));
    page.on('console', message => {
      if (message.type() === 'error') errors.push(message.text());
    });
    await page.addInitScript(() => {
      const pending = () => new Promise(() => {});
      window.waitForReaderExit = pending;
      window.waitForReaderCommand = pending;
      window.getSettings = pending;
      window.isFullscreenAvailable = pending;
      window.bookId = () => {
        window.requestedBook = true;
        return pending();
      };
    });
    const reader = new URL('../../../komelia-ui/src/commonMain/composeResources/files/komga.html', import.meta.url);
    await page.goto(reader.href);
    assert.deepEqual(errors, []);
    await page.waitForFunction(() => window.requestedBook, null, {timeout: 5000});
    assert.deepEqual(errors, []);
  } finally {
    await browser.close();
  }
});
