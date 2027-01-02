"use strict";

const slots = {
  FLEX: "Compare wide receivers, running backs, or tight ends for one FLEX spot.",
  WR: "Compare two wide receivers.",
  RB: "Compare two running backs.",
  TE: "Compare two tight ends.",
  QB: "Compare two quarterbacks.",
  K: "Compare two kickers. Kicker scoring is the same in every PPR format.",
  DST: "Compare two team defenses. D/ST scoring is the same in every PPR format.",
  SUPERFLEX: "Compare quarterbacks, wide receivers, running backs, or tight ends.",
};
const weeks = JSON.parse(document.querySelector("#projections").textContent);
const defaults = JSON.parse(document.querySelector("#defaults").textContent);
const requestedSlot = defaults.slot;
let slot = Object.hasOwn(slots, requestedSlot) ? requestedSlot : "FLEX";
const weekSelect = document.querySelector("#week");
const scoringSelect = document.querySelector("#scoring");
const status = document.querySelector("#load-status");
const result = document.querySelector("#result");
let players = [];

function element(tag, className, content) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (content !== undefined) node.textContent = content;
  return node;
}

function normalize(name) {
  return name.toLowerCase().normalize("NFKD")
    .replace(/\p{M}/gu, "").replace(/['’‘ʼ.]/g, "")
    .replace(/[^\p{L}\p{N}]+/gu, " ").trim();
}

function matchScore(player, input) {
  if (player.position === "DST" && normalize(input) === player.team.toLowerCase()) return 5;
  const query = normalize(input);
  const name = normalize(player.name);
  const compactName = name.replaceAll(" ", "");
  const compactQuery = query.replaceAll(" ", "");
  if (compactName === compactQuery) return 4;
  if (compactName.startsWith(compactQuery)) return 3;
  if (query.split(" ").every(word => name.split(" ").some(part => part.startsWith(word)))) return 2;
  return compactName.includes(compactQuery) ? 1 : -1;
}

function playerCard(player) {
  const card = element("div", "player");
  const initials = player.name.split(/\s+/).slice(0, 2).map(part => part[0]).join("");
  const avatar = element("span", "avatar", initials);
  if (player.headshot) {
    const image = element("img");
    image.alt = "";
    image.referrerPolicy = "no-referrer";
    image.addEventListener("load", () => avatar.replaceChildren(image));
    image.src = player.headshot;
  }
  const info = element("div");
  info.append(element("strong", "", player.name), element("small", "", (player.position === "DST" ? "D/ST" : player.position) + " · " + player.team));
  card.append(avatar, info);
  return card;
}

function createPicker(index) {
  const panel = element("section", "picker");
  const label = element("label", "", "Player " + (index + 1));
  const input = element("input");
  input.id = "player-" + index;
  input.type = "search";
  input.autocomplete = "off";
  input.placeholder = "Search player name";
  label.htmlFor = input.id;
  const selection = element("div", "selection");
  const matches = element("ul", "matches");
  const picker = { input, selection, matches, player: null };
  input.addEventListener("input", () => renderMatches(picker));
  input.addEventListener("focus", () => renderMatches(picker));
  input.addEventListener("keydown", event => {
    if (event.key === "ArrowDown") {
      const first = matches.querySelector("button");
      if (first) {
        event.preventDefault();
        first.focus();
      }
    }
  });
  panel.append(label, input, selection, matches);
  document.querySelector("#picks").append(panel);
  return picker;
}

const pickers = [createPicker(0), createPicker(1)];

function eligible(player) {
  return (slot === "SUPERFLEX" && ["QB", "WR", "RB", "TE"].includes(player.position))
    || (slot === "FLEX" ? ["WR", "RB", "TE"].includes(player.position) : player.position === slot);
}

function renderMatches(picker) {
  picker.matches.replaceChildren();
  if (!normalize(picker.input.value)) return;
  const other = pickers.find(item => item !== picker).player;
  const matching = players
    .filter(player => eligible(player) && player.id !== other?.id)
    .map(player => ({ player, score: matchScore(player, picker.input.value) }))
    .filter(item => item.score >= 0)
    .sort((a, b) => b.score - a.score || a.player.name.localeCompare(b.player.name))
    .slice(0, 12);
  if (!matching.length) {
    picker.matches.append(element("li", "empty", "No matching players."));
    return;
  }
  for (const { player } of matching) {
    const line = element("li");
    const choice = element("button");
    choice.type = "button";
    choice.append(playerCard(player));
    choice.addEventListener("click", () => {
      picker.player = player;
      picker.matches.replaceChildren();
      renderSelection(picker);
      renderMatches(pickers.find(item => item !== picker));
      renderResult();
      picker.selection.querySelector("button").focus();
    });
    line.append(choice);
    picker.matches.append(line);
  }
}

function renderSelection(picker) {
  picker.selection.replaceChildren();
  if (!picker.player) return;
  const card = playerCard(picker.player);
  const clear = element("button", "clear", "Remove");
  clear.type = "button";
  clear.setAttribute("aria-label", "Remove " + picker.player.name);
  clear.addEventListener("click", () => {
    picker.player = null;
    renderSelection(picker);
    renderMatches(pickers.find(item => item !== picker));
    renderResult();
    picker.input.focus();
  });
  card.append(clear);
  picker.selection.append(card);
}

function renderResult() {
  result.replaceChildren();
  const selected = pickers.map(picker => picker.player);
  if (selected.some(player => player === null)) {
    result.hidden = true;
    return;
  }

  selected.sort((a, b) => (b.points ?? -Infinity) - (a.points ?? -Infinity));
  const [best, second] = selected;
  const rounded = value => Math.round(Number(value.toFixed(2)) * 100);
  let recommendation;
  if (best.points === null) {
    recommendation = "No projection available for either player";
  } else if (second.points === null) {
    recommendation = "Start " + best.name + " · only player with a projection";
  } else {
    const margin = (rounded(best.points) - rounded(second.points)) / 100;
    recommendation = margin === 0 ? "No clear pick · projected tie"
      : "Start " + best.name + " by " + margin.toFixed(2) + " points";
  }
  result.append(element("h3", "", recommendation));
  const table = element("table");
  const heading = table.createTHead().insertRow();
  for (const title of ["Player", "Opponent", "Projected points"]) {
    const cell = element("th", "", title);
    cell.scope = "col";
    heading.append(cell);
  }
  const body = table.createTBody();
  for (const player of selected) {
    const row = body.insertRow();
    row.insertCell().append(playerCard(player));
    row.insertCell().textContent = player.opponent;
    row.insertCell().textContent = player.points === null ? "—" : player.points.toFixed(2);
  }
  result.append(table);
  result.hidden = false;
}

function renderSlot() {
  for (const button of document.querySelectorAll("[data-slot]")) {
    button.setAttribute("aria-pressed", String(button.dataset.slot === slot));
  }
  document.querySelector("#slot-help").textContent = slots[slot];
  for (const picker of pickers) {
    if (picker.player && !eligible(picker.player)) picker.player = null;
    renderSelection(picker);
    renderMatches(picker);
  }
  renderResult();
}

function loadWeek() {
  const data = weeks[weekSelect.value];
  players = (data?.players ?? []).map(player => ({ ...player, points: player.scores[scoringSelect.value] ?? null }));
  status.textContent = players.length ? "" : "No projections for this week.";
  for (const picker of pickers) {
    const previous = picker.player;
    picker.player = previous
      ? players.find(player => player.id === previous.id && player.position === previous.position) ?? null
      : null;
  }
  renderSlot();
}

for (let week = 1; week <= 18; week++) {
  const option = element("option", "", String(week));
  option.value = String(week);
  weekSelect.append(option);
}
const initialWeek = defaults.week;
weekSelect.value = Number.isInteger(initialWeek) && initialWeek >= 1 && initialWeek <= 18 ? String(initialWeek) : "17";
scoringSelect.value = defaults.scoring;
scoringSelect.addEventListener("change", loadWeek);
weekSelect.addEventListener("change", loadWeek);
for (const button of document.querySelectorAll("[data-slot]")) {
  button.addEventListener("click", () => {
    slot = button.dataset.slot;
    renderSlot();
  });
}
renderSlot();
loadWeek();
