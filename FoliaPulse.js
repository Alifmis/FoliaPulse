// Scriptable · FoliaPulse 1.1.3 · 首次在 App 内运行以连接服务器
const KEY = "dev.erd.foliapulse.v1." + Script.name()
const mint = "#72E4BD", white = "#F1F7F7", dim = "#9CB4C2", gold = "#FFBE80"
let prefs = Keychain.contains(KEY) ? JSON.parse(Keychain.get(KEY)) : null

async function readStatus() {
  if (!prefs) return {error:"点按配置服务器"}
  try {
    const r = new Request(prefs.url + "/status")
    r.headers = {"Authorization":"Bearer " + prefs.key, "Cache-Control":"no-cache"}
    r.timeoutInterval = 6
    r.onRedirect = () => null
    const raw = await r.loadString()
    const code = r.response.statusCode
    if (code === 401) return {error:"密钥错误，请重新配置"}
    if (code !== 200) return {error:"接口返回 HTTP " + code}
    const d = JSON.parse(raw)
    if (d.schema !== 1 || !Array.isArray(d.players) || d.players.length !== d.online ||
        !Number.isFinite(d.timestamp)) return {error:"状态接口格式不符"}
    // 兼容 1.1.2 的名单，保留每组原有的姓名顺序。
    d.players.sort((a, b) => Number(!!a.bot) - Number(!!b.bot))
    return d
  } catch (_) { return {error:"连接失败，请检查私网和地址"} }
}
const rate = n => Number.isFinite(n) ? n.toFixed(2) : "—"
const color = n => n == null ? dim : n >= 19 ? mint : n >= 16 ? gold : "#FF888C"
function label(stack, str, size, hex, number=false) {
  const v = stack.addText(String(str))
  v.textColor = new Color(hex)
  v.font = number ? Font.boldMonospacedSystemFont(size) : Font.semiboldSystemFont(size)
  v.lineLimit = 1
  v.minimumScaleFactor = 0.68
  return v
}
function line(parent) {
  const s = parent.addStack()
  s.layoutHorizontally()
  s.centerAlignContent()
  return s
}
function widget(d, family) {
  const w = new ListWidget()
  w.setPadding(14,15,13,15)
  const grad = new LinearGradient()
  grad.colors = [new Color("#142937"), new Color("#0B1524")]
  grad.locations = [0,1]
  grad.startPoint = new Point(0,0)
  grad.endPoint = new Point(1,1)
  w.backgroundGradient = grad
  w.refreshAfterDate = new Date(Date.now()+ 5*60000)
  const run = URLScheme.forRunningScript()
  w.url = run + (run.includes("?") ? "&" : "?") + "live=1"
  const small = family === "small"
  const big = family === "large" || family === "extraLarge"
  const head = line(w)
  label(head,"▂▄▆",12,mint)
  head.addSpacer(6)
  label(head, prefs ? prefs.title : "FoliaPulse",13,white)
  head.addSpacer()
  if (!small) label(head,"LOPHINE  /  26.3",10,dim,true)
  w.addSpacer()
  if (d.error) {
    label(w,"暂无数据",18,gold)
    w.addSpacer(5)
    const hint = label(w,d.error,12,dim)
    hint.lineLimit = 2
    w.addSpacer()
    return w
  }
  const showRegion = d.online > 0
  const n = showRegion ? d.minimum : d.global
  const scope = showRegion ? "区域最低" : "全局估算"
  const row = line(w)
  label(row,d.stale ? "—" : d.online,small ? 23 : 28,white,true)
  row.addSpacer(5)
  label(row,"/ "+ d.max + " 在线",12,dim)
  if (!small) row.addSpacer()
  const tr = small ? line(w) : row
  label(tr,rate(n),small ? 19 : 25,color(n),true)
  tr.addSpacer(5)
  label(tr,scope+" TPS",small?10:11,dim)
  w.addSpacer()
  if (!small && !d.stale) {
    if (big && d.online > 0) {
      const header = line(w)
      label(header,"玩家  ·  已采样 "+d.sampled+"/"+d.online,11,dim)
      header.addSpacer()
      label(header,"5 秒 TPS",11,dim)
      for (const p of d.players.slice(0,6)) {
        w.addSpacer(5)
        const r = line(w)
        label(r,p.name,13,white,true)
        r.addSpacer()
        label(r,rate(p.tps),13,color(p.tps),true)
      }
      if(d.online > 6) label(w,"另有 "+(d.online-6)+" 人",11,dim)
    } else {
      label(w,d.online ? d.players.map(p=>p.name).join("   ·   ") : "当前没有玩家在线",13,white)
    }
    w.addSpacer()
  }
  const foot = line(w)
  label(foot,d.stale ? "采样停滞" : (showRegion && d.sampled < d.online ? "部分采样" : "采样"),10,d.stale ? gold : dim)
  foot.addSpacer(4)
  const date = foot.addDate(new Date(d.timestamp))
  date.applyRelativeStyle()
  date.font = Font.mediumSystemFont(10)
  date.textColor = new Color(dim)
  foot.addSpacer()
  if(!small) label(foot,"查看详情  ›",11,mint)
  return w
}

