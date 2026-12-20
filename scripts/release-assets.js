// Starts a release, puts its files straight on its GitHub release so they never count against the storage of artifacts, and shows it when they are all there.
const fs = require("fs");
const { execFileSync } = require("child_process");

// Versions such as 0.5.7 or 0.6.0-beta.1, compared the way the app compares them, so a test version comes before the version it leads to.
function parts(version) {
  const [main, test] = version.replace(/^v/, "").split(/-(.*)/s);
  return { main: main.split(".").map((part) => parseInt(part, 10) || 0), test: test || null };
}

function compareVersions(a, b) {
  const x = parts(a);
  const y = parts(b);
  for (let i = 0; i < Math.max(x.main.length, y.main.length); i++) {
    const diff = (x.main[i] || 0) - (y.main[i] || 0);
    if (diff !== 0) return diff;
  }
  if (!x.test || !y.test) return (x.test ? -1 : 0) + (y.test ? 1 : 0);
  const left = x.test.split(/[.-]/);
  const right = y.test.split(/[.-]/);
  for (let i = 0; i < Math.max(left.length, right.length); i++) {
    if (left[i] === undefined) return -1;
    if (right[i] === undefined) return 1;
    const both = /^\d+$/.test(left[i]) && /^\d+$/.test(right[i]);
    const diff = both ? Number(left[i]) - Number(right[i]) : left[i].localeCompare(right[i]);
    if (diff !== 0) return diff;
  }
  return 0;
}

// The groups of the notes, by the kind each commit title starts with. Titles without a kind go under Other.
const groups = [
  ["New", ["New"]],
  ["Fixes", ["Fix"]],
  ["Changes", ["Change"]],
  ["Faster", ["Speed"]],
  ["Text and translations", ["Text"]],
  ["Behind the scenes", ["Clean", "Build", "Docs"]],
];

// The notes of a release, from the titles of the commits on main since the last release. A merged pull request counts once, by its own title, and the commits inside it are left out.
function notesSince(previous) {
  const range = previous ? [`${previous}..HEAD`] : ["HEAD"];
  const log = execFileSync("git", ["log", "--first-parent", "--format=%s%x1f%b%x1e", ...range], { encoding: "utf8" });
  const titles = log
    .split("\x1e")
    .map((entry) => entry.trim())
    .filter(Boolean)
    .map((entry) => {
      const [subject, body = ""] = entry.split("\x1f");
      const merge = subject.match(/^Merge pull request #(\d+)/);
      if (!merge) return subject.trim();
      const title = body.trim().split("\n")[0].trim() || subject;
      return `${title} (#${merge[1]})`;
    });
  const sorted = new Map([...groups.map(([name]) => [name, []]), ["Other", []]]);
  for (const title of titles) {
    const kind = title.match(/^(\w+):\s*(.*)$/);
    const group = kind && groups.find(([, kinds]) => kinds.includes(kind[1]));
    if (group) sorted.get(group[0]).push(kind[2]);
    else sorted.get("Other").push(title);
  }
  const sections = [...sorted].filter(([, lines]) => lines.length > 0).map(([name, lines]) => `## ${name}\n\n${lines.map((line) => `- ${line}`).join("\n")}`);
  return sections.join("\n\n") || "Small changes.";
}

// Checks the version asked for, makes its tag on the commit of the run and a draft release with notes, and gives the id of the draft.
async function start({ github, core, owner, repo, sha, ref, version }) {
  version = version.trim().replace(/^v/, "");
  if (ref !== "refs/heads/main") throw new Error(`A release is made from main, and this run is on ${ref}`);
  if (!/^\d+\.\d+\.\d+(-[0-9A-Za-z.-]+)?$/.test(version)) throw new Error(`${version} is not a version such as 0.5.7 or 0.6.0-beta.1`);
  const releases = await github.paginate(github.rest.repos.listReleases, { owner, repo, per_page: 100 });
  if (releases.some((release) => release.tag_name === version)) throw new Error(`There is already a release of ${version}`);
  const shown = releases.filter((release) => !release.draft).map((release) => release.tag_name);
  const last = shown.sort(compareVersions).at(-1);
  if (last && compareVersions(version, last) <= 0) throw new Error(`${version} is not newer than ${last}, the newest release`);
  const notes = notesSince(last);
  await github.rest.git.createRef({ owner, repo, ref: `refs/tags/${version}`, sha });
  const made = await github.rest.repos.createRelease({
    owner,
    repo,
    tag_name: version,
    name: version,
    body: notes,
    draft: true,
    prerelease: version.includes("-"),
  });
  core.summary.addHeading(`Release ${version}`, 3).addRaw(`Since ${last || "the start"}.\n\n${notes}\n`);
  await core.summary.write();
  return made.data.id;
}

// Finds the release of a tag, drafts too, or makes it as a draft, and gives its id.
async function draft({ github, owner, repo, tag }) {
  const releases = await github.paginate(github.rest.repos.listReleases, { owner, repo, per_page: 100 });
  const found = releases.find((release) => release.tag_name === tag);
  if (found) return found.id;
  const made = await github.rest.repos.createRelease({ owner, repo, tag_name: tag, name: tag, draft: true });
  return made.data.id;
}

// Uploads the files in the work folder that start with the prefix, and replaces a file of the same name left by an earlier try.
async function upload({ github, owner, repo, id, prefix }) {
  const files = fs.readdirSync(".").filter((name) => name.startsWith(prefix) && fs.statSync(name).isFile());
  if (files.length === 0) throw new Error(`there are no files that start with ${prefix}`);
  const assets = await github.paginate(github.rest.repos.listReleaseAssets, { owner, repo, release_id: id, per_page: 100 });
  for (const name of files) {
    const old = assets.find((asset) => asset.name === name);
    if (old) await github.rest.repos.deleteReleaseAsset({ owner, repo, asset_id: old.id });
    await github.rest.repos.uploadReleaseAsset({
      owner,
      repo,
      release_id: id,
      name,
      data: fs.readFileSync(name),
      headers: { "content-type": "application/octet-stream", "content-length": fs.statSync(name).size },
    });
    console.log(`${name} is on the release of ${owner}/${repo}`);
  }
}

// Shows the release to everyone once every file is on it. A test version is shown without becoming the latest release.
async function publish({ github, owner, repo, id }) {
  const { data } = await github.rest.repos.getRelease({ owner, repo, release_id: id });
  await github.rest.repos.updateRelease({ owner, repo, release_id: id, draft: false, make_latest: data.prerelease ? "false" : "true" });
}

module.exports = { compareVersions, notesSince, start, draft, upload, publish };
