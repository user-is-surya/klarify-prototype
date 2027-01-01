// First-time Wi-Fi setup page, served on the Klarify-Setup hotspot.
#pragma once
#include <pgmspace.h>
static const char SETUP_HTML[] PROGMEM = R"html(<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Set up Klarify</title>
<style>body{font:18px/1.5 system-ui;max-width:26rem;margin:2rem auto;padding:0 1rem;color:#14213d;background:#f6f7f9}
h1{font-size:1.7rem}label{display:block;margin-top:1rem;font-weight:600}input,select,button{font:inherit;width:100%;box-sizing:border-box;
padding:.8rem;border:2px solid #14213d;border-radius:10px;background:#fff}button{margin-top:1.4rem;background:#14213d;color:#fff;font-weight:700}
#m{margin-top:1rem;font-weight:600}</style>
<h1>Connect Klarify to Wi-Fi</h1><p>Use 2.4 GHz Wi-Fi. Klarify cannot see 5 GHz networks.</p>
<form id="f"><label for="l">Wi-Fi name</label><select id="l"><option value="">Searching...</option></select>
<label for="s">Or type the name</label><input id="s" autocomplete="off" maxlength="32">
<label for="p">Password</label><input id="p" type="password" autocomplete="off" maxlength="63"><button>Connect</button></form><p id="m" role="status"></p>
<script>
const $=i=>document.getElementById(i);
fetch('/api/networks').then(r=>r.json()).then(n=>{$('l').innerHTML='';for(const x of ['',...new Set(n.filter(Boolean))]){const o=document.createElement('option');
o.value=x;o.textContent=x||'Choose a network';$('l').append(o)}}).catch(()=>{$('l').options[0].textContent='Type the name below'});
$('f').onsubmit=async e=>{e.preventDefault();$('m').textContent='Saving...';try{
const t=await(await fetch('/api/pair',{method:'POST'})).json();
const r=await(await fetch('/api/wifi',{method:'POST',headers:{'X-Klarify-Token':t.token},body:new URLSearchParams({ssid:$('s').value||$('l').value,pass:$('p').value})})).json();
$('m').textContent=r.ok?'Saved. Klarify is restarting and joining your Wi-Fi. Reconnect your phone to the same Wi-Fi, then open the Klarify app. If Klarify-Setup comes back after a minute, the password was wrong.':r.error}
catch(x){$('m').textContent='Lost the connection. Rejoin Klarify-Setup and try again.'}}
</script></html>)html";