async function setup() {
  const a = new Alert()
  a.title = "连接 FoliaPulse"
  a.message = "填写你的私有 HTTPS 地址和插件生成的 token。无需填写 /status。"
  a.addTextField("显示名称",prefs ? prefs.title : "FoliaPulse")
  a.addTextField("https://主机名.ts.net",prefs ? prefs.url : "")
  a.addSecureTextField("插件 token（必填）","")
  a.addAction("连接并保存")
  a.addCancelAction("取消")
  if (await a.presentAlert() < 0) return false
  const url = a.textFieldValue(1).trim().replace(/[/]+(status[/]*)?$/i,"")
  const key = a.textFieldValue(2).trim()
  if (!/^https:[/][/][a-z0-9.-]+(:[0-9]{1,5})?$/i.test(url) || !/^[a-zA-Z0-9_-]{32,128}$/.test(key)) {
    await notice("请确认地址以 https:// 开头，密钥不含引号。")
    return false
  }
  const old = prefs
  prefs = {title:a.textFieldValue(0).trim().slice(0,24)||"FoliaPulse", url, key}
  const result = await readStatus()
  if (result.error) {prefs=old; await notice(result.error+"。配置未保存。"); return false}
  Keychain.set(KEY,JSON.stringify(prefs))
  return true
}
async function notice(msg) {
  const a = new Alert()
  a.title = "FoliaPulse"
  a.message = msg
  a.addAction("好")
  await a.presentAlert()
}

