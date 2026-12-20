// Says which checks a change needs from the files it touches, so a pull request of only translations skips the long app builds.

const { execFileSync } = require("child_process");
const fs = require("fs");

// Every check this script can ask for, with the words the summary uses for it.
const checks = {
  android: "Android and TV apps",
  desktop: "Desktop app",
  ios: "iPhone code",
  strings: "Strings",
  rust: "Rust parts",
  workflows: "Workflows",
  format: "Kotlin format",
};

const apps = ["android", "desktop", "ios"];
const everything = Object.keys(checks);

// The checks one file needs. A file no rule knows asks for everything, so nothing new slips through unchecked.
function checksOf(file) {
  const under = (folder) => file.startsWith(folder);
  if (under(".github/workflows/")) return file.endsWith("/checks.yml") ? everything : ["workflows"];
  // The shared setup step is part of every build.
  if (under(".github/actions/")) return everything;
  if (under(".github/")) return [];
  if (under("scripts/ci/")) return everything;
  if (under("scripts/")) return [];
  if (/^(gradle\/|gradlew|settings\.gradle\.kts$|gradle\.properties$|build\.gradle\.kts$)/.test(file)) return everything;
  if (under("app/shared/src/commonMain/composeResources/values")) return ["strings"];
  if (under("app/shared/src/commonMain/")) return [...apps, "format"];
  if (under("app/shared/src/jvmSharedMain/")) return ["android", "desktop", "format"];
  if (under("app/shared/src/androidMain/") || under("app/android/") || under("app/tv/")) return ["android", "format"];
  if (under("app/shared/src/jvmMain/")) return ["desktop", "format"];
  if (under("app/shared/src/iosMain/")) return ["ios", "format"];
  if (under("app/shared/")) return [...apps, "format"];
  if (under("app/avif/")) return ["android", "rust"];
  if (/^app\/desktop\/(launcher|webhelper|debugjava)\//.test(file)) return ["rust"];
  if (under("app/desktop/")) return ["desktop", "format"];
  if (under("iosApp/")) return ["ios"];
  // Sync lives in its own repo, kept here as a submodule. A new commit of it changes the code the apps build.
  if (file === "sync" || under("sync/")) return apps;
  if (/^[^/]+\.(md|yaml)$/.test(file) || file === "LICENSE" || file === ".gitattributes" || file === ".gitignore") return [];
  return everything;
}

// The names of the English strings with their kind, such as "string app_name", from the text of the file.
function stringNames(text) {
  return new Set([...text.matchAll(/<(string|plurals)\b[^>]*\bname="([^"]*)"/g)].map((match) => `${match[1]} ${match[2]}`));
}

// The English strings file at a commit, or empty when it was not there.
function englishAt(commit) {
  try {
    return execFileSync("git", ["show", `${commit}:app/shared/src/commonMain/composeResources/values/strings.xml`], {
      encoding: "utf8",
      maxBuffer: 64 * 1024 * 1024,
    });
  } catch {
    return "";
  }
}

// The checks for a whole change, with the files that asked for each. When a string the code may use was taken away or renamed, the apps are built too, since that breaks the code.
function plan(files, base, head) {
  const wanted = new Map(everything.map((name) => [name, []]));
  for (const file of files) for (const name of checksOf(file)) wanted.get(name).push(file);
  if (files.includes("app/shared/src/commonMain/composeResources/values/strings.xml") && base && head) {
    const after = stringNames(englishAt(head));
    const gone = [...stringNames(englishAt(base))].filter((name) => !after.has(name));
    if (gone.length > 0) for (const name of apps) wanted.get(name).push(`strings removed: ${gone.slice(0, 5).join(", ")}`);
  }
  return wanted;
}

function changedFiles(base, head) {
  const out = execFileSync("git", ["diff", "--name-only", "--no-renames", base, head], { encoding: "utf8" });
  return out.split("\n").map((line) => line.trim()).filter(Boolean);
}

function main() {
  const [base, head] = [process.env.BASE_SHA, process.env.HEAD_SHA || "HEAD"];
  const all = process.env.RUN_ALL === "true" || !base;
  const files = all ? [] : changedFiles(base, head);
  const wanted = all ? new Map(everything.map((name) => [name, ["a full run"]])) : plan(files, base, head);
  const lines = [];
  for (const [name, why] of wanted) {
    const run = why.length > 0;
    lines.push(`${name}=${run}`);
    console.log(`${run ? "run " : "skip"} ${checks[name]}${run ? ` (${why[0]}${why.length > 1 ? ` and ${why.length - 1} more` : ""})` : ""}`);
  }
  if (process.env.GITHUB_OUTPUT) fs.appendFileSync(process.env.GITHUB_OUTPUT, lines.join("\n") + "\n");
  if (process.env.GITHUB_STEP_SUMMARY) {
    const rows = [...wanted].map(([name, why]) => `| ${checks[name]} | ${why.length > 0 ? "runs" : "skipped"} | ${why.length > 0 ? why.slice(0, 3).join("<br>") : ""} |`);
    const head = all ? "Every check runs." : `${files.length} files changed.`;
    fs.appendFileSync(process.env.GITHUB_STEP_SUMMARY, `### What this change needs\n\n${head}\n\n| Check | | Because of |\n| --- | --- | --- |\n${rows.join("\n")}\n`);
  }
}

if (require.main === module) main();

module.exports = { checks, checksOf };
