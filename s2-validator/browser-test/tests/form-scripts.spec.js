// 화면의 다른 스크립트와 함께 쓰는 폼을 실제 브라우저에서 확인한다: 애플리케이션이 건 오류, reset, 처리기 안의 validate(),
// 이름이 폼의 속성과 겹치는 칸, 깨진 규칙, 다른 칸에 기대는 오류, 목록의 개수
const { test, expect } = require('@playwright/test');

const rule = (type, value, message = type) => ({ type, value, message });
const field = (name, ...rules) => ({ name, rules });
const when = (fieldRule, ...conditions) => ({ ...fieldRule, conditions: [conditions] });
const formTag = (rules, attributes = '') => `<form ${attributes} data-s2-rules='${JSON.stringify(rules)}'>`;
const CLASS_RENDERER = 'S2Validator.setRenderer(S2Validator.classRenderer());';

/** setup 은 검증기를 불러온 뒤 화면이 실행하는 스크립트(form 은 첫 폼) */
const open = async (page, body, setup = '') => {
  await page.route('**/server-page', (route) =>
    route.fulfill({
      contentType: 'text/html; charset=utf-8',
      body: `<!doctype html><html lang="ko"><body>${body}<script type="module">
        import { S2Validator } from '/s2-util/js/s2.validator.js';
        window.S2Validator = S2Validator;
        window.bubbles = [];
        document.addEventListener('invalid', (e) => window.bubbles.push(e.target.validationMessage), true);
        window.submitted = 0;
        document.addEventListener('submit', (e) => {
          if (e.defaultPrevented) return;
          e.preventDefault();
          window.submitted++;
        });
        const form = document.querySelector('form');
        ${setup}
        window.__ready = true;
      </script></body></html>`
    })
  );
  await page.goto('/server-page');
  await page.waitForFunction(() => window.__ready === true);
};
const send = (page) => page.locator('button').first().click();
const submitted = (page) => page.evaluate(() => window.submitted);
const bubbles = (page) => page.evaluate(() => window.bubbles.splice(0));
const message = (page, selector) => page.locator(selector).evaluate((el) => el.validationMessage);

