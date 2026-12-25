// classRenderer 가 지킬 두 가지를 실제 브라우저에서 확인한다: 제출이 막히면 이유가 보인다(메시지 요소가 보이지 않으면 말풍선),
// 서버가 그려 준 오류는 사용자가 그 칸을 고치면 지워진다
const { test, expect } = require('@playwright/test');

const rules = (...names) => JSON.stringify(names.map((name) => ({ name, rules: [{ type: 'REQUIRED', message: `${name} 필수` }] })));
const CLASS_RENDERER = 'S2Validator.setRenderer(S2Validator.classRenderer());';

/** 서버가 그려 준 화면처럼 연다. setup 은 검증기를 불러온 뒤 화면이 실행하는 스크립트 */
const open = async (page, body, setup = CLASS_RENDERER) => {
  await page.route('**/server-page', (route) =>
    route.fulfill({
      contentType: 'text/html; charset=utf-8',
      body: `<!doctype html><html lang="ko"><body>${body}<script type="module">
        import { S2Validator } from '/s2-util/js/s2.validator.js';
        window.S2Validator = S2Validator;
        window.bubbles = [];
        document.addEventListener('invalid', (e) => window.bubbles.push(e.target.validationMessage), true);
        document.addEventListener('submit', (e) => {
          if (e.defaultPrevented) return;
          e.preventDefault();
          document.body.dataset.submitted = 'true';
        });
        ${setup}
        window.__ready = true;
      </script></body></html>`
    })
  );
  await page.goto('/server-page');
  await page.waitForFunction(() => window.__ready === true);
};
const submit = (page) => page.locator('button').click();
const bubbles = (page) => page.evaluate(() => window.bubbles.splice(0));
const submitted = (page) => page.evaluate(() => document.body.dataset.submitted === 'true');
/** 초점이 있는 요소와 거기에 걸린 메시지 */
const focused = (page) => page.evaluate(() => {
  const el = document.activeElement;
  return [el.name || el.className || el.tagName, el.validationMessage || ''];
});

