import { Geolocation } from '@capacitor/geolocation';
import { registerPlugin, Capacitor } from '@capacitor/core';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import './style.css';

const NativeTracking = registerPlugin('ApitaTracking');
const $ = (s) => document.querySelector(s);
const app = $('#app');

app.innerHTML = `
<header><div class="brand">APITA <span>ALERTA</span></div><p>Segurança inteligente para motoristas</p></header>
<main>
  <section class="panel">
    <h2>Viagem protegida</h2>
    <p class="hint">Escolhe o destino, adiciona os contactos de emergência e inicia a monitorização.</p>
    <div class="searchrow"><input id="place" placeholder="Pesquisar destino, bairro, rua ou local"><button id="search">Pesquisar</button></div>
    <div id="results"></div>
    <div id="map"></div>
    <div class="grid">
      <div><small>Destino selecionado</small><strong id="destLabel">Nenhum destino</strong></div>
      <div><small>Distância estimada</small><strong id="distance">—</strong></div>
      <div><small>Tempo estimado</small><strong id="eta">—</strong></div>
      <div><small>Estado</small><strong id="status">A aguardar</strong></div>
    </div>
    <label for="margin">Margem adicional de segurança</label>
    <select id="margin"><option value="5">5 minutos</option><option value="10" selected>10 minutos</option><option value="15">15 minutos</option><option value="20">20 minutos</option><option value="30">30 minutos</option></select>
    <div class="actions"><button id="start" class="primary">INICIAR VIAGEM PROTEGIDA</button><button id="stop" class="danger" disabled>TERMINAR MONITORIZAÇÃO</button></div>
    <p id="message" class="message">A monitorização só começa quando iniciares a viagem.</p>
  </section>
  <section class="panel">
    <h2>Contactos de emergência</h2>
    <p class="hint">Adiciona até 5 números. O SMS automático será tentado se não terminares a monitorização nos 5 minutos após a chegada.</p>
    <div id="contacts"></div>
    <button id="saveContacts">Guardar contactos</button>
  </section>
  <section class="panel">
    <h2>SOS manual</h2>
    <p class="hint">Prepara uma mensagem com a tua localização e abre a aplicação de SMS para confirmares o envio.</p>
    <button id="sos" class="danger">PREPARAR SOS</button>
  </section>
  <footer>APITA ALERTA · Proteção durante a viagem</footer>
</main>`;

const map = L.map('map').setView([-8.8383, 13.2344], 13);
L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
  maxZoom: 19, attribution: '&copy; OpenStreetMap'
}).addTo(map);
let marker = null, destinationMarker = null, routeLine = null, watchId = null;
let current = null, destination = null, routeSeconds = 0, routeMeters = 0, tripStarted = false;
let nativePoll = null;

function msg(t){ $('#message').textContent = t; }
function setStatus(t){ $('#status').textContent = t; }
function showCurrent(pos){
  current = {lat:pos.coords.latitude, lng:pos.coords.longitude, accuracy:pos.coords.accuracy || 999, speed:pos.coords.speed || 0, timestamp:pos.timestamp || Date.now()};
  if (!marker) marker = L.marker([current.lat,current.lng]).addTo(map).bindPopup('A tua localização');
  else marker.setLatLng([current.lat,current.lng]);
  if (!destination && !tripStarted) map.setView([current.lat,current.lng], 16);
}
async function startGps(){
  const perm = await Geolocation.requestPermissions();
  if (perm.location === 'denied' || perm.location === 'prompt') throw new Error('Permite o acesso à localização nas definições do telemóvel.');
  watchId = await Geolocation.watchPosition({enableHighAccuracy:true, timeout:20000, maximumAge:2000}, (p,e)=>{
    if (p) showCurrent(p);
    if (e) console.warn(e);
  });
}
function renderContacts(){
  const arr = JSON.parse(localStorage.getItem('apita_alerta_contactos_v1') || '[]');
  $('#contacts').innerHTML = Array.from({length:5},(_,i)=>`<input class="contact" inputmode="tel" placeholder="Contacto ${i+1} (ex.: +244...)" value="${(arr[i]||'').replaceAll('"','&quot;')}">`).join('');
}
function getContacts(){ return [...document.querySelectorAll('.contact')].map(x=>x.value.trim()).filter(Boolean); }
$('#saveContacts').onclick = ()=>{
  const a=getContacts();
  if(a.length>5) return msg('Só podes guardar até 5 contactos.');
  localStorage.setItem('apita_alerta_contactos_v1',JSON.stringify(a));
  msg(`${a.length} contacto(s) guardado(s) neste telemóvel.`);
};
renderContacts();

async function searchPlaces(){
  const q=$('#place').value.trim();
  if(!q) return;
  $('#results').textContent='A pesquisar…';
  try{
    const u=`https://nominatim.openstreetmap.org/search?format=jsonv2&limit=6&countrycodes=ao&q=${encodeURIComponent(q)}`;
    const r=await fetch(u,{headers:{'Accept-Language':'pt'}});
    if(!r.ok) throw new Error('Pesquisa temporariamente indisponível.');
    const data=await r.json();
    $('#results').innerHTML='';
    if(!data.length){ $('#results').textContent='Não foram encontrados resultados.'; return; }
    data.forEach(p=>{
      const b=document.createElement('button'); b.className='result'; b.textContent=p.display_name;
      b.onclick=()=>selectDestination(Number(p.lat),Number(p.lon),p.display_name);
      $('#results').appendChild(b);
    });
  }catch(e){ $('#results').textContent=e.message; }
}
$('#search').onclick=searchPlaces;
$('#place').addEventListener('keydown',e=>{if(e.key==='Enter')searchPlaces();});