test.describe('an error the application set with setCustomValidity', () => {
  const taken = `<input name="id" value="a"><input name="memo"><button>go</button></form><p data-s2-error-for="id"></p>`;

  test('holds the form until the application clears it or the user edits the field', async ({ page }) => {
    await open(page, formTag([field('id', rule('REQUIRED'))]) + taken, `form.id.setCustomValidity('이미 쓰는 이름');`);
    await send(page);
    expect(await submitted(page)).toBe(0);
    expect(await bubbles(page)).toEqual(['이미 쓰는 이름']);
    // 다른 칸을 고쳐도 남는다
    await page.locator('[name="memo"]').fill('x');
    await send(page);
    expect(await submitted(page)).toBe(0);
    expect(await message(page, '[name="id"]')).toBe('이미 쓰는 이름');

    await page.locator('[name="id"]').fill('b');
    await send(page);
    expect(await submitted(page)).toBe(1);

    await page.evaluate(() => document.querySelector('[name="id"]').setCustomValidity('다시 씀'));
    await send(page);
    expect(await submitted(page)).toBe(1);
    await page.evaluate(() => document.querySelector('[name="id"]').setCustomValidity(''));
    await send(page);
    expect(await submitted(page)).toBe(2);
  });

  test('an edit before the first submit clears it too', async ({ page }) => {
    await open(page, formTag([field('id', rule('REQUIRED'))]) + taken, `form.id.setCustomValidity('이미 쓰는 이름');`);
    await page.locator('[name="id"]').pressSequentially('b');
    await send(page);
    expect(await submitted(page)).toBe(1);
  });

  test('one set by the handler of the same edit stays', async ({ page }) => {
    await open(page, formTag([field('id', rule('REQUIRED'))]) + taken, `
      form.id.addEventListener('input', () => form.id.setCustomValidity(form.id.value === 'taken' ? '이미 쓰는 이름' : ''));`);
    await page.locator('[name="id"]').fill('');
    await send(page); // 여기서 검증기의 처리기가 붙는다
    expect(await bubbles(page)).toEqual(['REQUIRED']);
    await page.locator('[name="id"]').fill('taken');
    await send(page);
    expect(await submitted(page)).toBe(0);
    expect(await bubbles(page)).toEqual(['이미 쓰는 이름']);
    await page.locator('[name="id"]').fill('free');
    await send(page);
    expect(await submitted(page)).toBe(1);
  });

  test('a field without a name (a password confirmation that is not submitted) holds the form as well', async ({ page }) => {
    for (const setup of ['', CLASS_RENDERER]) {
      await open(page, `${formTag([field('pw', rule('REQUIRED'))])}<input name="pw" value="a"><input id="confirm" value="b"><button>go</button></form>`,
        `${setup} form.querySelector('#confirm').setCustomValidity('비밀번호가 다름');`);
      await send(page);
      expect(await submitted(page)).toBe(0);
      expect(await bubbles(page)).toEqual(['비밀번호가 다름']);
      await page.locator('#confirm').fill('a');
      await send(page);
      expect(await submitted(page)).toBe(1);
    }
  });

  test('the renderer shows it, and live validation keeps it', async ({ page }) => {
    await open(page, formTag([field('id', rule('REQUIRED'))], 'data-s2-live="blur"') + taken.replace('</form>', '').replace('</p>', '</p></form>'),
      `${CLASS_RENDERER} form.id.setCustomValidity('이미 쓰는 이름');`);
    await send(page);
    await expect(page.locator('p')).toHaveText('이미 쓰는 이름');
    await page.locator('[name="id"]').focus();
    await page.locator('[name="memo"]').focus();
    await expect(page.locator('p')).toHaveText('이미 쓰는 이름');
    await page.locator('[name="id"]').fill('b');
    await expect(page.locator('p')).toHaveText('');
  });

  test('readonly and disabled fields are ignored, like native validation does', async ({ page }) => {
    await open(page, `${formTag([field('a', rule('REQUIRED'))])}<input name="a" value="1"><input name="b" readonly><input name="c" disabled><button>go</button></form>`,
      `form.b.setCustomValidity('b'); form.c.setCustomValidity('c');`);
    await send(page);
    expect(await submitted(page)).toBe(1);
  });

  test("the validator's own message is not taken for one", async ({ page }) => {
    // 줄바꿈이 있는 문구와, 오류가 뜬 뒤 readonly 가 풀린 칸
    await open(page, `${formTag([field('a', rule('REQUIRED', null, '첫 줄\\n둘째 줄')), field('b', rule('REQUIRED'))], 'data-s2-live="blur"')}
      <input name="a"><input name="b" readonly><button>go</button></form>`);
    await page.locator('[name="b"]').focus();
    await page.locator('[name="a"]').focus();
    await send(page);
    expect(await submitted(page)).toBe(0);
    await page.evaluate(() => {
      const form = document.querySelector('form');
      form.b.readOnly = false;
      form.a.value = '1'; // 이벤트 없이 채운다
      form.b.value = '1';
    });
    await send(page);
    expect(await submitted(page)).toBe(1);
  });
});

test.describe('reset', () => {
  const html = `${formTag([field('a', rule('REQUIRED'))])}<input name="a"><p data-s2-error-for="a"></p><button>go</button></form>`;

  test('a handler that sends the data itself and resets the form does not leave an error', async ({ page }) => {
    for (const setup of ['', CLASS_RENDERER]) {
      await open(page, html, `${setup}
        form.addEventListener('submit', (e) => { e.preventDefault(); window.sentValue = form.a.value; form.reset(); });`);
      await page.locator('[name="a"]').fill('1');
      await send(page);
      expect(await page.evaluate(() => window.sentValue)).toBe('1');
      expect(await message(page, '[name="a"]')).toBe('');
      await expect(page.locator('p')).toHaveText('');
      expect(await bubbles(page)).toEqual([]);
    }
  });

  test('a reset before a submit that is not cancelled does not skip validation', async ({ page }) => {
    await open(page, html, `form.addEventListener('submit', () => form.reset());`);
    await page.locator('[name="a"]').fill('1');
    await send(page);
    expect(await submitted(page)).toBe(0);
  });

  test('clears the errors of the last validation', async ({ page }) => {
    for (const setup of ['', CLASS_RENDERER]) {
      await open(page, html, setup);
      await send(page);
      expect(setup ? await page.locator('p').textContent() : await message(page, '[name="a"]')).toBe('REQUIRED');
      await page.evaluate(() => document.querySelector('form').reset());
      expect(await message(page, '[name="a"]')).toBe('');
      await expect(page.locator('p')).toHaveText('');
      await expect(page.locator('[name="a"]')).not.toHaveClass(/is-invalid/);
    }
  });

  test('keeps an error the server rendered: the initial value is the one that caused it', async ({ page }) => {
    await open(page, html.replace('></p>', '>서버 오류</p>'), CLASS_RENDERER);
    await page.evaluate(() => document.querySelector('form').reset());
    await expect(page.locator('p')).toHaveText('서버 오류');
  });
});