test.describe('classRenderer shows why the form was not submitted', () => {
  test('a field without a message element gets a bubble when its turn comes; a field with one does not', async ({ page }) => {
    await open(page, `<form data-s2-rules='${rules('a', 'b')}'><input name="a"><p data-s2-error-for="a"></p><input name="b"><button>go</button></form>`);
    await submit(page);
    await expect(page.locator('p')).toHaveText('a 필수');
    expect(await bubbles(page)).toEqual([]);
    expect(await focused(page)).toEqual(['a', '']);

    await page.locator('[name="a"]').fill('1');
    await submit(page);
    expect(await bubbles(page)).toEqual(['b 필수']);
    expect(await focused(page)).toEqual(['b', 'b 필수']);

    await page.locator('[name="b"]').fill('1');
    expect(await focused(page)).toEqual(['b', '']);
    await submit(page);
    expect(await submitted(page)).toBe(true);
  });

  test('radio group: the bubble is on the first button and choosing one clears it', async ({ page }) => {
    await open(page, `<form data-s2-rules='${rules('kind')}'><input type="radio" name="kind" value="1"><input type="radio" name="kind" value="2"><button>go</button></form>`);
    await submit(page);
    expect(await bubbles(page)).toEqual(['kind 필수']);
    await expect(page.locator('[value="1"]')).toBeFocused();

    await page.locator('[value="2"]').click();
    const left = await page.evaluate(() => Array.from(document.querySelectorAll('[name="kind"]'), (el) => [el.validationMessage, el.getAttribute('aria-invalid')]));
    expect(left).toEqual([['', null], ['', null]]);
    await submit(page);
    expect(await submitted(page)).toBe(true);
  });

  const FEEDBACK = '<style>.fb { display: none } .is-invalid ~ .fb { display: block }</style>';
  for (const [name, html, expected] of [
    ['display:none message element', '<input name="a"><p style="display:none" data-s2-error-for="a"></p>', 'a'],
    ['visibility:hidden message element', '<input name="a"><p style="visibility:hidden" data-s2-error-for="a"></p>', 'a'],
    ['Bootstrap feedback that is not a sibling of the input', `${FEEDBACK}<div><input name="a"></div><p class="fb" data-s2-error-for="a"></p>`, 'a'],
    ['Bootstrap feedback next to the input', `${FEEDBACK}<input name="a"><p class="fb" data-s2-error-for="a"></p>`, null],
    ['one of two message elements is visible', '<input name="a"><p hidden data-s2-error-for="a"></p><p data-s2-error-for="a"></p>', null],
    ['hidden input', '<input type="hidden" name="a">', '__s2_dummy_anchor__'],
    ['closed tab holding the field and its message', '<div style="display:none"><input name="a"><p data-s2-error-for="a"></p></div>', '__s2_dummy_anchor__']
  ]) {
    test(`${name}: ${expected ? 'bubble' : 'no bubble'}`, async ({ page }) => {
      await open(page, `<form data-s2-rules='${rules('a')}'>${html}<button>go</button></form>`);
      await submit(page);
      expect(await bubbles(page)).toEqual(expected ? ['a 필수'] : []);
      if (expected) expect(await focused(page)).toEqual([expected, 'a 필수']);
    });
  }

  for (const [name, block, moves] of [
    ['below the screen', null, true],
    ['behind the fixed bar', 'end', true],
    ['already on the screen', 'start', false]
  ]) {
    test(`hidden field: a message ${name} ${moves ? 'is scrolled into view' : 'does not move the screen'}`, async ({ page }) => {
      const gap = '<div style="height:3000px"></div>';
      await open(page, `<form data-s2-rules='${rules('a')}'>${gap}<input type="hidden" name="a"><p data-s2-error-for="a">&nbsp;</p>${gap}
        <div style="position:fixed;bottom:0;left:0;right:0;height:100px;background:#ddd"><button>go</button></div></form>`);
      // 고정된 아래 줄의 버튼을 누를 때 메시지 요소가 있는 자리
      if (block) await page.locator('p').evaluate((el, at) => el.scrollIntoView({ block: at }), block);
      const at = () => page.evaluate(() => {
        const box = document.querySelector('p').getBoundingClientRect();
        return { y: Math.round(scrollY), seen: document.querySelector('p') === document.elementFromPoint(box.left + 5, box.top + box.height / 2) };
      });
      const before = await at();
      expect(before.seen).toBe(!moves);
      await submit(page);
      await expect(page.locator('p')).toHaveText('a 필수');
      const after = await at();
      expect(after.seen).toBe(true);
      expect(after.y !== before.y).toBe(moves);
    });
  }

  test('data without an input: its message is scrolled into view, but a field with an input goes first', async ({ page }) => {
    const gap = '<div style="height:3000px"></div>';
    await open(page, `<form>${gap}<p data-s2-error-for="files"></p>${gap}<input name="b" value="x"></form>`);
    const validate = () => page.evaluate((json) => {
      scrollTo(0, 0);
      window.S2Validator.validate(document.forms[0], json, { files: [] });
      const top = document.querySelector('p').getBoundingClientRect().top;
      return [top > 0 && top < innerHeight, document.activeElement.name || ''];
    }, rules('files', 'b'));
    expect(await validate()).toEqual([true, '']);
    await page.locator('[name="b"]').fill('');
    expect(await validate()).toEqual([false, 'b']);
  });

  test('live validation of the field that loses focus does not remove the bubble', async ({ page }) => {
    await open(page, `<form data-s2-live="blur" data-s2-rules='${rules('token', 'b')}'><input type="hidden" name="token"><input name="b" value="x"><button>go</button></form>`);
    await page.locator('[name="b"]').press('Enter');
    expect(await focused(page)).toEqual(['__s2_dummy_anchor__', 'token 필수']);

    await page.locator('[name="b"]').press('y');
    await expect(page.locator('.__s2_dummy_anchor__')).toHaveCount(0);
  });

  test('live validation itself shows no bubble', async ({ page }) => {
    await open(page, `<form data-s2-live="blur" data-s2-rules='${rules('a')}'><input name="a"><button>go</button></form>`);
    await page.locator('[name="a"]').press('Tab');
    await expect(page.locator('[name="a"]')).toHaveClass('is-invalid');
    expect(await bubbles(page)).toEqual([]);
    await expect(page.locator('button')).toBeFocused();
  });

  test('a form without novalidate can be submitted again after an edit', async ({ page }) => {
    await open(page, `<form><input name="a"><input name="b"><button>go</button></form>`);
    const shown = await page.evaluate((json) => {
      window.S2Validator.validate(document.forms[0], json);
      return document.forms[0].checkValidity();
    }, rules('a'));
    expect(shown).toBe(false);
    await page.locator('[name="b"]').fill('다른 칸');
    expect(await page.evaluate(() => document.forms[0].checkValidity())).toBe(true);
  });

  for (const [name, renderer] of [
    ['focus: false', 'S2Validator.classRenderer({ focus: false })'],
    ['a custom renderer', '{ show() {} }']
  ]) {
    test(`${name}: no bubble`, async ({ page }) => {
      await open(page, `<form data-s2-rules='${rules('a')}'><input name="a"><button>go</button></form>`, `S2Validator.setRenderer(${renderer});`);
      await submit(page);
      expect(await submitted(page)).toBe(false);
      expect(await bubbles(page)).toEqual([]);
      await expect(page.locator('button')).toBeFocused();
    });
  }
});

