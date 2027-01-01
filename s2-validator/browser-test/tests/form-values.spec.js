// 폼 값 수집("브라우저가 실제로 보내는 값")과 오류를 보일 수 없는 요소의 표시를 실제 브라우저에서 확인한다.
// 폼은 page.evaluate 안에서 만들고, 제출은 실제로 보내지 않고 막힘 여부와 FormData 만 기록한다
const { test, expect } = require('@playwright/test');

const open = async (page) => {
  await page.goto('/');
  await page.waitForFunction(() => window.__demoReady === true);
  await page.evaluate(() => {
    window.rule = (name, type, value, conditions) => ({
      name, rules: [{ type, value, message: `${name}:${type}` }], ...(conditions ? { conditions: [conditions] } : {})
    });
    // 폼을 만들어 붙인다. rules 를 data-s2-rules 로 달면 제출 때 자동 검증된다
    window.mount = (html, rules) => {
      const box = document.createElement('div');
      box.innerHTML = html;
      const form = box.querySelector('form');
      if (rules) form.dataset.s2Rules = JSON.stringify(rules);
      document.body.prepend(box);
      // 막히지 않은 제출은 demo.js 가 취소하고 data-submitted 에 센다
      Object.defineProperty(window, 'sent', { configurable: true, get: () => Number(form.dataset.submitted || 0) });
      return form;
    };
  });
};

// 브라우저가 값으로 읽지 못한 글자는 빈 값으로 전송된다. 네이티브 검증은 이때 제출을 막는다
test.describe('text the browser cannot read as a value', () => {
  // mount 는 폼을 맨 앞에 넣는다(시험용 페이지에도 같은 이름의 입력칸이 있다)
  const control = (page, name) => page.locator('form').first().locator(`input[name="${name}"]`);
  const typeInvalid = async (page, name) => {
    const input = control(page, name);
    const isDate = (await input.getAttribute('type')) === 'date';
    await input.focus();
    // 날짜 칸은 연·월·일의 순서가 실행하는 컴퓨터의 지역 설정을 따르므로, 어느 순서든 덜 채운 날짜가 되는 한 글자만 친다
    await page.keyboard.type(isDate ? '1' : '1-2');
    expect(await input.evaluate((el) => [el.value, el.validity.badInput])).toEqual(['', true]);
  };

  test('blocks the submit with the message of the format rule, or of the browser', async ({ page }) => {
    await open(page);
    await page.evaluate(() => {
      window.form = window.mount(`<form>
        <input type="date" name="birth"><input type="date" name="from"><input type="number" name="qty"><input type="number" name="free">
        <button id="send">send</button></form>`, [
        { name: 'birth', rules: [{ type: 'REQUIRED', message: 'birth:REQUIRED' }, { type: 'DATE', message: 'birth:DATE' }] },
        window.rule('from', 'REQUIRED'), window.rule('qty', 'MIN_VALUE', 1)
      ]);
    });
    for (const name of ['birth', 'from', 'qty', 'free']) await typeInvalid(page, name);
    await page.click('#send');
    expect(await page.evaluate(() => window.sent)).toBe(0);
    const shown = await page.evaluate(() => ['birth', 'from', 'qty', 'free'].map((name) => window.form[name].validationMessage));
    expect(shown[0]).toBe('birth:DATE');
    // 형식 규칙이 없으면 "필수 입력"·"1 이상" 이 아니라 브라우저의 문구
    expect(shown[1]).toMatch(/valid value/i);
    expect(shown[2]).toMatch(/number/i);
    expect(shown[3]).toMatch(/number/i);

    // 고치면 제출된다
    await control(page, 'birth').fill('2026-02-28');
    await control(page, 'from').fill('2026-02-28');
    await control(page, 'qty').fill('2');
    await control(page, 'free').fill('');
    await page.click('#send');
    expect(await page.evaluate(() => window.sent)).toBe(1);
  });

  test('a hidden input whose rules do not apply does not hold the form', async ({ page }) => {
    await open(page);
    await page.evaluate(() => {
      window.form = window.mount(`<form>
        <input name="kind" value="A"><div id="section"><input type="date" name="until"></div><button id="send">send</button></form>`, [
        window.rule('until', 'DATE', null, [{ field: 'kind', op: 'EQ', value: 'B' }])
      ]);
    });
    await typeInvalid(page, 'until');
    await page.click('#send');
    expect(await page.evaluate(() => window.sent)).toBe(0);
    await page.evaluate(() => {
      document.getElementById('section').style.display = 'none';
    });
    await page.click('#send');
    expect(await page.evaluate(() => window.sent)).toBe(1);
  });

  test('live validation reports it on blur, and data given by the application replaces it', async ({ page }) => {
    await open(page);
    await page.evaluate(() => {
      window.form = window.mount('<form data-s2-live="blur"><input type="date" name="birth"><input name="next"></form>', [window.rule('birth', 'DATE')]);
    });
    await typeInvalid(page, 'birth');
    await control(page, 'next').focus();
    expect(await page.evaluate(() => window.form.birth.validationMessage)).toBe('birth:DATE');
    expect(await page.evaluate(() => window.S2Validator.validate(window.form, undefined, { birth: '2026-02-28' }))).toEqual({});
  });
});

