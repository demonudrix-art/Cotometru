export function once(s,a,b){if(s.split(a).length!==2)throw Error("Expected unique anchor: "+a.slice(0,90));return s.replace(a,b)}

export function applyIndex(s){
 const a=s.indexOf("function sbSportsEditorial(row,id,kickoff){"),b=s.indexOf("async function sbMatchHeaderData",a);
 if(a<0||b<a||s.indexOf("function sbSportsEditorial(",a+1)>=0)throw Error("Unexpected editorial function");
 s="import {projectEditorial as sbSportsEditorial,verifyExpectedKickoff} from './sb-editorial-data.mjs';\n"+s.slice(0,a)+s.slice(b);
 s=once(s,"SELECT sl.lineups_json FROM sb_sports_lineups_v1 sl","SELECT json_object('data',json(sl.lineups_json),'checked_utc',sl.checked_utc) FROM sb_sports_lineups_v1 sl");
 s=once(s,"const match=saved||newsMatch;","const match=saved||newsMatch;\n if(!verifyExpectedKickoff(new URL(req.url).searchParams.get('kickoff_utc'),match.kickoff_utc))return json({error:'Kickoff necorespunzător'},409);");
 s=once(s,"{render(cached);return;}const res=await fetch('/api/mobile/cutremur-match?","{render(cached);}const res=await fetch('/api/mobile/cutremur-match?");
 s=once(s,"panel.append(grid,links(l.source_urls));","panel.append(grid,links(l.source_urls));panel.append(el('small',l.checked_utc?'XI verificat: '+dt(l.checked_utc):'Ora verificării XI indisponibilă'));");
 s=once(s,"if(compare?.[side])for(const a of compare[side])box.append(el('small',a.date+' · '+a.changed+' schimbați'))",""); 
 s=once(s,"else box.append(el('small','Comparație indisponibilă'));grid.append(box)}rot.append(grid);","else box.append(el('small','Comparație cu ultima partidă indisponibilă'));const rows=compare?.[side]||[];box.append(el('b',rows.length+' din 3 partide competitive'));for(const a of rows){box.append(el('small',a.date+' · '+a.opponent+' · '+a.competition+' · '+a.changed+' schimbați'));box.append(links([a.source_url]))}grid.append(box)}rot.append(grid);");
 s=once(s,"panel.append(rot);\\n}\\nfunction ctSportsSticky","panel.append(rot);const direct=el('div',null,'ct-xi-rotation');direct.append(el('h3','H2H'));const h2h=editorial.h2h||[];if(!h2h.length)direct.append(el('p','H2H structurat indisponibil'));for(const m of h2h){direct.append(el('p',m.date+' · '+m.competition+' · '+m.home+' '+m.score+' '+m.away));direct.append(links([m.source_url]))}panel.append(direct);\\n}\\nfunction ctSportsSticky");
 return s;
}

export function applyCenter(s){
 s="import {loadEditorial,verifyExpectedKickoff} from './sb-editorial-data.mjs';\n"+s;
 s=once(s,"const ko=event.kickoff_utc,r=await db.batch","const ko=event.kickoff_utc;if(!verifyExpectedKickoff(u.searchParams.get('kickoff_utc'),ko))return reply({error:'Kickoff necorespunzător'},409);const editorial=await loadEditorial(db,id,ko).catch(()=>null);const r=await db.batch");
 s=once(s,"return reply({event,objectives:","return reply({event,editorial,objectives:");
 s=once(s,"sec('03 / ECHIPE','Componențe și H2H').append(E('p','Nu există date structurate confirmate în acest centru. Consultați știrile și sursele originale.','muted'));",`const teams=sec('03 / ECHIPE','Componențe și H2H'),ed=match.editorial||{},l=ed.lineups;
for(const [side,label] of [['home','Gazde'],['away','Oaspeți']]){const n=E('div',null,'tile'),t=l?.[side];n.append(E('h3',label));if(t){n.append(E('small',(l.evidence==='XI_CONFIRMED'?'XI confirmat':'XI raportat')+' · '+(t.checked_utc?time(t.checked_utc):'Ora verificării indisponibilă')),E('p',t.starting_xi.join(' · ')));for(const [key,name] of [['reserves','Rezerve'],['absent','Absenți']])n.append(E('p',name+': '+(t[key]===null?'Indisponibil':t[key].join(' · ')||'Niciunul raportat')));sources(n,l.source_urls)}else n.append(E('p','XI verificat indisponibil'));const rows=ed.comparison?.[side]||[];n.append(E('b',rows.length+' din 3 partide competitive'));for(const row of rows)n.append(E('p',row.date+' · '+row.opponent+' · '+row.competition+' · '+row.changed+' schimbări'),link('Sursă',row.source_url));const rot=ed.rotation?.[side];if(!rows.length&&rot)n.append(E('small','Ultima competitivă: '+rot.changed+' schimbări · '+rot.comparison_date));teams.append(n)}
const direct=E('div',null,'tile');direct.append(E('h3','H2H'));const h2h=ed.h2h||[];if(!h2h.length)direct.append(E('p','H2H structurat indisponibil'));for(const h of h2h)direct.append(E('p',h.date+' · '+h.competition+' · '+h.home+' '+h.score+' '+h.away),link('Sursă',h.source_url));teams.append(direct);`);
 return s;
}