test.describe('an error that depends on another field', () => {
  const password = [field('pw', rule('REQUIRED')), field('confirm', rule('REQUIRED'), rule('EQUALS_FIELD', 'pw'))];

  for (const [name, setup] of [['native UI', ''], ['classRenderer', CLASS_RENDERER]]) {
    test(`${name}: goes away when the other field is corrected, and a new one is not shown`, async ({ page }) => {
      await open(page, `${formTag(password)}<input name="pw" value="abc"><input name="confirm" value="abcd"><p data-s2-error-for="confirm"></p><button>go</button></form>`, setup);
      const shown = () => (setup ? page.locator('p').textContent() : message(page, '[name="confirm"]'));
      await send(page);
      expect(await shown()).toBe('EQUALS_FIELD');
      await page.locator('[name="pw"]').press('End');
      await page.locator('[name="pw"]').press('d');
      expect(await shown()).toBe('');
      // 다시 어긋나도 확인 칸을 들르거나 제출하기 전에는 띄우지 않는다
      await page.locator('[name="pw"]').press('e');
      expect(await shown()).toBe('');
      await send(page);
      expect(await shown()).toBe('EQUALS_FIELD');
    });
  }

  test('conditions, dates in a row, and live validation before the first submit', async ({ page }) => {
    const rules = [
      when(field('reason', rule('REQUIRED')), { field: 'kind', value: 'etc' }),
      field('rows[].end', rule('DATE_AFTER', 'start')),
      ...password
    ];
    await open(page, `${formTag(rules, 'data-s2-live="blur"')}
      <select name="kind"><option>etc</option><option>none</option></select><input name="reason">
      <input name="rows[0].start" value="2026-02-01"><input name="rows[0].end" value="2026-01-01">
      <input name="pw" value="abc"><input name="confirm" value="ab"><button>go</button></form>`);
    await page.locator('[name="confirm"]').focus();
    await page.locator('[name="pw"]').focus();
    expect(await message(page, '[name="confirm"]')).toBe('EQUALS_FIELD');
    await page.locator('[name="pw"]').press('End');
    await page.locator('[name="pw"]').press('Backspace');
    expect(await message(page, '[name="confirm"]')).toBe('');

    await send(page);
    expect(await message(page, '[name="reason"]')).toBe('REQUIRED');
    expect(await message(page, '[name="rows[0].end"]')).toBe('DATE_AFTER');
    await page.locator('[name="kind"]').selectOption('none');
    expect(await message(page, '[name="reason"]')).toBe('');
    expect(await message(page, '[name="rows[0].end"]')).toBe('DATE_AFTER');
    await page.locator('[name="rows[0].start"]').fill('2026-01-01');
    expect(await message(page, '[name="rows[0].end"]')).toBe('');
  });
});