async function live() {
  const screen = new WebView()
  await screen.loadHTML(`<!doctype html><html lang="zh"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
*{box-sizing:border-box}body{margin:auto;max-width:680px;background:#0b1524;color:#f1f7f7;padding:30px 20px;font:15px -apple-system,sans-serif;font-variant-numeric:tabular-nums}
header,footer,small,p,th{color:#9cb4c2;font-size:12px;line-height:1.6}header{letter-spacing:2px;color:#72e4bd;font-weight:700}
h1{font-size:26px;margin:8px 0}section{display:flex;margin:22px 0;gap:14px}section div{flex:1}
b{font-size:clamp(20px,6vw,34px);display:block;margin-top:6px}table{border-collapse:collapse;width:100%;text-align:right}
th,td{padding:11px 0 11px 6px;border-bottom:1px solid #203446}td:first-child,th:first-child{text-align:left;padding-left:0;overflow-wrap:anywhere}
footer{padding-top:20px}#msg{color:#ffbe80}p{min-height:18px}#stamp{color:#72e4bd}
</style><header>▂▄▆　FOLIA PULSE</header><h1 id="title"></h1>
<p id="stamp">正在连接…</p><div id="msg" role="status"></div>
<section><div><small>在线玩家</small><b id="count">—</b></div><div><small>区域最低 TPS</small><b id="low">—</b></div><div><small>全局估算</small><b id="global">—</b></div></section>
<table><thead><tr><th id="who">玩家</th><th>5 秒 TPS</th><th>1 分钟 TPS</th></tr></thead><tbody id="rows"></tbody></table>
<footer>每 5 秒查询一次。区域最低值仅统计已采样玩家所在的区域。全局估算来自全局调度器，空服也会采样。横线表示暂无有效读数。</footer>
<script>
const by=id=>document.getElementById(id)
function paint(title,d){
  by('title').textContent=title
  by('msg').textContent=d.error || (d.stale?'采样停滞，以下为上次名单':'')
  by('rows').textContent=''
  if(d.error){
    by('stamp').textContent='重试中'
    for(const id of ['count','low','global']) by(id).textContent='—'
    by('who').textContent='玩家'
    return
  }
  by('stamp').textContent='采样于 '+new Date(d.timestamp).toLocaleString('zh-CN')
  by('count').textContent=d.online+' / '+d.max
  by('who').textContent='玩家 · 已采样 '+d.sampled+'/'+d.online
  function tps(el,n){
    el.textContent=n==null?'—':n.toFixed(2)
    el.style.color=n==null?'#9cb4c2':n>=19?'#72e4bd':n>=16?'#ffbe80':'#ff888c'
  }
  tps(by('low'),d.minimum)
  tps(by('global'),d.global)
  for(const p of d.players){
    const row=by('rows').insertRow()
    row.insertCell().textContent=p.name
    tps(row.insertCell(),p.tps)
    tps(row.insertCell(),p.minute)
  }
}
</script></html>`)
  let busy=false, closed=false
  async function refresh() {
    if (busy || closed) return
    busy=true
    try {
      const d = await readStatus()
      if (!closed) await screen.evaluateJavaScript("paint("+JSON.stringify(prefs.title)+","+JSON.stringify(d)+");true",false)
    } finally {busy=false}
  }
  await refresh()
  const timer = Timer.schedule(5000,true,()=>refresh().catch(()=>{}))
  try { await screen.present() } finally { closed=true; timer.invalidate() }
}
async function main() {
  if (config.runsInWidget) {
    Script.setWidget(widget(await readStatus(),config.widgetFamily))
    return
  }
  if (!prefs) { if (await setup()) await live(); return }
  if (args.queryParameters.live === "1") { await live(); return }
  const a = new Alert()
  a.title = prefs.title
  for (const option of ["实时详情","预览中号小组件","修改连接","清除配置"]) a.addAction(option)
  a.addCancelAction("取消")
  const result = await a.presentSheet()
  if (result===0) await live()
  if (result===1) await widget(await readStatus(),"medium").presentMedium()
  if (result===2 && await setup()) await live()
  if (result===3) Keychain.remove(KEY)
}
if (config.widgetFamily === "accessoryRectangular") {
  const d = await readStatus()
  const w = new ListWidget()
  w.setPadding(2, 6, 2, 6)
  w.addAccessoryWidgetBackground = true
  w.refreshAfterDate = new Date(Date.now() + 300000)
  const url = URLScheme.forRunningScript()
  w.url = url + (url.includes("?") ? "&" : "?") + "live=1"

  w.addSpacer()
  const top = line(w)
  label(top, prefs ? prefs.title : "FoliaPulse", 12, white)
  top.addSpacer(6)
  top.addSpacer()
  if (d.error || d.stale) {
    w.addSpacer(3)
    label(w, d.stale ? "采样停滞" : "连接失败", 15, white)
    label(w, "轻点查看详情", 11, white)
  } else {
    const t = new Date(d.timestamp)
    const two = n => String(n).padStart(2, "0")
    label(top, two(t.getHours()) + ":" + two(t.getMinutes()), 11, white, true)
    w.addSpacer(2)
    const nums = line(w)
    label(nums, d.online + "/" + d.max, 17, white, true)
    nums.addSpacer(5)
    nums.addSpacer()
    label(nums, rate(d.online ? d.minimum : d.global), 17, white, true)
    const info = line(w)
    label(info, "在线人数", 10, white)
    info.addSpacer()
    label(info, d.online ? "区域最低 TPS" : "全局估算 TPS", 10, white)
  }
  w.addSpacer()
  Script.setWidget(w)
} else {
  await main()
}
Script.complete()
