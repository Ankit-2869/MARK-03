// Run the script from the Android asset with mock DOM, clock and serial bridge.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const read = file => fs.readFileSync(path.join(__dirname, '..', file), 'utf8');
const html = read('app/src/main/assets/index.html');
const firmware = read('firmware/Mark03/Mark03.ino');
const source = html.match(/<script>([\s\S]*?)<\/script>/)[1];
const sent = [];
let now = 1000;
const wrappers = {wrapL: {style: {}}, wrapR: {style: {}}};
let frame;
const ctx = vm.createContext({
    Date: {now: () => now},
    document: {getElementById: id => wrappers[id]},
    requestAnimationFrame(callback) { frame = callback; },
    setInterval() {},
    window: {FaceBridge: {sendCommand: cmd => sent.push(cmd)}}
});
vm.runInContext(source, ctx);
const track = ctx.window.onAndroidFace;
track(250, 1);
assert.equal(Math.abs(vm.runInContext('targetX', ctx)), 0);
now += 201;
track(80, 1);
assert.deepEqual(sent, ['L1\n']);
assert.ok(vm.runInContext('targetX', ctx) > 0);
frame();
assert.match(wrappers.wrapL.style.transform, /^translate\([1-9]/);
assert.equal(wrappers.wrapL.style.transform, wrappers.wrapR.style.transform);
now += 200;
track(420, 1);
assert.equal(sent.length, 1);
now++;
track(420, 1);
assert.deepEqual(sent, ['L1\n', 'R1\n']);
assert.ok(vm.runInContext('targetX', ctx) < 0);
for (const [x, count] of [[0,0], [500,2], [NaN,1], [501,1], [-1,1], ['80',1]]) {
    now += 201;
    track(x, count);
    assert.equal(vm.runInContext('targetX', ctx), 0);
    assert.equal(sent.length, 2);
}
for (const x of [81, 419]) {
    now += 201;
    track(x, 1);
    now += 1;
    track(0, 1); // A center-band check also resets the cooldown.
    assert.equal(sent.length, 2);
}

// The same asset runs directly in a browser without the Android bridge.
delete ctx.window.FaceBridge;
now += 201;
track(500, 1);
assert.equal(vm.runInContext('targetX', ctx), -45);
assert.equal(sent.length, 2);

// These checks cover source definitions only. Physical wiring needs a bench test.
for (const [pin, gpio] of Object.entries({ENA:25, IN1:26, IN2:27, ENB:32, IN3:14, IN4:12})) {
    assert.ok(firmware.split(/\r?\n/).includes('#define ' + pin + ' ' + gpio));
}
assert.match(firmware, /readStringUntil\('\\n'\)/);
assert.match(firmware, /cmd == "L1"\) turnLeft\(\)/);
assert.match(firmware, /cmd == "R1"\) turnRight\(\)/);
for (const turn of ['turnLeft', 'turnRight']) {
    const body = firmware.split('void ' + turn + '() {')[1].split('}')[0];
    assert.match(body, /delay\(MOVE_TIME\);\s*stopMotors\(\);/);
}
console.log('PASS: eye rendering, thresholds, cooldown, input guards, browser fallback, pins and protocol');