test.describe('an error rendered by the server goes away when the user edits the field', () => {
  const error = (name) => `<p data-s2-error-for="${name}">${name} 서버 오류</p>`;
  /** 오류 표시가 남은 칸과 떠 있는 글 */
  const left = (page) => page.evaluate(() => [
    Array.from(document.querySelectorAll('.is-invalid, [aria-invalid="true"]'), (el) => el.name),
    Array.from(document.querySelectorAll('p'), (el) => el.textContent).filter(Boolean)
  ]);

  test('only the edited field is cleared', async ({ page }) => {
    const field = (name) => `<input name="${name}" class="is-invalid" aria-invalid="true" value="x">${error(name)}`;
    await open(page, `<form data-s2-rules='${rules('a', 'b')}'>${field('a')}${field('b')}</form>`);
    await page.locator('[name="a"]').press('End');
    expect(await left(page)).toEqual([['a', 'b'], ['a 서버 오류', 'b 서버 오류']]);
    await page.locator('[name="a"]').press('y');
    expect(await left(page)).toEqual([['b'], ['b 서버 오류']]);
  });

  for (const [name, html, edit] of [
    ['radio', '<input type="radio" name="a" value="1" aria-invalid="true"><input type="radio" name="a" value="2">', (page) => page.locator('[value="2"]').click()],
    ['checkbox', '<input type="checkbox" name="a" aria-invalid="true">', (page) => page.locator('[name="a"]').click()],
    ['select', '<select name="a" aria-invalid="true"><option>1</option><option>2</option></select>', (page) => page.locator('[name="a"]').press('ArrowDown')]
  ]) {
    test(`${name} marked with aria-invalid only`, async ({ page }) => {
      await open(page, `<form data-s2-rules='${rules('a')}'>${html}${error('a')}</form>`);
      await edit(page);
      expect(await left(page)).toEqual([[], []]);
    });
  }

  test('a submit clears it too, even if only aria-invalid marks it', async ({ page }) => {
    await open(page, `<form data-s2-rules='${rules('a', 'b')}'><input name="a" value="x" aria-invalid="true">${error('a')}<input name="b"><p data-s2-error-for="b"></p><button>go</button></form>`);
    await submit(page);
    expect(await left(page)).toEqual([['b'], ['b 필수']]);
  });

  test('events a script sends before the user touches the form do not clear it', async ({ page }) => {
    const fire = `document.querySelector('[name="a"]').dispatchEvent(new Event('input', { bubbles: true }));`;
    await open(page, `<form data-s2-rules='${rules('a')}'><input name="a" class="is-invalid">${error('a')}<div tabindex="0">위젯</div></form>`, CLASS_RENDERER + fire);
    expect(await left(page)).toEqual([['a'], ['a 서버 오류']]);

    // 사용자가 폼 안의 위젯을 만져 값이 바뀐 경우
    await page.locator('div').click();
    await page.evaluate(fire);
    expect(await left(page)).toEqual([[], []]);
  });

  for (const validated of [false, true]) {
    test(`an error the application shows stays after leaving the field (${validated ? 'after' : 'before'} the first validation)`, async ({ page }) => {
      await open(page, `<form data-s2-rules='${rules('a')}'><input name="a"><p data-s2-error-for="a"></p><button>go</button></form>`);
      if (validated) await submit(page);
      await page.locator('[name="a"]').pressSequentially('kim');
      await page.evaluate(() => { document.querySelector('p').textContent = '이미 있는 이름'; }); // 중복 확인의 답
      await page.locator('[name="a"]').press('Tab');
      expect(await left(page)).toEqual([[], ['이미 있는 이름']]);

      await page.locator('[name="a"]').press('s');
      expect(await left(page)).toEqual([[], []]);
    });
  }

  test('an error the application shows on the same event stays', async ({ page }) => {
    const check = `document.querySelector('[name="a"]').addEventListener('input', () => { document.querySelector('p').textContent = '쓸 수 없는 글자'; });`;
    await open(page, `<form data-s2-rules='${rules('a')}'><input name="a">${error('a')}</form>`, CLASS_RENDERER + check);
    await page.locator('[name="a"]').press('?');
    expect(await left(page)).toEqual([[], ['쓸 수 없는 글자']]);
  });

  test('live validation replaces it with its own message', async ({ page }) => {
    const email = JSON.stringify([{ name: 'a', rules: [{ type: 'EMAIL', message: '이메일 형식' }] }]);
    await open(page, `<form data-s2-live="input" data-s2-rules='${email}'><input name="a" class="is-invalid">${error('a')}</form>`);
    await page.locator('[name="a"]').press('k');
    expect(await left(page)).toEqual([['a'], ['이메일 형식']]);
  });

  test('native UI: the text in the error proxy is cleared', async ({ page }) => {
    await open(page, `<form data-s2-rules='${rules('a', 'b')}'><input name="a"><p name="a_error">a 서버 오류</p><input name="b"><p name="b_error">b 서버 오류</p></form>`, '');
    await page.locator('[name="a"]').press('y');
    expect((await left(page))[1]).toEqual(['b 서버 오류']);
  });

  test('a form without rules is left alone', async ({ page }) => {
    await open(page, `<form><input name="a" class="is-invalid">${error('a')}</form>`);
    await page.locator('[name="a"]').press('y');
    expect(await left(page)).toEqual([['a'], ['a 서버 오류']]);
  });
});
