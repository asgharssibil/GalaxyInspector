const fs=require('node:fs');const vm=require('node:vm');const assert=require('node:assert/strict');
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const code=html.split('// BEGIN CAPACITY ENGINE')[1].split('// END CAPACITY ENGINE')[0];
const context=vm.createContext({});vm.runInContext(code,context);
const est=(samples,mode,ref)=>vm.runInContext('estimateCapacity('+JSON.stringify(samples)+','+JSON.stringify(mode)+','+JSON.stringify(ref)+')',context);
function make(mode='charge',current=3000000,counter=1000000,duration=1200000,delta=20){
 const s=mode==='charge'?1:-1;return Array.from({length:duration/5000+1},(_,i)=>({t:i*5000,level:Math.round(50+s*delta*i/(duration/5000)),temp:28,plugged:s===1?2:0,status:s===1?2:3,ua:s*current,uah:Math.round(2500000+s*counter*i/(duration/5000))}));
}
let x=est(make(),'charge',5000);assert.equal(x.ok,true);assert.equal(x.currentMah,5000);assert.equal(x.counterMah,5000);assert.equal(x.health,100);
x=est(make('discharge'),'discharge',5000);assert.equal(x.ok,true);assert.equal(x.estimateMah,5000);
x=est(make('charge',1500000),'charge',5000);assert.equal(x.ok,false);assert.equal(x.estimateMah,null);assert.equal(x.counterMah,5000);assert.equal(x.currentMah,2500);
x=est(make().map(s=>({...s,ua:null})),'charge',null);assert.equal(x.ok,true);assert.equal(x.health,null);assert.equal(x.counterMah,5000);
x=est(make().map(s=>({...s,uah:null})),'charge',5000);assert.equal(x.ok,true);assert.equal(x.currentMah,5000);
x=est(make().map(s=>({...s,ua:null,uah:null})),'charge',5000);assert.equal(x.ok,false);
x=est(make('charge',-3000000,0),'charge',5000);assert.equal(x.ok,false);
x=est(make('charge',3000000,1000000,600000,20),'charge',5000);assert.equal(x.ok,false);
x=est(make('charge',3000000,1000000,1200000,10),'charge',5000);assert.equal(x.ok,false);
x=est(make().map((s,i)=>i===50?{...s,temp:45}:s),'charge',5000);assert.equal(x.ok,false);
x=est(make().filter((s,i)=>i<50||i>60),'charge',5000);assert.equal(x.ok,false);
x=est(make().map((s,i)=>i===50?{...s,plugged:0}:s),'charge',5000);assert.equal(x.ok,false);
for(const script of html.matchAll(/<script>([\s\S]*?)<\/script>/g))new vm.Script(script[1].replace('__NATIVE_JSON__','{}'));
console.log('Capacity estimates, invalid-data rejection and JS syntax passed');