test.describe('collected values are the submitted values', () => {
  test('controls that are not submitted are skipped, like fields that are not on the page', async ({ page }) => {
    await open(page);
    const errors = await page.evaluate(() => {
      const form = window.mount(`<form>
        <input name="off" disabled><fieldset disabled><input name="inFieldset"><input name="kind" value="B"></fieldset>
        <input name="bizNo"><input name="on"></form>`);
      return window.S2Validator.validate(form, [
        window.rule('off', 'REQUIRED'), window.rule('inFieldset', 'REQUIRED'), window.rule('on', 'REQUIRED'),
        window.rule('bizNo', 'REQUIRED', null, [{ field: 'kind', op: 'EQ', value: 'B' }])
      ]);
    });
    expect(Object.keys(errors)).toEqual(['on']);
  });

  test('same-name inputs and multiple files are lists; an empty first input does not hide the others', async ({ page }) => {
    await open(page);
    const errors = await page.evaluate(() => {
      const form = window.mount(`<form>
        <input type="hidden" name="ids" value="1"><input type="hidden" name="ids" value="2">
        <input name="tags" value=""><input name="tags" value="b">
        <input type="file" name="files" multiple>
        <select name="guide"><option value="none" selected disabled>choose</option><option>a</option></select>
        <input type="hidden" name="agree" value="N"><input type="checkbox" name="agree" value="Y"></form>`);
      const files = new DataTransfer();
      ['a.txt', 'b.txt'].forEach((name) => files.items.add(new File(['x'], name)));
      form.files.files = files.files;
      return window.S2Validator.validate(form, [
        window.rule('ids', 'MIN_SIZE', 2), window.rule('ids', 'MAX_SIZE', 1), window.rule('tags', 'REQUIRED'),
        window.rule('files', 'MIN_SIZE', 2), window.rule('files', 'MAX_SIZE', 1), window.rule('agree', 'REQUIRED'), window.rule('guide', 'REQUIRED')
      ]);
    });
    expect(errors).toEqual({ ids: ['ids:MAX_SIZE'], files: ['files:MAX_SIZE'], guide: ['guide:REQUIRED'] });
  });

  test('a single file input is judged by the file name, without the fake path of its value', async ({ page }) => {
    await open(page);
    const errors = await page.evaluate(() => {
      const form = window.mount('<form><input type="file" name="photo"><input type="file" name="none"></form>');
      const files = new DataTransfer();
      files.items.add(new File(['x'], 'a.png'));
      form.photo.files = files.files;
      return window.S2Validator.validate(form, [
        window.rule('photo', 'REQUIRED'), window.rule('photo', 'MAX_LENGTH', 5), window.rule('photo', 'MIN_LENGTH', 6), window.rule('none', 'REQUIRED')
      ]);
    });
    expect(errors).toEqual({ photo: ['photo:MIN_LENGTH'], none: ['none:REQUIRED'] });
  });

  test('controls linked with the form attribute belong to that form only', async ({ page }) => {
    await open(page);
    const result = await page.evaluate(() => {
      // 이름이 id 인 입력칸이 있으면 form.id 는 폼의 id 가 아니라 그 입력칸이다
      const form = window.mount(`<form id="linked"><input type="hidden" name="id" value="7"><input name="pw" value="a"><input name="other" form="elsewhere"></form>
        <form id="elsewhere"></form><input id="outside" name="pw2" value="b" form="linked"><input type="hidden" name="code" form="linked">`);
      const errors = window.S2Validator.validate(form, [
        window.rule('pw2', 'EQUALS_FIELD', 'pw'), window.rule('code', 'REQUIRED'), window.rule('other', 'REQUIRED')
      ]);
      const anchor = document.querySelector('.__s2_dummy_anchor__');
      const shown = { outside: document.getElementById('outside').validationMessage, anchorInForm: anchor.form === form };
      window.S2Validator.validate(form, []);
      return { errors: Object.keys(errors), ...shown, anchorsLeft: document.querySelectorAll('.__s2_dummy_anchor__').length };
    });
    expect(result).toEqual({ errors: ['pw2', 'code'], outside: 'pw2:EQUALS_FIELD', anchorInForm: true, anchorsLeft: 0 });
  });

  test('only the clicked submit button has a value', async ({ page }) => {
    await open(page);
    const sent = await page.evaluate(() => {
      const form = window.mount(`<form><input name="title">
        <button id="draft" name="act" value="draft">d</button><button id="publish" name="act" value="publish">p</button></form>`,
      [window.rule('title', 'REQUIRED', null, [{ field: 'act', op: 'EQ', value: 'publish' }])]);
      form.querySelector('#publish').click();
      const afterPublish = window.sent;
      form.querySelector('#draft').click();
      return [afterPublish, window.sent];
    });
    expect(sent).toEqual([0, 1]);
  });
});

