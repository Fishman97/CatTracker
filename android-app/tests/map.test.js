const test = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");

test("map serializes polling, updates colors and skips reports without positions", async () => {
  const html = fs.readFileSync(__dirname + "/../app/src/main/assets/map.html", "utf8");
  const requests = [];
  const colors = [];
  const context = vm.createContext({
    AbortController, setTimeout, clearTimeout,
    serverBaseUrl: "", layers: new Map(), trails: new Map(), initialFitDone: true, message: {},
    CatTrackerConfig: { getReaderApiToken: () => "fixture", isTrackerVisible: () => true },
    fetch: url => new Promise(resolve => requests.push({url, resolve})),
    updateTracker: tracker => colors.push(tracker.color),
  });
  vm.runInContext(html.slice(html.indexOf("let pollingTrackers"), html.lastIndexOf("loadTodayTrails();")), context);
  const response = color => ({ ok: true, json: async () => [
    { trackerId: "startup", gpsFix: false },
    { trackerId: "Milo", id: 1, latitude: 0, longitude: 0, receivedAt: "2026-01-01T00:00:00Z", color },
  ] });
  const first = context.refreshTrackers();
  await context.refreshTrackers();
  assert.equal(requests.length, 1);
  assert.match(requests[0].url, /includePresence=true/);
  requests[0].resolve(response("#112233"));
  await first;
  const next = context.refreshTrackers();
  requests[1].resolve(response("#AABBCC"));
  await next;
  assert.deepEqual(colors, ["#112233", "#AABBCC"]);
});
