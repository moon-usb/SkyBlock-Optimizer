"use strict";
const $ = selector => document.querySelector(selector);
const $$ = selector => Array.from(document.querySelectorAll(selector));
const shots = {
  shards: ["Abyssal Lanternfish purchase and fusion prices", "In this example, fusing saves ", "19.85k coins", "."],
  echoes: ["Goldolot targets Coralot and Sepialot", "Goldolot can boost ", "two active ranks", "."],
  runs: ["Hawk and Solar in a sample saved run list", "Two sample grinds from ", "Shard Profits", " by FrostingShadow."],
};

function picture(name) {
  const path = "docs/images/" + name + ".png";
  return window.offlineImages?.[path] || path;
}

for (const button of $$(".chooser button")) {
  button.addEventListener("click", () => {
    const name = button.dataset.shot;
    const [alt, prefix, bold, suffix] = shots[name];
    for (const other of $$(".chooser button")) other.setAttribute("aria-pressed", String(other === button));
    $("#sample").src = picture(name);
    $("#sample").alt = alt;
    const strong = document.createElement("strong");
    strong.textContent = bold;
    $("#caption").replaceChildren(prefix, strong, suffix);
  });
}
$(".shot").onclick = () => {
  $("#large").src = $("#sample").src;
  $("#large").alt = $("#sample").alt;
  $("dialog").showModal();
};
$("#close").onclick = () => $("dialog").close();
$("dialog").onclick = event => {
  if (event.target === $("dialog")) $("dialog").close();
};

// Never use a free-form URL fragment to fetch files. Only this catalogue is browsable.
const client = [
  "PublicClient", "PublicScreen", "PublicTasks", "PublicTools", "SkyInk",
  "ShardGuide", "ShardFocus", "ShardPlanner", "ShardGrinds", "ShardProfitFiles", "Attribute",
  "ForgeBoard", "Workshop", "BazaarClient", "Core", "BurnPlan", "InfernoAuction",
  "LootValuation", "MinionTerm", "Procurement", "StoragePlan", "SulphuricCoal",
  "Bestiary", "BestiaryMenus", "FieldNotes", "HuntWindow", "HuntFishing", "MenuReading",
  "Fishing", "FishingBook", "TrophyMap", "TrophySpot", "TrophySurface", "TrophySurvey"
];
const tests = ["PublicChecks", "PublicMarketCheck"];
const names = client.concat(tests);
const filePath = name =>
  "src/" + (tests.includes(name) ? "test" : "main") + "/java/dev/skyblockoptimizer/" + name + ".java";

const pages = location.hostname.match(/^([a-z0-9-]+)\.github\.io$/i);
const repo = pages && location.pathname.split("/")[1];
const repository = pages && /^[a-z0-9_.-]+$/i.test(repo)
  ? "https://github.com/" + pages[1] + "/" + repo : "";
if (repository) {
  $(".repo").href = repository;
  $(".repo").hidden = false;
}

let current = "";
let pending = 0;
const cache = new Map();

function filterFiles() {
  const q = $("#search").value.trim().toLowerCase();
  const links = names.filter(name => (name + ".java").toLowerCase().includes(q)).map(name => {
    const item = document.createElement("a");
    item.href = "#file/" + name;
    item.textContent = name + ".java";
    if (name === current) item.setAttribute("aria-current", "true");
    return item;
  });
  $("#files").replaceChildren(...(links.length ? links : ["No matching file."]));
  $("#files").scrollTop = 0;
}
$("#search").oninput = filterFiles;
$("#search").onkeydown = event => {
  if (event.key === "Enter") $("#files a")?.click();
  if (event.key === "Escape") {
    $("#search").value = "";
    filterFiles();
  }
};

