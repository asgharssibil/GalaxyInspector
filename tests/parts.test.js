const fs=require('node:fs');const vm=require('node:vm');const assert=require('node:assert/strict');
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const code=html.split('// BEGIN PARTS ANALYSIS')[1].split('// END PARTS ANALYSIS')[0];
const context=vm.createContext({});vm.runInContext(code,context);
function test(expr){assert.equal(vm.runInContext(expr,context),true,expr);}
test("cleanId('000000')===null");
test("cleanId('ABC12345')==='ABC12345'");
test("sameDevice({device_model:'SM-A566',device_serial:'ABC12345'},{device_model:'SM-A566',device_serial:'ABC12345'})");
test("!sameDevice({device_model:'SM-A566'},{device_model:'SM-A566'})");
test("!sameDevice({device_model:'SM-A566',device_serial:'ABC12345'},{device_model:'SM-A566',device_serial:'ABC12346'})");
test("comparePart({battery_serial:'ABC12345'},null,partSpecs[0]).state==='unknown'");
test("comparePart({battery_serial:'ABC12345'},{battery_serial:'ABC12345'},partSpecs[0]).state==='match'");
test("comparePart({battery_serial:'ABC12345'},{battery_serial:'DEF12345'},partSpecs[0]).state==='change'");
test("comparePart({panel_id:'ABC12345'},{panel_id:'DEF12345'},partSpecs[1]).state==='unknown'");
test("usageFacts({device_model:'SM-A566',device_serial:'ABC12345',cycles:2,cycleSource:'x'},{device_model:'SM-A566',device_serial:'ABC12345',cycles:100,cycleSource:'x'}).some(x=>x.startsWith('هشدار'))");
test("!usageFacts({device_model:'SM-A566',device_serial:'ABC12345',cycles:2,cycleSource:'x'},{device_model:'SM-A566',device_serial:'ABC12346',cycles:100,cycleSource:'x'}).some(x=>x.startsWith('هشدار'))");
console.log('Parts evidence tests passed');
