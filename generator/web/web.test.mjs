import assert from 'node:assert/strict';
import { mkdtemp, mkdir, readdir, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawnSync } from 'node:child_process';
import test from 'node:test';
import { compile, generate, LOCALES } from './web.mjs';

const source = content => [{ name: 'dining.yaml', content }];
const entry = (text, extra = '') => `dining__main__menu__title:\n  ko-KR: ${JSON.stringify(text)}\n  desc: 식단 화면\n${extra}`;

test('preserves canonical dining placeholders, translation order and parameter types', () => {
  const result = compile(source(`dining__main__price__label:
  ko-KR: "{cash_price}원/{card_price}원"
  en-US: "{card_price} won by card / {cash_price} won in cash"
  params: { cash_price: int, card_price: int }
  desc: 식단 가격
`));
  assert.equal(result.resources['ko-KR'].dining__main__price__label, '{cash_price}원/{card_price}원');
  assert.equal(result.resources['en-US'].dining__main__price__label, '{card_price} won by card / {cash_price} won in cash');
  assert.match(result.declarations, /card_price: number; cash_price: number/);
});

test('uses Korean fallback for absent, null and whitespace translations without losing punctuation', () => {
  for (const translation of ['', '  en-US: null\n', '  en-US: ""\n', '  en-US: "   "\n']) {
    const result = compile(source(entry('오늘의 식단', translation)));
    for (const locale of LOCALES) assert.equal(result.resources[locale].dining__main__menu__title, '오늘의 식단');
  }
});

test('filters non-web entries and exposes string parameter types', () => {
  const result = compile(source(`dining__main__photo__a11y:
  ko-KR: "{corner_name} 식단 사진"
  en-US: "Photo of {corner_name}"
  params: { corner_name: string }
  desc: 사진 설명
  platforms: [web, ios]
dining__main__camera__button:
  ko-KR: 사진 촬영
  desc: 앱 촬영
  platforms: [android, ios]
`));
  assert.deepEqual(Object.keys(result.resources['en-US']), ['dining__main__photo__a11y']);
  assert.match(result.declarations, /corner_name: string/);
  assert.doesNotMatch(result.declarations, /camera/);
});

test('supports float parameters from the common schema', () => {
  const { resources, declarations } = compile(source(entry('{score}', '  en-US: "{score} points"\n  params: { score: float }\n')));
  assert.equal(resources['ko-KR'].dining__main__menu__title, '{score}');
  assert.equal(resources['en-US'].dining__main__menu__title, '{score} points');
  assert.match(declarations, /score: number/);
});

test('keeps repeated placeholders and literal brackets, newlines, quotes and backslashes', () => {
  const text = '[안내] "사진"\\경로\n{corner_name} / {corner_name}';
  const { resources } = compile(source(entry(text, '  params: { corner_name: string }\n')));
  assert.equal(JSON.parse(JSON.stringify(resources['ko-KR'])).dining__main__menu__title, text);
});

test('rejects typed placeholders in any locale and platform instead of publishing literal brackets', () => {
  for (const platforms of ['[web]', '[android, ios]']) {
    for (const params of ['', '  params: { corner_name: string }\n']) {
      const content = entry('[corner_name:string]', `${params}  platforms: ${platforms}\n`);
      assert.throws(() => compile(source(content)), /Typed placeholders are not supported/);
    }
    const english = entry('{corner_name}', `  en-US: "[corner_name:string]"\n  params: { corner_name: string }\n  platforms: ${platforms}\n`);
    assert.throws(() => compile(source(english)), /Typed placeholders are not supported/);
  }
});

test('rejects duplicates within YAML and across files, including non-web collisions', () => {
  assert.throws(() => compile(source(entry('식단') + entry('다른 식단'))), /unique|same|duplicate/i);
  assert.throws(() => compile([
    { name: 'a.yaml', content: entry('식단') },
    { name: 'b.yaml', content: entry('식단', '  platforms: [ios]\n') },
  ]), /Duplicate key across files/);
});

