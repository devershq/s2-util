// 오류 대리 요소({필드}_error)의 종류별 표시와 행 다시 매기기를 실제 브라우저에서 확인한다
const { test, expect } = require('@playwright/test');

const open = async (page) => {
  await page.goto('/');
  await page.waitForFunction(() => window.__demoReady === true);
  await page.evaluate(() => {
    window.required = (name) => ({ name, rules: [{ type: 'REQUIRED', message: `${name} 필수` }] });
    window.mount = (html) => {
      const box = document.createElement('div');
      box.innerHTML = html;
      document.body.prepend(box);
      return box.querySelector('form');
    };
  });
};

test('text of a field without an input is cleared by the next validation', async ({ page }) => {
  await open(page);
  const texts = await page.evaluate(() => {
    const form = window.mount('<form><input name="title" value="t"><span name="files_error"></span></form>');
    const span = form.querySelector('span');
    window.S2Validator.validate(form, [window.required('files')], { files: [] });
    const shown = span.textContent;
    window.S2Validator.validate(form, [window.required('files')], { files: ['a.txt'] });
    return [shown, span.textContent];
  });
  expect(texts).toEqual(['files 필수', '']);
});

test('label and output proxies show the text', async ({ page }) => {
  await open(page);
  const texts = await page.evaluate(() => ['label', 'output'].map((tag) => {
    const form = window.mount(`<form><input type="hidden" name="x"><${tag} name="x_error"></${tag}></form>`);
    window.S2Validator.validate(form, [window.required('x')]);
    return form.querySelector(tag).textContent;
  }));
  expect(texts).toEqual(['x 필수', 'x 필수']);
});

for (const [name, html] of [
  ['read-only proxy', '<input name="x"><input name="x_error" readonly>'],
  ['hidden proxy', '<input type="hidden" name="x"><input type="hidden" name="x_error">'],
  ['hidden proxy without a field', '<input type="hidden" name="x_error">']
]) {
  test(`${name}: something focusable carries the message`, async ({ page }) => {
    await open(page);
    const message = await page.evaluate((inner) => {
      const form = window.mount(`<form>${inner}</form>`);
      window.S2Validator.validate(form, [window.required('x')], { x: '' });
      const el = document.activeElement;
      return el.form === form ? el.validationMessage : null;
    }, html);
    expect(message).toBe('x 필수');
  });
}

test('a form whose validator has no client rules is submitted', async ({ page }) => {
  await open(page);
  const blocked = await page.evaluate(() => {
    const form = window.mount('<form><input name="a" value="x"><button>go</button></form>');
    form.dataset.s2Rules = '{"schemaVersion":1,"fields":[]}';
    let prevented = null;
    window.addEventListener('submit', (e) => { prevented = e.target === form && Object.keys(window.S2Validator.validate(form)).length > 0; }, { once: true });
    form.requestSubmit();
    return prevented;
  });
  expect(blocked).toBe(false);
});

test('reindex renames the Spring markers and drops the error state of the deleted row', async ({ page }) => {
  await open(page);
  const result = await page.evaluate(() => {
    const row = (i) => `<div><input name="items[${i}].name" value="${i ? 'ok' : ''}"><input type="checkbox" name="items[${i}].agree">` +
      `<input type="hidden" name="_items[${i}].agree" value="on"></div>`;
    const form = window.mount(`<form>${row(0)}${row(1)}</form>`);
    window.S2Validator.validate(form, [window.required('items[].name')]);
    form.querySelector('div').remove();
    window.S2Validator.reindex(form, 'items');
    return { names: Array.from(form.elements, (el) => el.name), invalid: Array.from(form.__s2_live_invalid__) };
  });
  expect(result).toEqual({ names: ['items[0].name', 'items[0].agree', '_items[0].agree'], invalid: [] });
});
