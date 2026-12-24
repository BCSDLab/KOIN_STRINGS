import { mkdir, readdir, readFile, writeFile } from 'node:fs/promises';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseArgs } from 'node:util';
import { parseDocument } from 'yaml';

export const LOCALES = ['ko-KR', 'en-US'];
const parameterNamePattern = /^[a-z][a-z0-9]*(?:_[a-z0-9]+)*$/;
const keyPattern = /^[a-z][a-z0-9_]*$/;
const localePattern = /^[a-z]{2,3}(?:-[A-Za-z0-9]{2,8})+$/;
const parameterTypes = new Set(['int', 'float', 'string']);
const supportedPlatforms = new Set(['web', 'ios', 'android']);
const isRecord = value => value !== null && typeof value === 'object' && !Array.isArray(value);

function fail(context, message) {
  throw new Error(`${context}: ${message}`);
}

function normalizeText(text, context, declaredParams, inferredParams) {
  const occurrences = new Map();
  const normalized = text.replace(/\[([^\[\]\n]*:[^\[\]\n]*)\]|\{([^{}]*)\}/g, (_, typed, untyped) => {
    const [name, type, ...extra] = typed === undefined ? [untyped, declaredParams[untyped]] : typed.split(':');
    if (!parameterNamePattern.test(name) || !parameterTypes.has(type) || extra.length) {
      fail(context, `Invalid placeholder ${JSON.stringify(typed ?? untyped)}; use [name:int|float|string] or {name} with params`);
    }
    if (Object.hasOwn(declaredParams, name) && declaredParams[name] !== type) fail(context, `Conflicting type for ${name}`);
    if (inferredParams.has(name) && inferredParams.get(name) !== type) fail(context, `Conflicting type for ${name}`);
    inferredParams.set(name, type);
    occurrences.set(name, (occurrences.get(name) ?? 0) + 1);
    return `{${name}}`;
  });
  if (/[{}]/.test(normalized.replace(/\{[a-z][a-z0-9_]*\}/g, ''))) fail(context, 'Malformed placeholder braces');
  if (/\[[a-zA-Z_][^\]\n]*:/.test(normalized)) fail(context, 'Malformed typed placeholder');
  const sortedNames = [...occurrences.keys()].sort();
  const signature = JSON.stringify(sortedNames.map(name => [name, occurrences.get(name)]));
  return { text: normalized, signature };
}

function validateEntry(entry, context) {
  if (!isRecord(entry)) fail(context, 'Expected an entry mapping');
  if (typeof entry['ko-KR'] !== 'string' || !entry['ko-KR'].trim()) fail(context, 'ko-KR is required');
  if (typeof entry.desc !== 'string' || !entry.desc.trim()) fail(context, 'desc is required');

  const declaredParams = entry.params ?? {};
  if (!isRecord(declaredParams)) fail(context, 'params must be a mapping');
  for (const [name, type] of Object.entries(declaredParams)) {
    if (!parameterNamePattern.test(name) || !parameterTypes.has(type)) {
      fail(context, 'params must map snake_case names to int, float or string');
    }
  }

  if (Object.hasOwn(entry, 'platforms')) {
    const platforms = entry.platforms;
    if (!Array.isArray(platforms) || !platforms.length || platforms.some(platform => !supportedPlatforms.has(platform))) {
      fail(context, 'platforms must be a non-empty array containing web, ios or android');
    }
    if (new Set(platforms).size !== platforms.length) fail(context, 'platforms must not contain duplicates');
  }

  const inferredParams = new Map();
  const texts = new Map();
  for (const [field, value] of Object.entries(entry)) {
    if (['desc', 'params', 'platforms'].includes(field)) continue;
    if (!localePattern.test(field)) fail(context, `Unknown field ${field}`);
    if (value === null || value === '') continue;
    if (typeof value !== 'string') fail(context, `${field} must be a string`);
    if (!value.trim()) continue;
    texts.set(field, normalizeText(value, `${context} / ${field}`, declaredParams, inferredParams));
  }
  const korean = texts.get('ko-KR');
  for (const [locale, text] of texts) {
    if (text.signature !== korean.signature) fail(context, `${locale} placeholder names or counts differ from ko-KR`);
  }
  for (const name of Object.keys(declaredParams)) {
    if (!inferredParams.has(name)) fail(context, `Unused parameter ${name}`);
  }
  return { texts, params: inferredParams };
}

