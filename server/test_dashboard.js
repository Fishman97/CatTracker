// Run with node --test test_dashboard.js. Exercise polling without a map or network.
const test = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const code = fs.readFileSync(__dirname + "/static/app.js", "utf8");

test("late replies cannot revive expired presence", async () => {
  const requests = [];
  const states = [];
  const context = vm.createContext({
    AbortController, setTimeout, clearTimeout,
    readerToken: () => "fixture",
    fetch: () => new Promise(resolve => requests.push(resolve)),
    renderTrackers: rows => states.push(context.trackerState(rows[0])[0]),
    hideAuthentication() {}, setConnectionState() {},
    errorMessage: {}, lastRefresh: {},
  });
  vm.runInContext(code.slice(0, code.indexOf("const DEFAULT_CENTER")), context);
  vm.runInContext(code.slice(code.indexOf("function trackerState"), code.indexOf("function formatArrivalTime")), context);
  vm.runInContext(code.slice(code.indexOf("let pollGeneration"), code.indexOf("fitButton.addEventListener")), context);
  const at = ms => new Date(ms).toISOString();
  const report = { gpsFix: false, lastSeenAt: at(0) };
  const response = ms => ({ ok: true, json: async () => [{ ...report, serverTime: at(ms) }] });
  const slow = context.refreshTrackers();
  const fast = context.refreshTrackers();
  requests[1](response(16000));
  await fast;
  requests[0](response(13000));
  await slow;
  assert.deepEqual(states, ["offline"]);
  assert.equal(context.trackerState(report, 13000)[0], "waiting");
  const point = { receivedAt: at(0), locationAgeMs: 2500 };
  assert.equal(context.trackerState({ ...report, ...point, gpsFix: true }, 13000)[0], "active");
  assert.equal(context.trackerState(point, 16000)[0], "unknown");
});