test.describe('live validation and the mouse', () => {
  const html = `<style>p { margin: 0 } p:not(:empty) { height: 200px }</style>
    ${formTag([field('a', rule('REQUIRED'))], 'data-s2-live="blur"')}<input name="a"><p data-s2-error-for="a"></p><button>go</button></form>`;
  const press = async (page, selector) => {
    const box = await page.locator(selector).boundingBox();
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
    await page.mouse.down();
  };

  test('a message that appears does not move the button away from the click', async ({ page }) => {
    await open(page, html, `${CLASS_RENDERER}
      window.clicks = 0; form.querySelector('button').type = 'button'; form.querySelector('button').onclick = () => window.clicks++;`);
    await page.locator('[name="a"]').focus();
    await press(page, 'button');
    await expect(page.locator('p')).toHaveText('');
    await page.mouse.up();
    await expect(page.locator('p')).toHaveText('REQUIRED');
    expect(await page.evaluate(() => window.clicks)).toBe(1);
    // 키보드로 떠날 때는 바로 나온다
    await page.locator('[name="a"]').fill('1');
    await page.locator('[name="a"]').fill('');
    await page.locator('[name="a"]').press('Tab');
    expect(await page.locator('p').textContent()).toBe('REQUIRED');
  });

  test('the message appears even if the release is never seen', async ({ page }) => {
    await open(page, html, `${CLASS_RENDERER} document.addEventListener('mouseup', (e) => e.stopImmediatePropagation(), true);
      window.addEventListener('mouseup', (e) => e.stopImmediatePropagation(), true);`);
    await page.locator('[name="a"]').focus();
    await press(page, 'button');
    await expect(page.locator('p')).toHaveText('');
    await expect(page.locator('p')).toHaveText('REQUIRED', { timeout: 3000 });
  });

  for (const [name, setup] of [
    ['a reset button', `form.querySelector('button').type = 'reset';`],
    ['a submit handler that empties the form', `form.addEventListener('submit', (e) => { e.preventDefault(); form.reset(); });`]
  ]) {
    test(`${name}: no error on the field the user just left`, async ({ page }) => {
      await open(page, html, `${CLASS_RENDERER} ${setup}`);
      await page.locator('[name="a"]').click();
      await page.keyboard.type('x');
      await page.locator('button').click();
      await page.waitForTimeout(100); // 미룬 검사는 버튼을 뗀 뒤에 한다
      await expect(page.locator('[name="a"]')).toHaveValue('');
      await expect(page.locator('p')).toHaveText('');
    });
  }

  test('a button that deletes a row: the field the user left is judged, not the row that took its number', async ({ page }) => {
    const row = (i, value) => `<div><input name="items[${i}].name" value="${value}"><p data-s2-error-for="items[${i}].name"></p><button type="button">del</button></div>`;
    await open(page, `${formTag([field('items[].name', rule('MIN_LENGTH', 2), rule('REQUIRED'))], 'data-s2-live="blur"')}${row(0, 'aa')}${row(1, '')}${row(2, '')}</form>`, `${CLASS_RENDERER}
      form.addEventListener('click', (e) => {
        if (e.target.type !== 'button') return;
        e.target.parentElement.remove();
        S2Validator.reindex(form, 'items');
      });`);
    await page.locator('[name="items[1].name"]').click();
    await page.keyboard.type('b');
    await page.locator('button').first().click();
    await expect(page.locator('[data-s2-error-for="items[0].name"]')).toHaveText('MIN_LENGTH');
    await expect(page.locator('[data-s2-error-for="items[1].name"]')).toHaveText('');
  });
});

test.describe('validate() called by a submit handler', () => {
  const RECORDER = `window.shows = []; S2Validator.setRenderer({ show: (f, errors) => window.shows.push(Object.keys(errors).join()) });`;

  test('the same errors are shown once', async ({ page }) => {
    await open(page, `${formTag([field('a', rule('REQUIRED'))])}<input name="a"><button>go</button></form>`, `${RECORDER}
      form.addEventListener('submit', (e) => { if (Object.keys(S2Validator.validate(form)).length > 0) e.preventDefault(); });`);
    await send(page);
    expect(await page.evaluate(() => window.shows)).toEqual(['a']);
    await send(page);
    expect(await page.evaluate(() => window.shows)).toEqual(['a', 'a']);
    await page.locator('[name="a"]').fill('1');
    await send(page);
    expect(await submitted(page)).toBe(1);
  });

  test('the values of the page are judged as they are when the form is sent', async ({ page }) => {
    await open(page, `${formTag([field('a', rule('REQUIRED')), when(field('b', rule('REQUIRED')), { field: 'mode', value: 'final' })])}
      <input name="a" value="1"><input name="b"><button name="mode" value="final">go</button></form>`, `${RECORDER}
      form.addEventListener('submit', () => { S2Validator.validate(form); form.a.value = ''; });`);
    await send(page);
    expect(await submitted(page)).toBe(0);
    expect(await page.evaluate(() => window.shows)).toEqual(['a,b']); // 처리기가 비운 a 와, 누른 버튼에 걸린 b
  });

  test('the data it passed is used again, unless it was for other rules', async ({ page }) => {
    const html = `${formTag([field('files', rule('REQUIRED'))])}<input type="hidden" name="files"><button>go</button></form>`;
    await open(page, html, `form.addEventListener('submit', () => S2Validator.validate(form, undefined, { files: ['a.png'] }));`);
    await send(page);
    expect(await submitted(page)).toBe(1);

    const other = JSON.stringify([field('x', rule('REQUIRED'))]);
    await open(page, html, `form.addEventListener('submit', () => S2Validator.validate(form, '${other}', { files: ['a.png'] }));`);
    await send(page);
    expect(await submitted(page)).toBe(0);
  });
});

