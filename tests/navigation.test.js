const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const h=fs.readFileSync('app/src/main/assets/index.html','utf8');
const body=h.slice(h.indexOf('<body>'),h.indexOf('<script>'));
const ids=[...body.matchAll(/\bid="([^"]+)"/g)].map(x=>x[1]);
assert.equal(new Set(ids).size,ids.length,'duplicate DOM ids');
for(const id of ['localBtn','allowAuto','allowHotspot','setupHelp','pairCode','partsRows','keyTiles','capacityTest','suite','updateCheck','deepRaw','report','scanState','connectionCard','scanResultActions'])assert.ok(ids.includes(id),id+' missing');
for(const key of ['home','parts','battery','tests','more']){assert.ok(body.includes('data-page="'+key+'"'));assert.ok(body.includes('data-tab="'+key+'"'));}
assert.equal((body.match(/id="localBtn"/g)||[]).length,1);
for(const match of h.matchAll(/<script>([\s\S]*?)<\/script>/g))new vm.Script(match[1].replace('__NATIVE_JSON__','{}'));
console.log('Navigation, unique element IDs and JS syntax passed');