/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

/*
 * Checks the localisation of the Test Bed's UI texts:
 *  1. Keys referenced in the Angular app exist in the English UI bundle (error).
 *  2. Every language bundle (ui_xx, internal_xx) has the same keys and the same (non-label) placeholders as English (error).
 *  3. Keys that are never referenced (warning).
 *  4. Untranslated literals in templates and in TypeScript text sinks (reported; an error with --strict).
 *
 * Usage: node scripts/i18n-check.mjs [--strict] [--files] [--literals-only] [--extra=<fragment.properties>]...
 *   --strict         fail also when untranslated literals remain
 *   --files          list every untranslated literal (file:line: text) instead of only per-file counts
 *   --literals-only  skip the bundle checks
 *   --extra=<file>   consider the keys of a not yet merged fragment as defined (repeatable)
 *
 * A line containing "i18n-ignore" is skipped by the literal checks (use for texts that must not be translated).
 */

import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {parse as parseIcu, TYPE as IcuType} from '@formatjs/icu-messageformat-parser';

const scriptDir = path.dirname(fileURLToPath(import.meta.url));
const uiDir = path.resolve(scriptDir, '..');
const appDir = path.join(uiDir, 'src', 'app');
const gitbUiDir = path.resolve(uiDir, '..');
const i18nDir = path.join(gitbUiDir, 'conf', 'i18n');
const repoDir = path.resolve(gitbUiDir, '..');

const args = new Set(process.argv.slice(2));
const strict = args.has('--strict');
const listFiles = args.has('--files');
const literalsOnly = args.has('--literals-only');

const LABEL_TYPES = ['domain', 'specification', 'specificationGroup', 'specificationInGroup', 'actor', 'endpoint', 'organisation', 'system'];
const LABEL_PARAMS = new Set(LABEL_TYPES.flatMap(t => [t, t + 'Lower', t + 's', t + 'sLower']));

let errors = 0;
let warnings = 0;
const error = msg => { errors++; console.error('ERROR   ' + msg); };
const warn = msg => { warnings++; console.warn('WARNING ' + msg); };

// ---------------------------------------------------------------------------------------------------------------------
// Files
// ---------------------------------------------------------------------------------------------------------------------

function walk(dir, filter, result = []) {
  for (const entry of fs.readdirSync(dir, {withFileTypes: true})) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      if (entry.name !== 'node_modules') walk(full, filter, result);
    } else if (filter(full)) {
      result.push(full);
    }
  }
  return result;
}

const rel = file => path.relative(repoDir, file).replaceAll('\\', '/');
const read = file => fs.readFileSync(file, 'utf8');

// ---------------------------------------------------------------------------------------------------------------------
// Bundles
// ---------------------------------------------------------------------------------------------------------------------

function parseProperties(file) {
  const result = new Map();
  const lines = read(file).replace(/^﻿/, '').split(/\r?\n/);
  for (let i = 0; i < lines.length; i++) {
    let line = lines[i];
    const trimmed = line.trimStart();
    if (trimmed === '' || trimmed.startsWith('#') || trimmed.startsWith('!')) continue;
    while (/(^|[^\\])(\\\\)*\\$/.test(line) && i + 1 < lines.length) {
      line = line.slice(0, -1) + lines[++i].trimStart();
    }
    const m = line.trimStart().match(/^([^=:\s]+)\s*[=:]\s*(.*)$/s);
    if (!m) {
      error(`${rel(file)}:${i + 1}: cannot parse line`);
      continue;
    }
    if (result.has(m[1])) error(`${rel(file)}:${i + 1}: duplicate key [${m[1]}]`);
    result.set(m[1], m[2]);
  }
  return result;
}

/** The argument names used by an ICU message (ignoring quoted sections). */
function placeholders(message) {
  const names = new Set();
  const unquoted = message.replaceAll("''", '').replace(/'[{}](?:[^']|'')*'/g, '');
  for (const m of unquoted.matchAll(/\{\s*([A-Za-z_]\w*)\s*[,}]/g)) names.add(m[1]);
  return names;
}

/** The syntax error of an ICU message, if any (tags are plain text, as in I18nService.t). */
function icuError(message) {
  try {
    parseIcu(message, {ignoreTag: true});
    return undefined;
  } catch (e) {
    return e.message ?? String(e);
  }
}