test.describe('every blocked submit shows a message', () => {
  for (const [name, html] of [
    ['readonly', '<input name="x" readonly>'],
    ['visibility:hidden', '<div style="visibility:hidden"><input name="x"></div>'],
    ['closed details', '<details><summary>s</summary><input name="x"></details>'],
    ['nested closed details', '<details><summary>s</summary><details open><summary>t</summary><input name="x"></details></details>']
  ]) {
    test(`${name}: an anchor that can be focused carries the message`, async ({ page }) => {
      await open(page);
      const result = await page.evaluate((body) => {
        const form = window.mount(`<form>${body}<button>ok</button></form>`, [window.rule('x', 'REQUIRED')]);
        form.querySelector('button').click();
        const el = document.activeElement;
        return { sent: window.sent, anchor: el.className, message: el.validationMessage, visible: getComputedStyle(el).visibility };
      }, html);
      expect(result).toEqual({ sent: 0, anchor: '__s2_dummy_anchor__', message: 'x:REQUIRED', visible: 'visible' });
    });
  }

  test('a form without novalidate is validated again on the next click', async ({ page }) => {
    await open(page);
    const result = await page.evaluate(() => {
      const form = window.mount('<form><input name="a"><input name="b"><button>ok</button></form>');
      let calls = 0;
      form.addEventListener('submit', (e) => {
        calls++;
        if (Object.keys(window.S2Validator.validate(form, [window.rule('a', 'REQUIRED'), window.rule('b', 'REQUIRED')])).length) e.preventDefault();
      });
      form.querySelector('button').click();
      form.a.value = '1'; // 스크립트로 바꾸면 input 이벤트가 없다
      form.b.value = '1';
      form.querySelector('button').click();
      return { calls, sent: window.sent, noValidate: form.noValidate };
    });
    expect(result).toEqual({ calls: 2, sent: 1, noValidate: false });
  });
});

test.describe('rows and renderer', () => {
  test('reindex after reordering rows keeps the selected radios', async ({ page }) => {
    await open(page);
    const checked = await page.evaluate(() => {
      const row = (i, v) => `<p><input type="radio" name="r[${i}].k" value="${v}1" checked><input type="radio" name="r[${i}].k" value="${v}2"></p>`;
      const form = window.mount(`<form>${row(0, 'a')}${row(1, 'b')}${row(2, 'c')}</form>`);
      form.prepend(form.lastElementChild);
      window.S2Validator.reindex(form, 'r');
      return Array.from(new FormData(form));
    });
    expect(checked).toEqual([['r[0].k', 'c1'], ['r[1].k', 'a1'], ['r[2].k', 'b1']]);
  });

  test('classRenderer takes several classes and restores aria-invalid', async ({ page }) => {
    await open(page);
    const result = await page.evaluate(() => {
      const form = window.mount('<form><input name="a"><input name="b" aria-invalid="false"><input name="c" aria-invalid="true" value="1"></form>');
      window.S2Validator.setRenderer(window.S2Validator.classRenderer({ invalidClass: 'red ring' }));
      const state = () => ['a', 'b', 'c'].map((n) => `${form[n].className}/${form[n].getAttribute('aria-invalid')}`);
      window.S2Validator.validate(form, [window.rule('a', 'REQUIRED'), window.rule('b', 'REQUIRED')]);
      const shown = state();
      window.S2Validator.validate(form, []);
      const cleared = state();
      window.S2Validator.setRenderer(null);
      return { shown, cleared };
    });
    expect(result).toEqual({ shown: ['red ring/true', 'red ring/true', '/true'], cleared: ['/null', '/false', '/true'] });
  });

  test('a form with many errors is shown without scanning the form per error', async ({ page }) => {
    await open(page);
    const scans = await page.evaluate(() => {
      const cells = Array.from({ length: 200 }, (_, i) => `<input name="r[${i}].a"><span data-s2-error-for="r[${i}].a"></span>`).join('');
      const form = window.mount(`<form>${cells}</form>`);
      window.S2Validator.setRenderer(window.S2Validator.classRenderer());
      let count = 0;
      const original = form.querySelectorAll.bind(form);
      form.querySelectorAll = (selector) => (count++, original(selector));
      window.S2Validator.validate(form, [window.rule('r[].a', 'REQUIRED')]);
      window.S2Validator.setRenderer(null);
      return { count, messages: original('span:not(:empty)').length };
    });
    expect(scans.messages).toBe(200);
    expect(scans.count).toBeLessThan(20);
  });
});