async function selectDestination(lat,lng,label='Destino escolhido no mapa'){
  destination={lat,lng,label};
  $('#destLabel').textContent=label;
  if(destinationMarker) map.removeLayer(destinationMarker);
  destinationMarker=L.marker([lat,lng]).addTo(map).bindPopup('Destino');
  map.setView([lat,lng],14);
  if(current) await calculateRoute();
}
map.on('click',e=>selectDestination(e.latlng.lat,e.latlng.lng,'Destino escolhido no mapa'));

async function calculateRoute(){
  if(!current||!destination) return;
  try{
    const u=`https://router.project-osrm.org/route/v1/driving/${current.lng},${current.lat};${destination.lng},${destination.lat}?overview=full&geometries=geojson`;
    const r=await fetch(u); if(!r.ok) throw new Error('Rota indisponível');
    const j=await r.json(); if(!j.routes?.length) throw new Error('Sem rota');
    const rt=j.routes[0]; routeSeconds=rt.duration; routeMeters=rt.distance;
    if(routeLine) map.removeLayer(routeLine);
    routeLine=L.geoJSON(rt.geometry,{style:{color:'#2587ff',weight:5,opacity:.85}}).addTo(map);
    $('#distance').textContent=(routeMeters/1000).toFixed(1)+' km';
    $('#eta').textContent=Math.max(1,Math.round(routeSeconds/60))+' min';
    map.fitBounds(routeLine.getBounds(),{padding:[25,25]});
  }catch(e){
    routeMeters=distanceMeters(current.lat,current.lng,destination.lat,destination.lng);
    routeSeconds=routeMeters/8.3;
    $('#distance').textContent=(routeMeters/1000).toFixed(1)+' km (estimativa)';
    $('#eta').textContent=Math.max(1,Math.round(routeSeconds/60))+' min (estimativa)';
    msg('Não foi possível obter a rota. A distância apresentada é em linha reta.');
  }
}
function distanceMeters(a,b,c,d){
 const R=6371000, rad=x=>x*Math.PI/180, x=rad(c-a), y=rad(d-b);
 const h=Math.sin(x/2)**2+Math.cos(rad(a))*Math.cos(rad(c))*Math.sin(y/2)**2;
 return 2*R*Math.asin(Math.sqrt(h));
}

$('#start').onclick=async()=>{
 if(!destination) return msg('Seleciona primeiro um destino no mapa ou na pesquisa.');
 const contacts=getContacts();
 if(!contacts.length) return msg('Adiciona pelo menos um contacto de emergência.');
 try{
   await startGps();
   const permission=await NativeTracking.requestPermissions();
   if(permission?.sms===false) return msg('A permissão de SMS foi recusada. Ativa-a nas definições para usar o alerta automático.');
   await NativeTracking.start({destinationLat:destination.lat,destinationLng:destination.lng,contacts,marginMinutes:Number($('#margin').value)});
   tripStarted=true; $('#start').disabled=true; $('#stop').disabled=false; setStatus('Viagem em monitorização');
   msg('Viagem protegida iniciada. Ao chegar ao destino começa a contagem de segurança de 5 minutos.');
   nativePoll=setInterval(async()=>{
     try{
       const s=await NativeTracking.getStatus();
       if(s?.state==='arrival_countdown') {setStatus('Chegada detetada'); msg('Chegada detetada. Tens 5 minutos para terminar a monitorização.');}
       if(s?.state==='alert_sent') {setStatus('Alerta SMS tentado'); msg('O APITA tentou enviar SMS aos contactos de emergência.');}
       if(s?.state==='stopped') resetTrip('Monitorização terminada.');
     }catch(e){console.warn(e);}
   },4000);
 }catch(e){msg(e.message||'Não foi possível iniciar a monitorização.');}
};
function resetTrip(t){
 tripStarted=false; $('#start').disabled=false; $('#stop').disabled=true; setStatus('A aguardar'); msg(t);
 if(nativePoll) clearInterval(nativePoll); nativePoll=null;
}
$('#stop').onclick=async()=>{
 try{await NativeTracking.stop();}catch(e){console.warn(e);}
 resetTrip('Monitorização terminada por ti. O alerta automático foi cancelado, se ainda não tiver sido enviado.');
};
$('#sos').onclick=async()=>{
 try{
   if(!current) await startGps();
   const numbers=getContacts(); if(!numbers.length) return msg('Adiciona contactos de emergência primeiro.');
   const body=encodeURIComponent(`SOS APITA ALERTA! Preciso de ajuda. Localização: https://maps.google.com/?q=${current.lat},${current.lng}`);
   location.href=`sms:${numbers.join(',')}?body=${body}`;
 }catch(e){msg(e.message||'Não foi possível obter a localização.');}
};
window.addEventListener('beforeunload',()=>{if(watchId!==null) Geolocation.clearWatch({id:watchId});});
