// The nightly debug builds, kept on the releases of their own repo so the release app never sees them.
const fs = require("fs");
const { compareVersions, notesSince } = require("./release-assets.js");

const nightlyRepo = { owner: "Sumizuri", repo: "nightly" };
// How many nightlies stay, so a tester can go back a few days.
const keep = 5;
const builtFrom = /Built from \S+@([0-9a-f]{40})/;

// The commit the newest nightly was built from, or null when there is none.
async function lastCommit(github) {
  const releases = await github.rest.repos.listReleases({ ...nightlyRepo, per_page: 1 });
  const match = releases.data[0]?.body?.match(builtFrom);
  return match ? match[1] : null;
}

// The newest release that is shown to everyone, or 0.0.0 when there is none.
async function newestRelease(github, owner, repo) {
  const releases = await github.paginate(github.rest.repos.listReleases, { owner, repo, per_page: 100 });
  const shown = releases.filter((release) => !release.draft && !release.prerelease).map((release) => release.tag_name);
  return shown.sort(compareVersions).at(-1) || "0.0.0";
}

// The pull requests still open, leaving out drafts, Dependabot updates and the one just merged, which can show as open for a moment.
async function openPulls(github, owner, repo, merged) {
  const just = /^Merge pull request #(\d+)/.exec(merged || "")?.[1];
  const pulls = await github.paginate(github.rest.pulls.list, { owner, repo, state: "open", per_page: 100 });
  return pulls.filter((pull) => !pull.draft && pull.user?.login !== "dependabot[bot]" && String(pull.number) !== just);
}

// Decides whether to build and with which version. A nightly is the next version after the newest release, such as 0.5.7-nightly.42, so it always counts as newer than that release, and the number of the run keeps nightlies in order.
async function pick({ github, core, owner, repo, sha, run, force, merged }) {
  const last = await lastCommit(github);
  if (last === sha && !force) {
    core.info(`Main is still at ${sha.slice(0, 7)}, the commit of the last nightly, so there is nothing to build`);
    return { build: false };
  }
  // A row of merges makes one nightly, built once the last open pull request is in. A run by hand builds anyway, to test while pull requests are open.
  if (!force) {
    const open = await openPulls(github, owner, repo, merged);
    if (open.length > 0) {
      core.info(`Waiting for ${open.length} open pull requests first: ${open.map((pull) => "#" + pull.number).join(", ")}`);
      return { build: false };
    }
  }
  const newest = await newestRelease(github, owner, repo);
  const [major, minor, patch] = newest.split("-")[0].split(".").map((part) => parseInt(part, 10) || 0);
  const version = `${major}.${minor}.${patch + 1}-nightly.${run}`;
  // Android only installs a build over one with a lower number, and the release apps stay far below this one.
  const code = 1000000000 + run;
  core.info(`Building ${version} from ${sha.slice(0, 7)}, the last nightly was from ${last ? last.slice(0, 7) : "nothing"}`);
  return { build: true, version, code, last };
}

// Puts the files on a new release of the nightly repo, marked as its latest, and removes the oldest ones past the few that stay.
async function publish({ github, core, owner, repo, sha, version, last }) {
  // The changes since the last nightly, or for the first one since the newest release.
  const since = last || (await newestRelease(github, owner, repo));
  const heading = last ? "Since the last nightly" : `Since ${since}`;
  let changes = "";
  try {
    changes = since === "0.0.0" ? "" : notesSince(since);
  } catch {
    changes = "";
  }
  const body = [
    "A debug build of main, made after pull requests are merged and none are left open. It installs as its own app beside the release one and updates only from here.",
    changes ? `## ${heading}\n\n${changes.replace(/^## /gm, "### ")}` : "",
    `Built from ${owner}/${repo}@${sha}`,
  ].filter(Boolean).join("\n\n");
  const made = await github.rest.repos.createRelease({
    ...nightlyRepo,
    tag_name: version,
    name: `Nightly ${version}`,
    body,
    make_latest: "true",
  });
  for (const name of fs.readdirSync(".").filter((file) => file.startsWith("Sumizuri-"))) {
    await github.rest.repos.uploadReleaseAsset({
      ...nightlyRepo,
      release_id: made.data.id,
      name,
      data: fs.readFileSync(name),
      headers: { "content-type": "application/octet-stream", "content-length": fs.statSync(name).size },
    });
    core.info(`${name} is on ${made.data.html_url}`);
  }
  const all = await github.paginate(github.rest.repos.listReleases, { ...nightlyRepo, per_page: 100 });
  const old = all.sort((a, b) => compareVersions(b.tag_name, a.tag_name)).slice(keep);
  for (const release of old) {
    await github.rest.repos.deleteRelease({ ...nightlyRepo, release_id: release.id });
    await github.rest.git.deleteRef({ ...nightlyRepo, ref: `tags/${release.tag_name}` }).catch(() => {});
    core.info(`Removed the old nightly ${release.tag_name}`);
  }
}

module.exports = { pick, publish };