test.describe('live validation after validate() was given additional data', () => {
  const leave = async (page, name) => {
    await page.locator(`[name="${name}"]`).focus();
    await page.locator(`[name="${name}"]`).press('Tab');
  };

  test('uses the data too: a right value gets no error and a wrong one keeps its error', async ({ page }) => {
    const rules = [
      field('same', rule('EQUALS_FIELD', 'pw')),
      when(field('reason', rule('REQUIRED')), { field: 'kind', value: 'etc' }),
      when(field('caption', rule('REQUIRED')), { field: 'files', op: 'NOT_EMPTY', value: null })
    ];
    await open(page, `${formTag(rules, 'data-s2-live="blur"')}<input name="same" value="abc"><input name="reason"><input name="caption"><button>go</button></form>`, `
      window.extra = { pw: 'abc', kind: 'etc', files: [] };
      form.addEventListener('submit', () => S2Validator.validate(form, undefined, window.extra));`);
    await send(page);
    expect(await submitted(page)).toBe(0);
    for (const name of ['same', 'reason', 'caption']) await leave(page, name);
    expect(await message(page, '[name="same"]')).toBe('');
    expect(await message(page, '[name="reason"]')).toBe('REQUIRED');
    expect(await message(page, '[name="caption"]')).toBe('');
    // 넘긴 객체를 그대로 보므로 그 뒤에 더한 파일도 안다
    await page.evaluate(() => window.extra.files.push('a.png'));
    await leave(page, 'caption');
    expect(await message(page, '[name="caption"]')).toBe('REQUIRED');

    // reset 하면 새로 쓰는 것이라 지난 데이터를 쓰지 않는다
    await page.evaluate(() => document.querySelector('form').reset());
    await leave(page, 'reason');
    expect(await message(page, '[name="reason"]')).toBe('');
  });

  for (const live of ['', 'data-s2-live="blur"']) {
    test(`a field the user edits afterwards is read from the form (${live || 'submit only'})`, async ({ page }) => {
      const rules = [field('phone', rule('REGEX')), field('again', rule('EQUALS_FIELD', 'phone')), field('tags[]', rule('MAX_LENGTH', 2))];
      rules[0].rules[0].regex = '^[0-9]+$';
      await open(page, `${formTag(rules, live)}<input name="phone" value="-"><input name="again" value="010"><input name="memo"><input name="tags" value="abc"><button>go</button></form>`, `
        form.addEventListener('submit', () => S2Validator.validate(form, undefined, { phone: 'none', tags: ['abc'] }));`);
      await send(page);
      expect(await message(page, '[name="phone"]')).toBe('REGEX');
      expect(await message(page, '[name="again"]')).toBe('EQUALS_FIELD');
      await page.locator('[name="phone"]').fill('010');
      await page.locator('[name="memo"]').fill('x'); // 다른 칸을 더 고쳐도 잊지 않는다
      expect(await message(page, '[name="phone"]')).toBe('');
      expect(await message(page, '[name="again"]')).toBe('');
      await leave(page, 'phone');
      expect(await message(page, '[name="phone"]')).toBe('');
    });
  }
});