/** The ICU plural and select elements (with their option names) of a message, at any depth. */
function icuChoices(message) {
  const found = [];
  const walk = nodes => {
    for (const node of nodes) {
      if (node.type === IcuType.plural || node.type === IcuType.select) {
        found.push({type: node.type === IcuType.plural ? 'plural' : 'select', options: Object.keys(node.options)});
        Object.values(node.options).forEach(o => walk(o.value));
      }
    }
  };
  try { walk(parseIcu(message, {ignoreTag: true})); } catch (e) { /* reported elsewhere */ }
  return found;
}

/** Plural messages must provide the plural categories of their language; select is not allowed (use separate messages). */
function checkChoices(prefix, language, key, value) {
  const required = language === 'qps' ? ['one', 'other'] : new Intl.PluralRules(language).resolvedOptions().pluralCategories;
  for (const choice of icuChoices(value)) {
    if (choice.type === 'select') {
      error(`${prefix}_${language}: [${key}] uses a select; write separate messages instead`);
    } else {
      const missing = required.filter(c => !choice.options.includes(c));
      if (missing.length) error(`${prefix}_${language}: plural of [${key}] lacks the category(ies) ${missing.join(', ')} required by ${language}`);
    }
  }
}

function checkBundles() {
  const bundles = {};
  for (const prefix of ['ui', 'internal']) {
    bundles[prefix] = {};
    for (const file of fs.readdirSync(i18nDir).filter(f => f.startsWith(prefix + '_') && f.endsWith('.properties'))) {
      const language = file.slice(prefix.length + 1, -'.properties'.length);
      bundles[prefix][language] = parseProperties(path.join(i18nDir, file));
    }
    const en = bundles[prefix].en;
    if (!en) {
      error(`conf/i18n/${prefix}_en.properties is missing`);
      continue;
    }
    // ui messages are rendered as ICU by the Angular app; texts that need literal braces must quote them ('{').
    if (prefix === 'ui') {
      for (const [language, bundle] of Object.entries(bundles[prefix])) {
        for (const [key, value] of bundle) {
          const problem = icuError(value);
          if (problem) error(`${prefix}_${language}: [${key}] is not a valid ICU message (${problem}); quote literal braces as '{'`);
          else checkChoices(prefix, language, key, value);
        }
      }
    }
    for (const [language, bundle] of Object.entries(bundles[prefix])) {
      if (language === 'en') continue;
      for (const [key, value] of en) {
        if (!bundle.has(key)) {
          error(`${prefix}_${language}: missing key [${key}]`);
        } else {
          const expected = [...placeholders(value)].filter(p => !LABEL_PARAMS.has(p)).sort().join(',');
          const actual = [...placeholders(bundle.get(key))].filter(p => !LABEL_PARAMS.has(p)).sort().join(',');
          if (expected !== actual) error(`${prefix}_${language}: placeholders of [${key}] differ from English (expected {${expected}}, found {${actual}})`);
        }
      }
      for (const key of bundle.keys()) {
        if (!en.has(key)) error(`${prefix}_${language}: key [${key}] does not exist in English`);
      }
    }
  }
  return bundles;
}

// ---------------------------------------------------------------------------------------------------------------------
// Bundles of gitb-srv (test engine and TDL validator)
// ---------------------------------------------------------------------------------------------------------------------

/**
 * The bundles of gitb-srv are java.text.MessageFormat patterns ({0}, {1}; a doubled apostrophe for a literal one). The base
 * file (no language suffix) is the English reference and the other languages are <prefix>_<language>.properties files.
 * The jsv-messages and XMLSchemaMessages files provided by the validators are not checked.
 */
const SERVER_BUNDLES = [
  {name: 'engine', dir: path.join(repoDir, 'gitb-engine', 'src', 'main', 'resources', 'com', 'gitb', 'i18n'), prefix: 'engine-messages'},
  {name: 'tdl', dir: path.join(repoDir, 'gitb-validator-tdl', 'src', 'main', 'resources', 'com', 'gitb', 'vs', 'tdl'), prefix: 'tdl-messages'}
];

/** The argument numbers of a MessageFormat pattern (ignoring quoted sections). */
function messageFormatArguments(message) {
  const unquoted = message.replaceAll("''", '').replace(/'[{}](?:[^']|'')*'/g, '');
  return [...unquoted.matchAll(/\{\s*(\d+)\s*[,}]/g)].map(m => m[1]);
}

