const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const assert = require('node:assert/strict');

function load(name) {
    const html = fs.readFileSync(path.join(__dirname, '../examples', name + '.html'), 'utf8');
    assert.doesNotMatch(html, /https?:|fetch\(|FaceBridge|getUserMedia|localStorage|\bsrc=/i);
    const element = () => ({
        style: {}, value: '1', classList: {add(){}, remove(){}, toggle(){}},
        addEventListener(type, fn) { this[type] = fn; },
        getBoundingClientRect: () => ({width: 400, height: 200, left: 0, top: 0}),
        querySelectorAll: () => [], appendChild(){}, remove(){}, setAttribute(){}
    });
    const ids = new Map([...html.matchAll(/\bid="([^"]+)"/g)].map(m => [m[1], element()]));
    const ctx = vm.createContext({
        window: {}, performance: {now: () => 100}, Date: {now: () => 5000},
        setInterval: () => 1, clearInterval(){}, setTimeout: () => 1, clearTimeout(){},
        requestAnimationFrame: () => 1, cancelAnimationFrame(){},
        document: {body: element(), createElement: element, getElementById(id) {
            assert.ok(ids.has(id), id);
            return ids.get(id);
        }}
    });
    const run = code => vm.runInContext(code, ctx, {timeout: 1000});
    run(html.match(/<script>([\s\S]*?)<\/script>/)[1]);
    return run;
}
const focus = load('focus');
assert.equal(focus('pomodoroToggle.checked=true; pomodoroToggle.onchange(); pomoTimeLeft'), 1500);
assert.equal(focus('pomoTimerTxt.innerText'), '25:00');
assert.equal(focus('lastMotionTime=3400; pomoTick(); pomoIsPaused'), true);
assert.equal(focus('lastMotionTime=5000; pomoTick(); pomoTimeLeft'), 1499);
assert.equal(focus('document.getElementById("pause").onclick(); pomoTick(); pomoTimeLeft'), 1499);
assert.equal(focus('document.getElementById("resume").onclick(); pomoTimeLeft=1; pomoTick(); pomoTimeLeft'), 300);
assert.equal(focus('pomoTimeLeft=1; pomoTick(); pomoTimeLeft'), 1500);
assert.equal(focus('totalPomoSecondsLeft=1; pomoTick(); pomodoroMode'), false);
assert.equal(focus('pomodoroUI.style.display'), 'none');
const game = load('arcade');
assert.equal(game('document.getElementById("game-start").onclick(); gameSecondsLeft'), 30);
assert.equal(game('document.getElementById("game-select-pong").onclick(); gameActive'), false);
assert.equal(game('document.getElementById("game-start").onclick(); gameSecondsLeft'), 45);
assert.equal(game('pongField.pointermove({clientX: 100}); pongPlayerTargetX'), .25);
assert.equal(game('window.onAndroidHand(.99,true); pongFrameStep(800); pongPlayerTargetX'), .92);
assert.equal(game('pongField.pointermove({clientX: 25}); pongPlayerTargetX'), .92);
assert.equal(game('gameScore=6; pongBallX=.02; pongBallY=.01; pongFrameStep(810); gameActive'), false);
assert.equal(game('document.getElementById("game-restart").onclick(); gameScore'), 0);
console.log('PASS: focus cycles and pause, arcade startup, paddle inputs and score limit');
