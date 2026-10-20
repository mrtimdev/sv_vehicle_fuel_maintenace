const {test} = require('node:test');
const assert = require('node:assert/strict');
const {readFileSync} = require('node:fs');
const vm = require('node:vm');
const source = readFileSync('src/main/resources/static/js/session-status.js', 'utf8');
function setup(fetch) {
    const redirects = [], handlers = {};
    const document = {hidden:false,addEventListener:(name,callback)=>handlers[name]=callback};
    const window = {location:{replace:url=>redirects.push(url)},setInterval:(callback,delay)=>{handlers.interval=callback;assert.equal(delay,15000);},addEventListener:(name,callback)=>handlers[name]=callback};
    vm.runInNewContext(source,{fetch,window,document,URL});
    return {redirects,handlers,document};
}
const settle = () => new Promise(setImmediate);
test('expired session redirects an open page to login on heartbeat',async()=>{
    let requested;
    const state=setup(async(url,options)=>{requested={url,options};return {status:401};});
    await state.handlers.interval();
    assert.deepEqual(state.redirects,['/auth/login?expired=true']);
    assert.equal(requested.url,'/auth/session-status');assert.equal(requested.options.cache,'no-store');
});
test('successful checks and network failures do not log users out',async()=>{
    const state=setup(async()=>{throw new Error('offline');});
    await state.handlers.interval();assert.deepEqual(state.redirects,[]);
    const valid=setup(async()=>({status:204,redirected:false}));await valid.handlers.interval();assert.deepEqual(valid.redirects,[]);
});
test('returning to a tab checks immediately and sign-in redirects are detected',async()=>{
    const state=setup(async()=>({status:200,redirected:true,url:'http://localhost:8084/auth/login'}));
    state.handlers.visibilitychange();await settle();assert.deepEqual(state.redirects,['/auth/login?expired=true']);
    state.redirects.length=0;state.document.hidden=true;state.handlers.visibilitychange();await settle();assert.deepEqual(state.redirects,[]);
    await state.handlers.focus();assert.deepEqual(state.redirects,['/auth/login?expired=true']);
});