/** The problem of a MessageFormat pattern, if any: a single apostrophe starts a quoted section, a brace must open an argument. */
function messageFormatError(message) {
  const withoutDoubled = message.replaceAll("''", '');
  if (withoutDoubled.includes("'")) return "a single apostrophe (write '' for a literal one)";
  if (/\{(?!\s*\d+\s*[,}])/.test(withoutDoubled) || /\}/.test(withoutDoubled.replace(/\{\s*\d+\s*(,[^}]*)?\}/g, ''))) return 'a brace that is not part of a numeric argument';
  return undefined;
}

function checkServerBundle(set) {
  const bundles = {};
  if (!fs.existsSync(set.dir)) {
    error(`${rel(set.dir)} does not exist`);
    return bundles;
  }
  for (const file of fs.readdirSync(set.dir).filter(f => f === set.prefix + '.properties' || (f.startsWith(set.prefix + '_') && f.endsWith('.properties')))) {
    const language = file === set.prefix + '.properties' ? 'en' : file.slice(set.prefix.length + 1, -'.properties'.length);
    bundles[language] = parseProperties(path.join(set.dir, file));
  }
  const en = bundles.en;
  if (!en) {
    error(`${rel(set.dir)}/${set.prefix}.properties is missing`);
    return bundles;
  }
  for (const [language, bundle] of Object.entries(bundles)) {
    for (const [key, value] of bundle) {
      const problem = messageFormatError(value);
      if (problem) error(`${set.prefix}_${language}: [${key}] contains ${problem}`);
    }
    if (language === 'en') continue;
    for (const [key, value] of en) {
      if (!bundle.has(key)) {
        error(`${set.prefix}_${language}: missing key [${key}]`);
      } else {
        const expected = messageFormatArguments(value).sort().join(',');
        const actual = messageFormatArguments(bundle.get(key)).sort().join(',');
        if (expected !== actual) error(`${set.prefix}_${language}: arguments of [${key}] differ from English (expected {${expected}}, found {${actual}})`);
      }
    }
    for (const key of bundle.keys()) {
      if (!en.has(key)) error(`${set.prefix}_${language}: key [${key}] does not exist in English`);
    }
  }
  return bundles;
}

// ---------------------------------------------------------------------------------------------------------------------
// Key usage
// ---------------------------------------------------------------------------------------------------------------------

const KEY = '[a-z][A-Za-z0-9]*(?:\\.[A-Za-z0-9_]+)+';
const staticKeyPatterns = [
  new RegExp(`(['"\`])(${KEY})\\1\\s*\\|\\s*t\\b`, 'g'),                    // 'a.b' | t
  new RegExp(`(?:\\bi18n(?:Service)?\\.t(?:Rich)?|\\btranslate)\\(\\s*(['"\`])(${KEY})\\1\\s*[,)]`, 'g'),   // i18n.t('a.b'
  new RegExp(`<app-t-rich\\s[^>]*?\\bkey\\s*=\\s*(["'])(${KEY})\\1`, 'g'),                   // <app-t-rich key="a.b"
  // cond ? 'a.b' : 'c.d' (both keys of a ternary)
  new RegExp(`\\?\\s*(['"\`])(?<key>${KEY})\\1\\s*:\\s*(['"\`])${KEY}\\3`, 'g'),
  new RegExp(`\\?\\s*(['"\`])${KEY}\\1\\s*:\\s*(['"\`])(?<key>${KEY})\\2`, 'g')
];
const KEY_PREFIX = '[a-z][A-Za-z0-9]*(?:\\.[A-Za-z0-9_]+)*\\.';
const prefixPatterns = [
  new RegExp(`\\(\\s*(['"\`])(${KEY_PREFIX})\\1\\s*\\+[^)]*\\)\\s*\\|\\s*t\\b`, 'g'),   // ('a.b.' + x) | t
  new RegExp(`(?:\\bi18n(?:Service)?\\.t|\\btranslate)\\(\\s*(['"\`])(${KEY_PREFIX})\\1\\s*\\+`, 'g'),      // i18n.t('a.b.' + x
  new RegExp(`\\breturn\\s+(['"\`])(${KEY_PREFIX})\\1\\s*\\+`, 'g'),                                         // return 'a.b.' + x (key builders)
  new RegExp(`\\btranslationIfPresent\\(\\s*(['"\`])(${KEY_PREFIX})\\1\\s*\\+`, 'g')                         // translationIfPresent('a.b.' + x
];