test('rejects mismatched placeholder names and occurrence counts', () => {
  for (const translated of ['{other}', '{corner_name} {corner_name}']) {
    const content = entry('{corner_name}', `  en-US: ${JSON.stringify(translated)}\n  params: { corner_name: string }\n`);
    assert.throws(() => compile(source(content)), /placeholder/);
  }
});

test('rejects invalid contracts and malformed placeholders', () => {
  const invalid = [
    entry('{corner_name}'),
    entry('{cornerName}', '  params: { cornerName: string }\n'),
    entry('{price}', '  params: { price: boolean }\n'),
    entry('[price:int'),
    entry('{corner_name', '  params: { corner_name: string }\n'),
    entry('식단', '  params: { unused: int }\n'),
    entry('식단', '  platforms: [browser]\n'),
    entry('식단', '  platforms: []\n'),
    entry('식단', '  platforms: [web, web]\n'),
    entry('식단', '  platforms: null\n'),
    entry('식단', '  platforms: web\n'),
    entry('식단', '  en-US: 123\n'),
    entry('식단', '  en_US: menu\n'),
    entry(' '),
    'dining__main__menu__title:\n  ko-KR: 식단\n',
  ];
  for (const content of invalid) assert.throws(() => compile(source(content)), undefined, content);
});

test('generates numeric parameters for both real dining price labels', async () => {
  const content = await readFile(new URL('../../strings/dining.yaml', import.meta.url), 'utf8');
  const { declarations } = compile(source(content));
  for (const target of ['cash_card_price', 'photo_card_cash_price']) {
    assert(declarations.includes(`"dining__main__${target}__label": { card_price: number; cash_price: number };`));
  }
});

test('produces deterministic JSON and types independently of source ordering', () => {
  const a = { name: 'a.yaml', content: entry('식단') };
  const b = { name: 'b.yaml', content: entry('다른 식단').replaceAll('menu__title', 'other__title') };
  assert.deepEqual(compile([a, b]), compile([b, a]));
});

test('CLI writes real locale files and types, and validation failure leaves existing output intact', async () => {
  const directory = await mkdtemp(join(tmpdir(), 'koin-web-'));
  try {
    const input = join(directory, 'strings');
    const output = join(directory, 'web');
    await mkdir(input);
    await writeFile(join(input, 'dining.yaml'), entry('{corner_name} 식단', '  en-US: "Menu for {corner_name}"\n  params: { corner_name: string }\n'));
    const run = spawnSync(process.execPath, [new URL('./web.mjs', import.meta.url).pathname, '--input', input, '--output', output], { encoding: 'utf8' });
    assert.equal(run.status, 0, run.stderr);
    assert.deepEqual((await readdir(join(output, 'locales'))).sort(), ['en-US.json', 'ko-KR.json']);
    const english = join(output, 'locales/en-US.json');
    const original = await readFile(english, 'utf8');
    assert.equal(JSON.parse(original).dining__main__menu__title, 'Menu for {corner_name}');
    assert.match(await readFile(join(output, 'keys.d.ts'), 'utf8'), /corner_name: string/);
    await writeFile(join(input, 'dining.yaml'), entry('{price}', '  en-US: missing\n  params: { price: int }\n'));
    const invalid = spawnSync(process.execPath, [new URL('./web.mjs', import.meta.url).pathname, '--input', input, '--output', output], { encoding: 'utf8' });
    assert.notEqual(invalid.status, 0);
    assert.match(invalid.stderr, /Unused parameter price/);
    assert.equal(await readFile(english, 'utf8'), original);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test('rejects an empty input directory instead of generating an empty catalogue', async () => {
  const directory = await mkdtemp(join(tmpdir(), 'koin-empty-'));
  try {
    await assert.rejects(generate(directory, join(directory, 'output')), /No YAML files/);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
