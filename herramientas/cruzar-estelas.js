// ¿La estela de cada golpe va hacia donde va el arma? Cruza SwingTrails (Combat) con el recorrido de la hoja. Uso, desde la raiz del proyecto:
//   OPCIONES=-Dhojas=true bash herramientas/revisar-animaciones.sh > hojas.txt && node herramientas/cruzar-estelas.js hojas.txt
// XX = se desvian mas de 40 grados. Conocidos que no importan: JUMP_STAB (otra animacion), AXE_SMASH y AXE_LEAP (ya tocan el suelo) y GROUND_TOE_KICK (una patada)
const fs=require('fs');const src=fs.readFileSync('comfys-combat/src/main/java/com/comfyghoster/comfyscombat/client/SwingTrails.java','utf8').replace(/\r/g,'');
const num=e=>{try{return eval(e.replace(/\* m/g,'').replace(/FlickAim\.\w+\(player\)/g,'0').replace(/strike\.impact\b/g,'9'));}catch{return NaN}};
const trail={};
for(const m of src.matchAll(/case ([A-Z_, ]+?) -> (?:\{\s*)?(swordSweep|lowSweep|vertical|line)\(player, ([\s\S]*?)\);/g)){const a=m[3].replace(/\n\s*/g,' ').split(', ');for(const n of m[1].split(', ')){
 if(m[2]=='line')trail[n]={k:'RECTA',v:[0,0,1]};
 else if(m[2]=='vertical'){const d=Math.sign(num(a[3])-num(a[2]));trail[n]={k:d>0?'sube':'baja',v:[0,d,0]};}
 else{const d=Math.sign(num(a[3])-num(a[2])),t=num(a[4])*Math.PI/180;trail[n]={k:(d>0?'->izq':'->der')+' '+Math.round(t*180/Math.PI*d)+'°',v:[d*Math.cos(t),d*Math.sin(t),0]};}}}
for(const l of fs.readFileSync(process.argv[2],'latin1').split('\n')){const n=(l.match(/^HOJA (\w+)/)||[])[1];if(!n||!trail[n])continue;const vs=[...l.matchAll(/VA ([-\d.]+) ([-\d.]+) ([-\d.]+)/g)].map(m=>m.slice(1,4).map(Number));const tip=(l.match(/\*\[\s*(-?\d+) arriba\s+(-?\d+) lado/)||[]).slice(1).map(Number);const v=vs[0],t=trail[n];if(!v||!tip.length){console.log("?? "+n);continue;}let ang;
 if(t.k=='RECTA'){ang=Math.hypot(tip[0],tip[1])*1;}else{const w=[v[0],v[1]],L=Math.hypot(...w)||1;ang=Math.acos(Math.max(-1,Math.min(1,(w[0]*t.v[0]+w[1]*t.v[1])/L)))*180/Math.PI;}
 console.log((ang>40?'XX ':'   ')+n.padEnd(20)+t.k.padEnd(12)+' desvio '+String(Math.round(ang)).padStart(4)+'  va '+v.join(' ')+'  punta '+tip);}