function lineOf(text, index) {
  let line = 1;
  for (let i = 0; i < index; i++) if (text.charCodeAt(i) === 10) line++;
  return line;
}

function checkKeyUsage(enUi) {
  const sources = walk(appDir, f => /\.(html|ts)$/.test(f) && !f.endsWith('.spec.ts'));
  const used = new Set();
  const prefixes = new Set();
  for (const file of sources) {
    const text = read(file);
    for (const pattern of staticKeyPatterns) {
      for (const m of text.matchAll(pattern)) {
        const key = m.groups?.key ?? m[2];
        used.add(key);
        if (enUi && !enUi.has(key)) error(`${rel(file)}:${lineOf(text, m.index)}: key [${key}] is not defined in ui_en`);
      }
    }
    for (const pattern of prefixPatterns) {
      for (const m of text.matchAll(pattern)) prefixes.add(m[2]);
    }
  }
  if (!enUi) return;
  // Server-side usage (error keys, report keys) and any other literal reference.
  const corpusFiles = [
    ...walk(path.join(gitbUiDir, 'app'), f => /\.(scala|java|html)$/.test(f)),
    ...walk(path.join(repoDir, 'gitb-reports', 'src'), f => /\.(ftl|java)$/.test(f))
  ];
  const corpus = [...sources, ...corpusFiles].map(read).join('\n');
  for (const key of enUi.keys()) {
    if (used.has(key) || [...prefixes].some(p => key.startsWith(p))) continue;
    if (!corpus.includes(`'${key}'`) && !corpus.includes(`"${key}"`)) warn(`ui_en: key [${key}] is not referenced`);
  }
}

// ---------------------------------------------------------------------------------------------------------------------
// Untranslated literals
// ---------------------------------------------------------------------------------------------------------------------

const hasWords = s => /[A-Za-z]{2}/.test(s);
const ignoredLine = (text, index) => {
  const start = text.lastIndexOf('\n', index) + 1;
  const end = text.indexOf('\n', index);
  return text.slice(start, end === -1 ? undefined : end).includes('i18n-ignore');
};

