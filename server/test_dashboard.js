// Run with node --test test_dashboard.js. Exercise polling without a map or network.
const test = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const code = fs.readFileSync(__dirname + "/static/app.js", "utf8");

test("serialize polls and count delayed replies toward expiration", async () => {
  let now = 0;
  const requests = [];
  const states = [];
  const context = vm.createContext({
    AbortController, setTimeout, clearTimeout, performance: { now: () => now },
    readerToken: () => "fixture",
    fetch: () => new Promise(resolve => requests.push(resolve)),
    renderTrackers: (rows, transit) => states.push(context.trackerState(rows[0], context.snapshotTime(rows[0], transit))[0]),
    hideAuthentication() {}, setConnectionState() {},
    errorMessage: {}, lastRefresh: {},
  });
  vm.runInContext(code.slice(0, code.indexOf("const DEFAULT_CENTER")), context);
  vm.runInContext(code.slice(code.indexOf("function snapshotTime"), code.indexOf("function formatArrivalTime")), context);
  vm.runInContext(code.slice(code.indexOf("let polling"), code.indexOf("fitButton.addEventListener")), context);
  const at = ms => new Date(ms).toISOString();
  const report = { gpsFix: false, lastSeenAt: at(0) };
  const response = ms => ({ ok: true, json: async () => [{ ...report, serverTime: at(ms) }] });
  const slow = context.refreshTrackers();
  await context.refreshTrackers();
  assert.equal(requests.length, 1);
  now = 1500;
  requests[0](response(14500));
  await slow;
  const next = context.refreshTrackers();
  requests[1](response(16000));
  await next;
  assert.deepEqual(states, ["offline", "offline"]);
  const legacy = { receivedAt: at(0), locationAgeMs: 200, serverTime: at(14500) };
  assert.equal(context.trackerState(legacy, context.snapshotTime(legacy, 1500))[0], "unknown");
  assert.equal(context.trackerState(report, 13000)[0], "waiting");
  const point = { receivedAt: at(0), locationAgeMs: 2500 };
  assert.equal(context.trackerState({ ...report, ...point, gpsFix: true }, 13000)[0], "active");
  assert.equal(context.trackerState(point, 16000)[0], "unknown");
});

test("waiting expires while the next response is pending", () => {
  let expire;
  const context = vm.createContext({ setTimeout: (callback, ms) => {
    assert.equal(ms, 101);
    expire = callback;
  } });
  vm.runInContext(code.slice(0, code.indexOf("const DEFAULT_CENTER")), context);
  vm.runInContext(code.slice(code.indexOf("function snapshotTime"), code.indexOf("function formatArrivalTime")), context);
  const label = {};
  const card = { isConnected: true, classList: { contains: state => state === "waiting" }, querySelector: () => label };
  context.scheduleExpiry(card, { gpsFix: false, lastSeenAt: new Date(0).toISOString() }, 14900, "waiting");
  expire();
  assert.equal(card.className, "tracker-card offline");
  assert.equal(label.textContent, "Offline");
});