function readEntries(sources) {
  const entries = new Map();
  const seenKeys = new Set();
  for (const { name, content } of sources) {
    const document = parseDocument(content, { uniqueKeys: true });
    if (document.errors.length) fail(name, document.errors.map(error => error.message).join('\n'));
    const data = document.toJS({ maxAliasCount: 100 });
    if (!isRecord(data)) fail(name, 'Expected a mapping of keys to entries');

    for (const [key, entry] of Object.entries(data)) {
      const context = `${name} / ${key}`;
      if (!keyPattern.test(key)) fail(context, 'Invalid key');
      if (seenKeys.has(key)) fail(context, 'Duplicate key across files');
      seenKeys.add(key);
      const validated = validateEntry(entry, context);
      if (entry.platforms && !entry.platforms.includes('web')) continue;
      entries.set(key, validated);
    }
  }
  return entries;
}

function buildResources(entries, keys, locales) {
  const resources = {};
  for (const locale of locales) {
    const messages = {};
    for (const key of keys) {
      const { texts } = entries.get(key);
      const translation = texts.get(locale) ?? texts.get('ko-KR');
      messages[key] = translation.text;
    }
    resources[locale] = messages;
  }
  return resources;
}

function buildDeclarations(entries, keys) {
  const keyUnion = keys.length ? keys.map(key => JSON.stringify(key)).join(' | ') : 'never';
  const lines = [
    '// Generated by KOIN_STRINGS. Do not edit.',
    `export type StringKey = ${keyUnion};`,
    'export interface StringParams {',
  ];
  for (const key of keys) {
    const params = entries.get(key).params;
    let shape = 'Record<string, never>';
    if (params.size) {
      const fields = [...params.keys()].sort().map(name => {
        const type = params.get(name) === 'string' ? 'string' : 'number';
        return `${name}: ${type}`;
      });
      shape = `{ ${fields.join('; ')} }`;
    }
    lines.push(`  ${JSON.stringify(key)}: ${shape};`);
  }
  lines.push('}', 'export type StringResources = Record<StringKey, string>;', '');
  return lines.join('\n');
}

export function compile(sources, locales = LOCALES) {
  if (!locales.length || new Set(locales).size !== locales.length || locales.some(code => !localePattern.test(code))) {
    throw new Error('Locales must be distinct language codes such as ko-KR');
  }
  const entries = readEntries(sources);
  const keys = [...entries.keys()].sort();
  return {
    resources: buildResources(entries, keys, locales),
    declarations: buildDeclarations(entries, keys),
  };
}

export async function generate(input, output, locales = LOCALES) {
  const files = (await readdir(input, { withFileTypes: true }))
    .filter(file => file.isFile() && /\.ya?ml$/.test(file.name))
    .map(file => file.name).sort();
  if (!files.length) throw new Error(`No YAML files in ${input}`);
  const sources = await Promise.all(files.map(async name => ({ name, content: await readFile(resolve(input, name), 'utf8') })));
  const result = compile(sources, locales);

  await mkdir(resolve(output, 'locales'), { recursive: true });
  await Promise.all([
    ...Object.entries(result.resources).map(([locale, messages]) => writeFile(resolve(output, 'locales', `${locale}.json`), `${JSON.stringify(messages, null, 2)}\n`)),
    writeFile(resolve(output, 'keys.d.ts'), result.declarations),
  ]);
  return Object.keys(result.resources[locales[0]]).length;
}

async function main() {
  const here = dirname(fileURLToPath(import.meta.url));
  const { values } = parseArgs({ options: {
    input: { type: 'string', default: resolve(here, '../../strings') },
    output: { type: 'string', default: resolve(here, '../../generated/web') },
  } });
  const count = await generate(resolve(values.input), resolve(values.output));
  console.log(`Generated ${count} web keys for ${LOCALES.length} locales in ${resolve(values.output)}`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().catch(error => {
    console.error(error.message);
    process.exitCode = 1;
  });
}
