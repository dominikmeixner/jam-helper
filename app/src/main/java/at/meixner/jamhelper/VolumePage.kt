package at.meixner.jamhelper

/** The phone's volume remote. Self-contained; no external requests. (No dollar signs: Kotlin raw string.) */
object VolumePage {
    val HTML = """<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0f1218"><title>Jam Station Volume</title>
<style>
*{box-sizing:border-box;margin:0;-webkit-tap-highlight-color:transparent}
html,body{height:100%}
body{background:#0f1218;color:#f3f4f6;font:16px/1.4 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;
display:flex;flex-direction:column;align-items:center;justify-content:center;gap:28px;padding:24px;user-select:none}
h1{font-size:15px;font-weight:500;letter-spacing:.18em;text-transform:uppercase;color:#9aa3b2}
#pct{font-size:112px;font-weight:200;line-height:1;font-variant-numeric:tabular-nums}
#pct small{font-size:40px;color:#9aa3b2}
.muted #pct{color:#5b6270;font-size:72px;height:112px;display:flex;align-items:center}.muted #pct small{display:none}
input[type=range]{width:min(420px,88vw);height:56px;appearance:none;background:transparent}
input[type=range]::-webkit-slider-runnable-track{height:10px;border-radius:5px;background:linear-gradient(90deg,#1ed760 var(--f,0%),#2a2f3a var(--f,0%))}
input[type=range]::-webkit-slider-thumb{appearance:none;width:36px;height:36px;margin-top:-13px;border-radius:50%;background:#fff;box-shadow:0 2px 10px #0008}
input[type=range]::-moz-range-track{height:10px;border-radius:5px;background:#2a2f3a}
input[type=range]::-moz-range-progress{height:10px;border-radius:5px;background:#1ed760}
input[type=range]::-moz-range-thumb{width:36px;height:36px;border:0;border-radius:50%;background:#fff}
.row{display:flex;gap:16px}
button{min-width:88px;height:72px;border:0;border-radius:36px;background:#232833;color:#fff;font-size:34px;font-weight:300;padding:0 22px}
button:active{background:#2f3542}
#mute{font-size:17px;font-weight:500}
.muted #mute{background:#1ed760;color:#0f1218}
#cap,#msg{font-size:14px;color:#9aa3b2;min-height:20px;text-align:center}
#login{display:none;flex-direction:column;align-items:center;gap:16px}
#login input{width:220px;height:64px;border-radius:16px;border:1px solid #2f3542;background:#181c24;color:#fff;font-size:30px;text-align:center;letter-spacing:.3em}
#login button{font-size:18px;width:220px}
#main{display:contents}.locked #main{display:none}.locked #login{display:flex}
</style></head>
<body class="locked">
<h1>Jam Station · Volume</h1>
<div id="login"><div>Enter the PIN shown in Jam Helper</div>
<input id="pin" inputmode="numeric" autocomplete="off" maxlength="8"><button id="go">Connect</button></div>
<div id="main">
<div id="pct">–<small>%</small></div>
<input id="slider" type="range" min="0" max="100" step="1" value="0" aria-label="Volume">
<div class="row"><button id="down" aria-label="Quieter">−</button><button id="mute">Mute</button><button id="up" aria-label="Louder">+</button></div>
<div id="cap"></div></div>
<div id="msg"></div>
<script>
var pin=localStorage.getItem('jamPin')||'',busy=false,dragging=false,timer=null,last=null;
var q=function(id){return document.getElementById(id)};
function msg(t){q('msg').textContent=t||''}
function show(s){last=s;document.body.classList.toggle('muted',s.muted);
 q('pct').firstChild.nodeValue=s.muted?'Muted':String(s.percent);q('mute').textContent=s.muted?'Unmute':'Mute';
 q('slider').max=s.cap;if(!dragging)q('slider').value=s.percent;paint();
 q('cap').textContent=s.cap<100?'Limited to '+s.cap+'% on the tablet':'';}
function paint(){var sl=q('slider');sl.style.setProperty('--f',(sl.value/sl.max*100)+'%')}
function call(method,query){
 return fetch('/api/volume'+(query?'?'+query:''),{method:method,headers:{'X-Pin':pin},cache:'no-store'})
 .then(function(r){
  if(r.status===401){localStorage.removeItem('jamPin');document.body.classList.add('locked');msg('Wrong PIN');throw 0}
  if(r.status===429){msg('Too many wrong PINs. Wait a minute.');throw 0}
  if(!r.ok){msg('Tablet said '+r.status);throw 0}
  return r.json()})
 .then(function(s){document.body.classList.remove('locked');localStorage.setItem('jamPin',pin);msg('');show(s);return s})
 .catch(function(e){if(e!==0)msg('Tablet not reachable. Same Wi-Fi?')});}
function act(a){call('POST','action='+a)}
q('up').onclick=function(){act('up')};q('down').onclick=function(){act('down')};
q('mute').onclick=function(){act(last&&last.muted?'unmute':'mute')};
q('slider').oninput=function(){dragging=true;paint();q('pct').firstChild.nodeValue=String(this.value);
 clearTimeout(timer);var v=this.value;timer=setTimeout(function(){call('POST','action=set&percent='+v)},120)};
q('slider').onchange=function(){dragging=false;call('POST','action=set&percent='+this.value)};
q('go').onclick=function(){pin=q('pin').value.trim();if(pin)call('GET')};
q('pin').onkeydown=function(e){if(e.key==='Enter')q('go').onclick()};
function poll(){if(!document.hidden&&pin&&!dragging&&!document.body.classList.contains('locked'))call('GET')}
setInterval(poll,3000);document.addEventListener('visibilitychange',poll);
if(pin)call('GET');else q('pin').focus();
</script></body></html>"""
}