test.describe('controls named like members of every object', () => {
  for (const [name, list, absent] of [['constructor', 'toString', 'valueOf'], ['toString', '__proto__', 'constructor'], ['__proto__', 'constructor', 'toString']]) {
    test(`field ${name}, rows of ${list}, condition on ${absent}`, async ({ page }) => {
      const rules = [field(name, rule('REQUIRED')), field(`${list}[].a`, rule('REQUIRED')), when(field('memo', rule('REQUIRED')), { field: absent, op: 'EMPTY', value: null })];
      await open(page, `${formTag(rules, 'data-s2-live="blur"')}<input name="${name}"><input name="${list}[0].a"><input name="memo"><button>go</button></form>`);
      await send(page);
      expect(await submitted(page)).toBe(0);
      for (const input of [name, `${list}[0].a`, 'memo']) {
        expect(await message(page, `[name="${input}"]`)).toBe('REQUIRED');
        await page.locator(`[name="${input}"]`).fill('1');
        await page.locator(`[name="${input}"]`).press('Tab');
        expect(await message(page, `[name="${input}"]`)).toBe('');
      }
      await send(page);
      expect(await submitted(page)).toBe(1);
    });
  }
});

test.describe('controls named like members of the form', () => {
  const NAMES = ['elements', 'matches', 'dataset', 'noValidate', 'querySelector', 'querySelectorAll', 'getAttribute', 'hasAttribute',
    'setAttribute', 'removeAttribute', 'contains', 'reportValidity', 'id', 'name', 'submit', 'reset'];

  for (const [name, setup] of [['native UI', ''], ['classRenderer', CLASS_RENDERER]]) {
    test(`${name}: the form is validated and can be submitted`, async ({ page }) => {
      // Playwright 도 form.getAttribute 등을 부르므로 누르기·입력은 화면 안에서 한다
      const click = () => page.evaluate(() => document.querySelector('button').click());
      const inputs = NAMES.map((n) => `<input name="${n}"><p data-s2-error-for="${n}"></p>`).join('');
      await open(page, `${formTag(NAMES.map((n) => field(n, rule('REQUIRED', null, `${n} 필수`))), 'data-s2-live="blur"')}${inputs}<button>go</button></form>`, setup);
      await click();
      expect(await submitted(page)).toBe(0);
      const shown = () => page.evaluate((text) =>
        Array.from(document.querySelectorAll('input'), (el) => (text ? el.nextElementSibling.textContent : el.validationMessage)), setup !== '');
      expect(await shown()).toEqual(NAMES.map((n) => `${n} 필수`));
      await page.evaluate(() => document.querySelectorAll('input').forEach((el) => {
        el.value = '1';
        el.dispatchEvent(new Event('input', { bubbles: true }));
      }));
      expect(await shown()).toEqual(NAMES.map(() => ''));
      await click();
      expect(await submitted(page)).toBe(1);
    });
  }

  test('native validation is turned off and given back', async ({ page }) => {
    await open(page, `<div></div>`, `
      document.querySelector('div').innerHTML = ${JSON.stringify(formTag([field('a', rule('REQUIRED'))]))} + '<input name="noValidate"><input name="matches"></form>';`);
    const novalidate = () => page.evaluate(() => document.querySelector('form').hasAttribute('novalidate'));
    await expect.poll(novalidate).toBe(true);
    await page.evaluate(() => document.querySelector('form').removeAttribute('data-s2-rules'));
    await expect.poll(novalidate).toBe(false);
  });
});

test.describe('rules that cannot be read', () => {
  for (const [name, setup] of [['native UI', ''], ['classRenderer', CLASS_RENDERER]]) {
    test(`${name}: the clicked button says that the form was not sent`, async ({ page }) => {
      // JSP 에서 작은따옴표 속성에 그대로 쓰면 문구의 작은따옴표에서 잘린다
      await open(page, `<form data-s2-rules='[{"name":"a","rules":[{"type":"REQUIRED","message":"It'><input name="a" value="1"><button>go</button><button id="other">other</button></form>`, setup);
      await page.locator('#other').click();
      expect(await submitted(page)).toBe(0);
      expect(await message(page, '#other')).toContain('보내지 않았습니다');
      expect(await message(page, '[name="a"]')).toBe('');
      // 규칙을 고치면 남아 있지 않는다
      await page.evaluate(() => { document.querySelector('form').dataset.s2Rules = '[{"name":"a","rules":[]}]'; });
      await page.locator('#other').click();
      expect(await submitted(page)).toBe(1);
    });
  }
});