function htmlLiterals(file) {
  const raw = read(file);
  // Blank out (preserving offsets) the parts that are never user-visible text.
  const blank = m => m.replace(/[^\n]/g, ' ');
  const text = raw
    .replace(/<!--[\s\S]*?-->/g, blank)
    .replace(/<script[\s\S]*?<\/script>/g, blank)
    .replace(/<style[\s\S]*?<\/style>/g, blank);
  const found = [];
  const add = (index, value) => {
    if (!ignoredLine(raw, index)) found.push({line: lineOf(raw, index), text: value.trim().replace(/\s+/g, ' ').slice(0, 90)});
  };

  // 1. Text nodes.
  const withoutControlFlow = text
    .replace(/@(?:else\s+if|if|for|switch|case|default|empty|else|defer|placeholder|loading|error)\b[^{]*\{/g, blank)
    .replace(/@let\b[^;]*;/g, blank);
  for (const m of withoutControlFlow.matchAll(/>([^<>]+)(?=<)/g)) {
    const node = m[1].replace(/\{\{[\s\S]*?\}\}/g, ' ').replace(/&[a-z#0-9]+;/gi, ' ').replace(/[{}]/g, ' ');
    if (hasWords(node)) add(m.index + 1, node);
  }
  // 2. Text-carrying attributes with a literal value, and bound attributes that are a single string literal.
  const attrNames = 'placeholder|title|alt|aria-label|label|tbTooltip|ngbTooltip|data-title|tooltip';
  for (const m of text.matchAll(new RegExp(`(?<![\\w\\[\\-])(?:${attrNames})\\s*=\\s*"([^"]*)"`, 'g'))) {
    const value = m[1].replace(/\{\{[\s\S]*?\}\}/g, ' ');
    if (hasWords(value)) add(m.index, value);
  }
  for (const m of text.matchAll(new RegExp(`\\[(?:${attrNames})\\]\\s*=\\s*"\\s*'([^']*)'\\s*"`, 'g'))) {
    if (hasWords(m[1])) add(m.index, m[1]);
  }
  // 3. String literals inside interpolations, e.g. {{ x ? 'Yes' : 'No' }}.
  for (const m of text.matchAll(/\{\{([\s\S]*?)\}\}/g)) {
    for (const s of m[1].matchAll(/'([^']*)'|"([^"]*)"/g)) {
      const value = s[1] ?? s[2];
      if (/[A-Za-z]{3}/.test(value) && /(\s|^[A-Z])/.test(value) && !/^[a-z]+(\.[A-Za-z0-9_]+)+$/.test(value) && !/\|\s*t\b/.test(m[1])) add(m.index, value);
    }
  }
  return found;
}

const TS_SINKS = /\b(?:popupService\.(?:success|warning|info|error)|confirmed|confirmedDangerous|confirmedLongText|applyError|addAlertError|addAlertInfo|addAlertWarning|addAlertSuccess)\(\s*(?:[^'"`()]*\+\s*)?(['"`])((?:(?!\1)[^\\\n]|\\.)*[A-Za-z]{2}(?:(?!\1)[^\\\n]|\\.)*)\1/g;
// validation.invalid(fieldId, text): the text is the second argument, the first one is the id of the form field.
const TS_INVALID = /\.invalid\(\s*[^,()]+,\s*(['"`])((?:(?!\1)[^\\n]|\.)*[A-Za-z]{2}(?:(?!\1)[^\\n]|\.)*)\1/g;
const TS_PROPS = /\b(?:title|label|tooltip|text|message|placeholder|header|description|hint|caption)\s*:\s*(['"`])([A-Z](?:(?!\1)[^\\\n]|\\.)*[a-z](?:(?!\1)[^\\\n]|\\.)*)\1/g;

function tsLiterals(file) {
  const raw = read(file);
  const found = [];
  const add = (index, value) => {
    if (!ignoredLine(raw, index)) found.push({line: lineOf(raw, index), text: value.trim().replace(/\s+/g, ' ').slice(0, 90)});
  };
  for (const m of raw.matchAll(TS_SINKS)) add(m.index, m[2]);
  for (const m of raw.matchAll(TS_INVALID)) add(m.index, m[2]);
  for (const m of raw.matchAll(TS_PROPS)) add(m.index, m[2]);
  return found;
}

function checkLiterals() {
  const results = [];
  for (const file of walk(appDir, f => f.endsWith('.html'))) {
    const found = htmlLiterals(file);
    if (found.length) results.push({file, found});
  }
  for (const file of walk(appDir, f => f.endsWith('.ts') && !f.endsWith('.spec.ts'))) {
    const found = tsLiterals(file);
    if (found.length) results.push({file, found});
  }
  results.sort((a, b) => b.found.length - a.found.length);
  const total = results.reduce((n, r) => n + r.found.length, 0);
  const htmlTotal = results.filter(r => r.file.endsWith('.html')).reduce((n, r) => n + r.found.length, 0);
  console.log(`\nUntranslated literals: ${total} in ${results.length} files (templates: ${htmlTotal}, TypeScript: ${total - htmlTotal})`);
  for (const r of results) {
    if (listFiles) {
      for (const f of r.found) console.log(`  ${rel(r.file)}:${f.line}: ${f.text}`);
    } else {
      console.log(`  ${String(r.found.length).padStart(4)}  ${rel(r.file)}`);
    }
  }
  if (strict && total > 0) error(`${total} untranslated literals remain`);
}

// ---------------------------------------------------------------------------------------------------------------------

if (!literalsOnly) {
  const bundles = checkBundles();
  // Keys of work-in-progress fragments (not yet merged into ui_en) count as defined.
  let enUi = bundles.ui?.en;
  const extraFiles = process.argv.filter(a => a.startsWith('--extra=')).map(a => a.slice('--extra='.length));
  if (enUi && extraFiles.length > 0) {
    enUi = new Map(enUi);
    for (const file of extraFiles) {
      for (const [key, value] of parseProperties(file)) {
        if (enUi.has(key)) error(`${file}: key [${key}] is already defined`);
        enUi.set(key, value);
      }
    }
  }
  checkKeyUsage(enUi);
  console.log(`Bundles: ui [${Object.keys(bundles.ui).sort().join(', ')}], internal [${Object.keys(bundles.internal).sort().join(', ')}]`);
  for (const set of SERVER_BUNDLES) {
    const found = checkServerBundle(set);
    console.log(`Bundles: ${set.name} [${['en', ...Object.keys(found).filter(l => l !== 'en').sort()].join(', ')}]`);
  }
}
checkLiterals();
console.log(`\n${errors} error(s), ${warnings} warning(s)`);
process.exit(errors > 0 ? 1 : 0);