// Highlight tokens using text nodes so Java string literals stay inert.
const token = /\/\/.*|\/\*.*|^\s*\*.*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|\b(?:abstract|boolean|break|byte|case|catch|char|class|continue|default|do|double|else|enum|extends|false|final|finally|float|for|if|implements|import|instanceof|int|interface|long|new|null|package|private|protected|public|record|return|static|super|switch|synchronized|this|throw|throws|true|try|var|void|while|yield)\b|\b[A-Z][\w]*\b/g;
function highlight(row, text) {
  let pos = 0;
  for (const match of text.matchAll(token)) {
    const word = match[0];
    row.append(text.slice(pos, match.index));
    const part = document.createElement("span");
    part.className = /^\/|^\s*\*/.test(word) ? "comment" :
      /^["']/.test(word) ? "lit" : /^[A-Z]/.test(word) ? "type" : "kw";
    part.textContent = word;
    row.append(part);
    pos = match.index + word.length;
  }
  row.append(text.slice(pos));
}

async function source(name) {
  if (window.offlineCode) return window.offlineCode[name];
  if (cache.has(name)) return cache.get(name);
  const response = await fetch(filePath(name));
  if (!response.ok) throw new Error("Source unavailable");
  const text = await response.text();
  cache.set(name, text);
  return text;
}

async function openSource(name, number, jump) {
  const id = ++pending;
  current = name;
  if (!(name + ".java").toLowerCase().includes($("#search").value.toLowerCase())) $("#search").value = "";
  filterFiles();
  const link = $("#files a[aria-current]");
  if (link) $("#files").scrollTop = link.getBoundingClientRect().top - $("#files").getBoundingClientRect().top - 40;
  for (const a of $$(".steps a")) {
    if (a.hash.split("/")[1] === name) a.setAttribute("aria-current", "step");
    else a.removeAttribute("aria-current");
  }
  $("#filename").textContent = name + ".java";
  $("#lines").textContent = "";
  if (repository) {
    $("#ghfile").hidden = false;
    $("#ghfile").href = repository + "/blob/main/" + filePath(name) + (number ? "#L" + number : "");
  }
  const panel = $("#source");
  if (jump) $("#code").scrollIntoView();
  panel.textContent = "Loading Java…";
  try {
    const text = await source(name);
    if (id !== pending) return;
    const rows = text.trimEnd().split(/\r?\n/);
    $("#lines").textContent = rows.length + " lines";
    const code = document.createElement("code");
    rows.forEach((text, i) => {
      const row = document.createElement("span");
      row.className = "line" + (number === i + 1 ? " target" : "");
      const line = document.createElement("a");
      line.href = "#file/" + name + "/" + (i + 1);
      line.textContent = i + 1;
      line.setAttribute("aria-label", "Line " + (i + 1));
      line.tabIndex = -1;
      row.append(line);
      highlight(row, text || " ");
      code.append(row);
    });
    panel.replaceChildren(code);
    panel.scrollTop = (code.querySelector(".target")?.offsetTop || 0) - code.offsetTop - 80;
    panel.scrollLeft = 0;
  } catch {
    if (id === pending) panel.textContent = "Open the standalone HTML file or serve this folder over HTTP to view Java.";
  }
}

function route() {
  const [, name, line] = location.hash.match(/^#file\/([A-Za-z]+)(?:\/([1-9]\d{0,4}))?$/) || [];
  if (names.includes(name)) openSource(name, Number(line) || 0, true);
  else if (!current) openSource("PublicClient", 0, false);
}
function wrapLines(on) {
  $("#wrap").setAttribute("aria-pressed", String(on));
  $("#source").classList.toggle("soft", on);
  const row = $("#source .target");
  if (row) $("#source").scrollTop = row.offsetTop - $("#source code").offsetTop - 80;
}
$("#wrap").onclick = () => wrapLines(!$("#source").classList.contains("soft"));
wrapLines(matchMedia("(max-width: 750px)").matches);
window.addEventListener("hashchange", route);
document.addEventListener("click", event => {
  const link = event.target.closest("a");
  if (link && link.hash.startsWith("#file/") && link.hash === location.hash) route();
});
route();