test.describe('rules on a list itself', () => {
  const list = [field('items', rule('MIN_SIZE', 2, '품목은 2개 이상')), field('items[].qty', rule('REQUIRED'))];
  const rows = (n) => Array.from({ length: n }, (_, i) => `<div><input type="hidden" name="items[${i}].id" value="1"><input name="items[${i}].qty" value="1"></div>`).join('');

  test('native UI: the first visible control of the rows shows it', async ({ page }) => {
    await open(page, `${formTag(list)}${rows(1)}<button>go</button></form>`);
    await send(page);
    expect(await submitted(page)).toBe(0);
    expect(await bubbles(page)).toEqual(['품목은 2개 이상']);
    expect(await message(page, '[name="items[0].qty"]')).toBe('품목은 2개 이상');
    await expect(page.locator('[name="items[0].qty"]')).toBeFocused();

    await page.evaluate((html) => document.querySelector('form').insertAdjacentHTML('afterbegin', html), rows(2).replace(/^.*?<\/div>/, ''));
    await send(page);
    expect(await submitted(page)).toBe(1);
  });

  test('classRenderer: its message element, or a bubble; editing a new row clears it', async ({ page }) => {
    await open(page, `${formTag(list)}${rows(1)}<p data-s2-error-for="items"></p><button>go</button></form>`, CLASS_RENDERER);
    await send(page);
    await expect(page.locator('p')).toHaveText('품목은 2개 이상');
    expect(await bubbles(page)).toEqual([]);
    await page.evaluate((html) => document.querySelector('form').insertAdjacentHTML('beforeend', html), rows(2).replace(/^.*?<\/div>/, ''));
    await page.locator('[name="items[1].qty"]').fill('3');
    await expect(page.locator('p')).toHaveText('');

    await open(page, `${formTag(list)}${rows(1)}<button>go</button></form>`, CLASS_RENDERER);
    await send(page);
    expect(await bubbles(page)).toEqual(['품목은 2개 이상']);
  });

  test('deleting rows until the list is small enough clears its error', async ({ page }) => {
    await open(page, `${formTag([field('items', rule('MAX_SIZE', 1, '품목은 1개까지'))])}${rows(3)}<p data-s2-error-for="items"></p><button>go</button></form>`, CLASS_RENDERER);
    const deleteRow = () => page.evaluate(() => {
      document.querySelector('form > div').remove();
      window.S2Validator.reindex(document.querySelector('form'), 'items');
      return document.querySelector('p').textContent;
    });
    await send(page);
    expect(await deleteRow()).toBe('품목은 1개까지');
    expect(await deleteRow()).toBe('');
  });

  test('without any row the server decides, like a field that is not on the page', async ({ page }) => {
    await open(page, `${formTag(list)}<input name="a"><button>go</button></form>`);
    await send(page);
    expect(await submitted(page)).toBe(1);
  });
});

test.describe('conditions on a list itself', () => {
  const rules = [
    when(field('reason', rule('REQUIRED')), { field: 'items', op: 'EMPTY', value: null }),
    when(field('memo', rule('REQUIRED')), { field: 'items', op: 'NOT_EMPTY', value: null }),
    field('items[].qty', rule('REQUIRED'))
  ];
  const texts = '<input name="reason"><input name="memo">';
  const errorsOf = (page) => page.evaluate(() => Array.from(document.forms[0].elements).filter((el) => el.validationMessage).map((el) => el.name));

  test('the controls of its rows count, and deleting them changes the answer', async ({ page }) => {
    await open(page, `${formTag(rules)}<div><input name="items[0].qty" value="1"></div>${texts}<button>go</button></form>`);
    await send(page);
    expect(await errorsOf(page)).toEqual(['memo']);
    await page.evaluate(() => {
      document.querySelector('form > div').remove();
      window.S2Validator.reindex(document.querySelector('form'), 'items');
    });
    expect(await errorsOf(page)).toEqual([]); // 품목이 없으면 메모는 필수가 아니다
    await send(page);
    expect(await errorsOf(page)).toEqual(['reason']);
  });

  const choices = {
    checkbox: ['<input type="checkbox" name="items[0].on" value="true">', (page, on) => page.locator('[type="checkbox"]').setChecked(on)],
    'select with a disabled placeholder': [
      '<select name="items[0].kind"><option value="" disabled selected>고르기</option><option>A</option></select>',
      (page, on) => page.locator('select').selectOption({ index: on ? 1 : 0 }, { force: true })
    ]
  };
  for (const [name, [control, choose]] of Object.entries(choices)) {
    test(`${name}: nothing chosen is not sent, so the list is empty; choosing takes the error away`, async ({ page }) => {
      await open(page, `${formTag(rules.slice(0, 1))}${control}${texts}<button>go</button></form>`);
      await send(page);
      expect(await errorsOf(page)).toEqual(['reason']);
      await choose(page, true);
      expect(await errorsOf(page)).toEqual([]);
      await send(page);
      expect(await submitted(page)).toBe(1);
    });
  }

  test('rows in additional data count, and live validation agrees', async ({ page }) => {
    await open(page, `${formTag(rules, 'data-s2-live="blur"')}${texts}<button>go</button></form>`);
    const keys = (data) => page.evaluate((d) => Object.keys(window.S2Validator.validate('form', undefined, d)), data);
    expect(await keys(undefined)).toEqual(['reason']);
    expect(await keys({ items: [{ qty: 1 }] })).toEqual(['memo']);
    expect(await keys({ items: [] })).toEqual(['reason']);
    expect(await keys({ 'items[0].qty': 1 })).toEqual(['memo']);
    await page.locator('[name="reason"]').focus();
    await page.locator('[name="memo"]').focus();
    await page.locator('button').focus();
    expect(await errorsOf(page)).toEqual(['memo']);
  });
});

