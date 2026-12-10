// Checks the strings files of the app: sound XML, and translations that match the English names, placeholders and plurals. Errors fail the check, warnings only show.

const fs = require("fs");
const path = require("path");

const root = path.join(__dirname, "..", "..");
const resources = path.join(root, "app", "shared", "src", "commonMain", "composeResources");
const quantities = new Set(["zero", "one", "two", "few", "many", "other"]);
const onGitHub = !!process.env.GITHUB_ACTIONS;

let errors = 0;
let warnings = 0;

function report(kind, file, line, message) {
  const where = path.relative(root, file).split(path.sep).join("/");
  if (kind === "error") errors++;
  else warnings++;
  if (onGitHub) console.log(`::${kind} file=${where},line=${line}::${message}`);
  else console.log(`${kind}: ${where}:${line} ${message}`);
}

// The line a place in the text is on, counted from 1.
function lineAt(text, index) {
  let line = 1;
  for (let i = 0; i < index; i++) if (text.charCodeAt(i) === 10) line++;
  return line;
}

// Walks the tags in order and says where they do not close in the right order, and where an & is not a known entity.
function checkXml(file, text) {
  const tag = /<!--[\s\S]*?-->|<\?[\s\S]*?\?>|<!\[CDATA\[[\s\S]*?\]\]>|<(\/?)([A-Za-z][\w.-]*)([^>]*?)(\/?)>/g;
  const open = [];
  let match;
  let ok = true;
  while ((match = tag.exec(text)) !== null) {
    const [whole, closing, name, , selfClosing] = match;
    if (!name || whole.startsWith("<!--") || whole.startsWith("<?") || whole.startsWith("<![CDATA[")) continue;
    if (selfClosing) continue;
    if (!closing) {
      open.push({ name, at: match.index });
      continue;
    }
    const last = open.pop();
    if (!last || last.name !== name) {
      report("error", file, lineAt(text, match.index), `</${name}> closes ${last ? `<${last.name}>` : "nothing"}`);
      ok = false;
      if (last) open.push(last);
    }
  }
  for (const left of open) {
    report("error", file, lineAt(text, left.at), `<${left.name}> is never closed`);
    ok = false;
  }
  const outside = text.replace(/<!--[\s\S]*?-->|<!\[CDATA\[[\s\S]*?\]\]>/g, (part) => " ".repeat(part.length));
  const amp = /&(?!(amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)/g;
  while ((match = amp.exec(outside)) !== null) {
    report("error", file, lineAt(text, match.index), "a bare & must be written &amp;");
    ok = false;
  }
  if (!/^\s*(<\?xml[^>]*\?>\s*)?<resources[\s>]/.test(text.replace(/^﻿/, ""))) {
    report("error", file, 1, "the file must hold one <resources> element");
    ok = false;
  }
  return ok;
}

// The placeholders a text uses, such as %1$s and %2$d, as one sorted line. A doubled %% is plain text.
function placeholders(value) {
  const found = new Set();
  const pattern = /%%|%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?([a-zA-Z])/g;
  let match;
  while ((match = pattern.exec(value)) !== null) {
    if (match[0] === "%%") continue;
    found.add(`%${match[1] ?? ""}${match[3]}`);
  }
  return [...found].sort().join(" ");
}

// Every string and plural of one file, by name, with the line each starts on.
function readEntries(file, text) {
  const entries = new Map();
  const pattern = /<(string|plurals)\b([^>]*)>([\s\S]*?)<\/\1>/g;
  let match;
  while ((match = pattern.exec(text)) !== null) {
    const [, kind, attributes, body] = match;
    const line = lineAt(text, match.index);
    const name = /\bname="([^"]*)"/.exec(attributes)?.[1];
    if (!name) {
      report("error", file, line, `a <${kind}> has no name`);
      continue;
    }
    if (entries.has(name)) {
      report("error", file, line, `${name} is written twice, first on line ${entries.get(name).line}`);
      continue;
    }
    const fixed = /\btranslatable="false"/.test(attributes);
    const entry = { kind, line, fixed, value: body, items: new Map() };
    if (kind === "plurals") {
      const item = /<item\b[^>]*\bquantity="([^"]*)"[^>]*>([\s\S]*?)<\/item>/g;
      let part;
      while ((part = item.exec(body)) !== null) {
        const itemLine = lineAt(text, match.index + match[0].indexOf(part[0]));
        if (!quantities.has(part[1])) report("error", file, itemLine, `${name} has an unknown quantity "${part[1]}"`);
        else if (entry.items.has(part[1])) report("error", file, itemLine, `${name} has the quantity ${part[1]} twice`);
        entry.items.set(part[1], { value: part[2], line: itemLine });
      }
      if (!entry.items.has("other")) report("error", file, line, `${name} needs an "other" item, which every language uses`);
    } else if (body.trim() === "") {
      report("warning", file, line, `${name} is empty`);
    }
    entries.set(name, entry);
  }
  return entries;
}

function main() {
  const folders = fs
    .readdirSync(resources)
    .filter((name) => name === "values" || name.startsWith("values-"))
    .filter((name) => fs.existsSync(path.join(resources, name, "strings.xml")));
  if (!folders.includes("values")) {
    console.log("No English strings file was found.");
    process.exit(1);
  }
  const read = (folder) => {
    const file = path.join(resources, folder, "strings.xml");
    const text = fs.readFileSync(file, "utf8");
    return { file, text, sound: checkXml(file, text) };
  };
  const english = read("values");
  const base = readEntries(english.file, english.text);
  for (const folder of folders.filter((name) => name !== "values").sort()) {
    const language = read(folder);
    const entries = readEntries(language.file, language.text);
    let missing = 0;
    for (const [name, entry] of entries) {
      const source = base.get(name);
      if (!source) {
        report("warning", language.file, entry.line, `${name} is not in the English file anymore, so it can go`);
        continue;
      }
      if (source.fixed) {
        report("error", language.file, entry.line, `${name} is marked not to be translated`);
        continue;
      }
      if (source.kind !== entry.kind) {
        report("error", language.file, entry.line, `${name} is a ${entry.kind} here but a ${source.kind} in English`);
        continue;
      }
      if (entry.kind === "string") {
        const want = placeholders(source.value);
        const have = placeholders(entry.value);
        if (want !== have) {
          report("error", language.file, entry.line, `${name} uses ${have || "no placeholders"} but English uses ${want || "none"}`);
        }
      } else {
        // A language may leave the number out of a form, as some say "one" in words, but may never use a value English does not give.
        const allowed = new Set(placeholders(source.items.get("other")?.value ?? "").split(" ").filter(Boolean));
        for (const [quantity, item] of entry.items) {
          for (const used of placeholders(item.value).split(" ").filter(Boolean)) {
            if (!allowed.has(used)) report("error", language.file, item.line, `${name} (${quantity}) uses ${used}, which English does not give`);
          }
        }
      }
    }
    for (const [name, source] of base) if (!source.fixed && !entries.has(name)) missing++;
    const done = base.size - [...base.values()].filter((entry) => entry.fixed).length;
    console.log(`${folder}: ${done - missing} of ${done} translated`);
  }
  console.log(`${errors} errors, ${warnings} warnings`);
  if (process.env.GITHUB_STEP_SUMMARY) {
    fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, `### Strings\n\n${errors} errors, ${warnings} warnings in ${folders.length} files.\n`);
  }
  process.exit(errors > 0 ? 1 : 0);
}

main();
