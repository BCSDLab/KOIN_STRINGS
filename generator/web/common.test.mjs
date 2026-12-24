import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import test from 'node:test';
import { parse, stringify } from 'yaml';
import { compile, LOCALES } from './web.mjs';

// Kotlin 1.9의 컴파일 캐시는 `@Import` 변경을 반영하지 않으므로 캐시를 끈다.
const common = parse(execFileSync('kotlin', ['-J-Dkotlin.main.kts.compiled.scripts.cache.dir=', fileURLToPath(new URL('../common/export.main.kts', import.meta.url))], {
  encoding: 'utf8',
  timeout: 180_000,
}));
const source = entry => [{ name: 'common.yaml', content: stringify({ common__message: entry }) }];
const entry = (text = '원본 문구', extra = {}) => ({ [common.sourceLanguage]: text, desc: '공통 규칙 연동 검사', ...extra });
const compileEntry = value => compile(source(value));
const declarationTypes = { int: 'number', float: 'number', string: 'string' };
const platformCases = ['web', 'ios', 'android'];

test('default web output intentionally contains only Korean and English from common languages', () => {
  assert.deepEqual(LOCALES, ['ko-KR', 'en-US']);
  for (const locale of LOCALES) assert.ok(common.languages.includes(locale), `${locale} is absent from common languages`);
  const translations = Object.fromEntries(common.languages.map(locale => [locale, `번역 ${locale}`]));
  const result = compileEntry(entry('원본 문구', translations));
  assert.deepEqual(Object.keys(result.resources), LOCALES);
  for (const locale of LOCALES) assert.equal(result.resources[locale].common__message, translations[locale]);
  for (const locale of common.languages) {
    assert.throws(() => compileEntry(entry('원본 문구', { [locale]: '잘못된 {undeclared}' })), `${locale} must be validated even when not emitted`);
  }
});

test('falls back to the actual common source language for missing and empty translations', () => {
  assert.ok(common.languages.includes(common.sourceLanguage));
  for (const value of [undefined, null, '', '   ']) {
    const translations = Object.fromEntries(common.languages
      .filter(locale => locale !== common.sourceLanguage && value !== undefined)
      .map(locale => [locale, value]));
    const result = compileEntry(entry('원본 {value}', { ...translations, params: { value: 'string' } }));
    for (const locale of LOCALES) assert.equal(result.resources[locale].common__message, '원본 {value}');
  }
  const withoutSource = entry();
  delete withoutSource[common.sourceLanguage];
  assert.throws(() => compileEntry(withoutSource));
});

test('accepts every common parameter type and rejects removed or unknown types', () => {
  for (const type of new Set([...common.paramTypes, ...Object.keys(declarationTypes)])) {
    const input = entry('값 {value}', { params: { value: type } });
    if (!common.paramTypes.includes(type)) {
      assert.throws(() => compileEntry(input), `Removed common type ${type} is still accepted`);
      continue;
    }
    const result = compileEntry(input);
    assert.equal(result.resources[common.sourceLanguage].common__message, '값 {value}');
    assert.ok(Object.hasOwn(declarationTypes, type), `Specify the consumer declaration for new common type ${type}`);
    assert.match(result.declarations, new RegExp(`value: ${declarationTypes[type]}\\b`));
  }
  for (const type of ['unknown_common_type', '', null, 1, [], {}]) {
    assert.throws(() => compileEntry(entry('값 {value}', { params: { value: type } })));
  }
});

test('validates every common platform before filtering non-web entries', () => {
  for (const platform of new Set([...common.platforms, ...platformCases])) {
    const input = entry('플랫폼 문구', { platforms: [platform] });
    if (!common.platforms.includes(platform)) {
      assert.throws(() => compileEntry(input), `Removed common platform ${platform} is still accepted`);
      continue;
    }
    const result = compileEntry(input);
    for (const locale of LOCALES) {
      assert.deepEqual(result.resources[locale], platform === 'web' ? { common__message: '플랫폼 문구' } : {});
    }
    const combined = compileEntry(entry('함께 쓰는 문구', { platforms: [...new Set(['web', platform])] }));
    assert.equal(combined.resources[common.sourceLanguage].common__message, '함께 쓰는 문구');
    assert.throws(() => compileEntry(entry('값 {value}', { platforms: [platform], params: { value: 'unknown_common_type' } })));
  }
  for (const platforms of [['unknown_common_platform'], ['web', 'unknown_common_platform'], [], ['web', 'web'], 'web', null, [1], [{}]]) {
    assert.throws(() => compileEntry(entry('플랫폼 문구', { platforms })));
  }
});

test('consumes actual common metadata without treating it as translations', () => {
  const metadata = {
    desc: '번역 설명',
    params: { value: 'string' },
    platforms: ['web'],
  };
  for (const field of common.metaFields) {
    const result = compileEntry(entry('값 {value}', { params: { value: 'string' }, [field]: metadata[field] ?? '새 메타데이터' }));
    assert.ok(Object.hasOwn(metadata, field), `Exercise the value contract for new common metadata ${field}`);
    assert.equal(result.resources[common.sourceLanguage].common__message, '값 {value}');
    assert.match(result.declarations, /value: string\b/);
  }
  assert.throws(() => compileEntry(entry('문구', { unknown_common_field: '알 수 없는 필드' })));
});