test('names with the key of a Map in brackets', async ({ page }) => {
  const names = ['byCode[A1].end', "byCode['B 2'].end", 'byCode["C.3"].end', 'settings[mail.host]'];
  await open(page, `${formTag([...names.slice(0, 3).map((name) => field(name, rule('DATE_AFTER', 'start'))), field(names[3], rule('REQUIRED'))]).replace(/'(?=B|])/g, '&#39;')}
    <input name="start" value="2026-01-01">${names.slice(0, 3).map((name) => name.replace(/"/g, '&quot;')).map((name) => `<input name="${name.replace('end', 'start')}" value="2026-02-01"><input name="${name}" value="2026-01-15">`).join('')}
    <input name="settings[mail.host]"><button>go</button></form>`);
  const errorsOf = () => page.evaluate(() => Array.from(document.forms[0].elements).filter((el) => el.validationMessage).map((el) => el.name));
  await send(page);
  expect(await errorsOf()).toEqual(names);
  // 같은 키의 행(byCode[A1].start)을 고치면 풀린다
  await page.evaluate(() => Array.from(document.forms[0].elements).filter((el) => el.name.endsWith('.start')).forEach((el) => {
    el.value = '2026-01-10';
    el.dispatchEvent(new Event('input', { bubbles: true }));
  }));
  expect(await errorsOf()).toEqual(['settings[mail.host]']);
  await page.locator('[name="settings[mail.host]"]').fill('h');
  await send(page);
  expect(await submitted(page)).toBe(1);
});

test('rows in additional data are judged', async ({ page }) => {
  await open(page, `${formTag([field('items[].qty', rule('MIN_VALUE', 1)), field('address.zip', rule('REQUIRED'))])}<button>go</button></form>`);
  const keys = await page.evaluate(() =>
    Object.keys(window.S2Validator.validate('form', undefined, { items: [{ qty: 1 }, { qty: 0 }], address: { zip: '' } })));
  expect(keys).toEqual(['items[1].qty', 'address.zip']);
});

test('values of datetime-local and amounts with thousands separators pass where the server accepts them', async ({ page }) => {
  await open(page, `${formTag([field('at', rule('DATE')), field('price', rule('MIN_VALUE', 1000), rule('MAX_VALUE', 5000000))], 'data-s2-live="input"')}
    <input type="datetime-local" name="at" value="2026-01-02T10:30"><input name="price"><button>go</button></form>`);
  const price = page.locator('[name="price"]');
  for (const [text, expected] of [['1,000', ''], ['6,000,000', 'MAX_VALUE'], ['1,00', 'MIN_VALUE'], ['1,000,000', '']]) {
    await price.fill(text);
    expect(await message(page, '[name="price"]')).toBe(expected);
  }
  await send(page);
  expect(await submitted(page)).toBe(1);
});
