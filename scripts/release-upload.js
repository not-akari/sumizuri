// Puts files on the GitHub release of a tag from a build outside GitHub, such as Codemagic, and replaces a file of the same name.
const fs = require("fs");

const token = process.env.GITHUB_TOKEN;
const repo = process.env.GITHUB_REPO || "not-akari/sumizuri";
const [tag, ...files] = process.argv.slice(2);
if (!token) throw new Error("GITHUB_TOKEN is missing");
if (!tag || files.length === 0) throw new Error("usage: node release-upload.js <tag> <file>...");

const headers = { authorization: `Bearer ${token}`, accept: "application/vnd.github+json", "x-github-api-version": "2022-11-28" };

async function call(url, init = {}) {
  const response = await fetch(url, { ...init, headers: { ...headers, ...init.headers } });
  if (!response.ok) throw new Error(`${init.method || "GET"} ${url} gave ${response.status}: ${await response.text()}`);
  return response.status === 204 ? null : response.json();
}

async function main() {
  // Drafts only show in the list, not by tag, so the list is read.
  let release = null;
  for (let page = 1; !release; page++) {
    const releases = await call(`https://api.github.com/repos/${repo}/releases?per_page=100&page=${page}`);
    if (releases.length === 0) throw new Error(`there is no release for ${tag}`);
    release = releases.find((item) => item.tag_name === tag) || null;
  }
  const assets = await call(`https://api.github.com/repos/${repo}/releases/${release.id}/assets?per_page=100`);
  for (const file of files) {
    const name = file.split("/").pop();
    const old = assets.find((asset) => asset.name === name);
    if (old) await call(`https://api.github.com/repos/${repo}/releases/assets/${old.id}`, { method: "DELETE" });
    const data = fs.readFileSync(file);
    await call(`https://uploads.github.com/repos/${repo}/releases/${release.id}/assets?name=${encodeURIComponent(name)}`, {
      method: "POST",
      headers: { "content-type": "application/octet-stream", "content-length": String(data.length) },
      body: data,
    });
    console.log(`${name} is on the release ${tag}`);
  }
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
