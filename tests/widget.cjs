const fs=require('node:fs'),vm=require('node:vm'), assert=require('node:assert/strict')
const file=fs.readFileSync('FoliaPulse.js','utf8')
const sample={schema:1,global:19.98,minimum:17.5,stale:false,timestamp:Date.now(),online:2,max:45,sampled:2,
players:[{name:'Amy',tps:20,minute:19.99},{name:'Bob',tps:17.5,minute:19.02}]}
const inputs=['Test','https://host.ts.net:8443/status/', 'a'.repeat(43)]
let saved,output,live,invalidated=false
class Layout {
  constructor(){ this.text=[] }
  addText(s){this.text.push(s);return {}}
  addDate(){return {applyRelativeStyle(){}}}
  addStack(){return this}
  addSpacer(){} centerAlignContent(){} layoutHorizontally(){} setPadding(){}
}
class Request {
  constructor(url){assert.equal(url,'https://host.ts.net:8443/status');this.response={statusCode:200}}
  async loadString(){assert.equal(this.headers.Authorization,'Bearer '+inputs[2]); return JSON.stringify(sample)}
}
class WebView {
  async loadHTML(html){
    const nodes={}
    const document={getElementById(id){return nodes[id] ||= {insertRow(){return {insertCell(){return {style:{}}}}},style:{}}}}
    this.context=vm.createContext({document});live=nodes
    vm.runInContext(html.split('<script>')[1].split('</script>')[0],this.context)
  }
  async evaluateJavaScript(s){vm.runInContext(s,this.context)}
  async present(){assert.equal(live.count.textContent,'2 / 45'); assert.equal(live.low.textContent,'17.50')}
}
const ctx={
  Script:{name:()=> 'FoliaPulse',complete(){},setWidget(w){output=w}},
  Keychain:{contains:()=>!!saved,get:()=>saved,set:(_,s)=>saved=s},
  Alert:class{addAction(){}addTextField(){}addCancelAction(){}addSecureTextField(){}textFieldValue(i){return inputs[i]}async presentAlert(){return 0}},
  Timer:{schedule(ms,repeat){assert.equal(ms,5000);assert(repeat);return {invalidate:()=>invalidated=true}}},
  config:{},args:{queryParameters:{}},Request,WebView,ListWidget:Layout,Color:class{},LinearGradient:class{},Point:class{},
  URLScheme:{forRunningScript:()=> 'scriptable:///run?scriptName=FoliaPulse'},
  Font:new Proxy({},{get:()=>()=>({})})
}
const run=async()=>await vm.runInNewContext('(async()=>{'+file+'\n})()',ctx)
;(async()=>{
  await run()
  assert(saved && invalidated)
  ctx.config.runsInWidget=true
  for (const size of ['small','medium','large']) {
    ctx.config.widgetFamily=size
    await run()
    assert(output.text.includes('17.50'));assert(output.url.endsWith('&live=1'))
    if(size!=='small')assert(output.text.some(s=>s.includes('Amy')))
  }
  ctx.config.widgetFamily='accessoryRectangular'
  await run()
  assert(output.addAccessoryWidgetBackground && output.url.endsWith('&live=1'))
  assert(output.text.includes('17.50') && output.text.includes('2/45') && output.text.includes('区域最低 TPS') && !output.text.includes('Amy'))
  Object.assign(sample,{online:0,players:[],minimum:null,sampled:0,max:100})
  await run()
  assert(output.text.includes('19.98') && output.text.includes('0/100') && output.text.includes('全局估算 TPS'))
  sample.stale=true
  await run()
  assert(output.text.includes('采样停滞') && !output.text.includes('19.98'))
  sample.stale=false
  const original=ctx.Request
  ctx.Request=class{async loadString(){throw Error('offline')}}
  await run()
  assert(output.text.includes('连接失败'))
  ctx.Request=original
  ctx.config.widgetFamily='large'
  console.log('PASS rectangular lock screen, tap, occupied, empty, stale, offline')
  Object.assign(sample,{online:0,players:[],minimum:null,sampled:0})
  await run()
  assert(output.text.includes('19.98'))
  Object.assign(sample,{stale:true,global:null})
  await run()
  assert(output.text.includes('采样停滞'))
  ctx.Request=class{async loadString(){throw Error('offline')}}
  await run()
  assert(output.text.includes('暂无数据'))
  console.log('PASS JS syntax, mocked setup, live view DOM updates, 3 widget sizes, empty server, stale and offline')
})().catch(err=>{console.error(err);process.exitCode=1})

