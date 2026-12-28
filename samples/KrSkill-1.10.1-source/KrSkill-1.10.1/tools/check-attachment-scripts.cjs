const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '..');
const cases = [
  ['元素-火元素伤害.js', 'fire', 'applyFireAttachment'],
  ['元素-冰元素伤害.js', 'ice', 'applyFrozenAttachment'],
  ['元素-雷元素伤害.js', 'lightning', 'applyLightningAttachment'],
  ['异常-毒性.js', 'poison', 'applyPoisonAttachment'],
  ['异常-流血.js', 'bleed', 'applyBleedAttachment'],
  ['异常-以太.js', 'aether', 'applyAetherAttachment'],
  ['异常-混沌.js', 'chaos', 'applyChaosAttachment'],
  ['异常-虚化.js', 'phase', 'applyPhaseAttachment'],
];
const results = [];
for (const [file, type, applyName] of cases) {
  let now = 100000, amount = 0, limit = 0, available = true;
  const reports = [], warnings = [], registered = [];
  const entity = id => ({getUniqueId: () => id});
  const owner = entity('owner-a'), otherOwner = entity('owner-b'), target = entity('target');
  const hud = {attachment: (target, owner, type, value, max, expires, cooldown, active) =>
    reports.push({target, owner, type, value, max, expires, cooldown, active})};
  const plugin = {isEnabled: () => true, combatHud: () => hud};
  const bukkit = {getPluginManager: () => ({getPlugin: () => available ? plugin : null})};
  const context = vm.createContext({
    java: {lang: {System: {currentTimeMillis: () => now}}},
    Java: {type: name => name === 'org.bukkit.Bukkit' ? bukkit : function() {}},
    Arrays: {asList: (...args) => args},
    Utils: {registerOtherAttribute: name => registered.push(name), getAttrData: () => ({containsSource: () => false})},
    AttributeAPI: {takeSourceAttribute() {}, addSourceAttribute() {}, runEntityTask() {}},
    print: msg => warnings.push(msg),
  });
  const source = fs.readFileSync(path.join(root, file), 'utf8');
  vm.runInContext(source, context, {filename: file});
  const attr = {setSkipFilter() {}, setAsync() {}, chance: () => false,
    addDamage() { throw new Error("Zero damage must not add a damage segment"); },
    getRandomValue: (entity, name) => name === '异常积蓄上限' ? limit : 0};
  context.onLoad(attr);
  assert(registered.some(name => name.startsWith('本次') && name.endsWith('附着')), file);
  const handle = {getTempAttributeValue: (entity, name) => name.startsWith('本次') ? amount : 0};
  const apply = who => context[applyName](attr, who, target, handle);
  assert.equal(apply(owner), false); assert.equal(reports.length, 0);
  amount = 125;
  assert.equal(apply(owner), false);
  assert.equal(reports.length, 1);
  assert.equal(reports[0].type, type);
  assert.equal(reports[0].value, 125);
  assert.equal(reports[0].max, 500);
  assert.equal(reports[0].expires, now + 10000);
  assert.equal(reports[0].owner, owner);
  amount = 400;
  assert.equal(apply(owner), true);
  const triggered = reports.at(-1);
  assert.equal(triggered.value, 0);
  assert(triggered.active > now); assert(triggered.cooldown > now);
  const beforeCooldownHit = reports.length;
  assert.equal(apply(owner), false);
  assert.equal(reports.length, beforeCooldownHit);
  now += 11000; amount = 125;
  assert.equal(apply(owner), false);
  assert.equal(reports.at(-1).value, 125);
  assert.equal(apply(otherOwner), false);
  assert.equal(reports.at(-1).value, 125);
  assert.equal(reports.at(-1).owner, otherOwner);
  now += 11000; limit = 50;
  apply(owner);
  assert.equal(reports.at(-1).max, 750);
  available = false;
  const beforeUnavailable = reports.length;
  apply(otherOwner);
  assert.equal(reports.length, beforeUnavailable);
  assert.deepEqual(warnings, []);
  available = true; amount = 125; limit = 0;
  const freshOwner = entity('owner-c');
  const beforeAttack = reports.length;
  context.runAttack(attr, freshOwner, target, handle);
  assert.equal(reports.length, beforeAttack + 1);
  assert.equal(reports.at(-1).value, 125);
  assert.equal(reports.at(-1).owner, freshOwner);
  results.push({file, type, passed: true});
}
const report = {engine: 'Node.js vm with mocked Bukkit/AP interfaces', suites: results,
  checks: ['no application', '125/500 buildup', 'threshold trigger/reset', 'cooldown',
           '10-second reset', 'independent owners', 'target threshold', 'optional plugin absent', 'zero-damage runAttack bridge'],
  live_server_tested: false};
const output = process.argv[2];
if (output) fs.writeFileSync(output, JSON.stringify(report, null, 2));
console.log(`Attachment script bridge: all ${results.length} scripts passed buildup, trigger, reset, owner, threshold and optional-plugin checks.`);
