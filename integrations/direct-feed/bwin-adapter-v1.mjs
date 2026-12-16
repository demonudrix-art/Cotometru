export function parseBwinSnapshot(payload,receivedMs){
 if(!Number.isSafeInteger(receivedMs))throw Error("INVALID_RECEIPT_TIME");
 const rows=new Map(),stack=[payload];let visited=0;
 const name=x=>typeof x?.name?.value==='string'?x.name.value.trim():'';
 const valid=x=>typeof x==='number'&&Number.isFinite(x)&&x>1&&x<=1000;
 const sid=x=>x==null?'':String(x);
 while(stack.length&&visited++<200000){
 const e=stack.pop();if(!e||typeof e!=='object')continue;
 if(e.stage==='PreMatch'&&e.sport?.id===4&&e.sport.isEsport===false&&e.isVirtual===false&&e.isOpenForBetting===true&&typeof e.id==='string'&&Array.isArray(e.participants)&&typeof e.startDate==='string'&&/Z$/.test(e.startDate)){
 const h=e.participants.filter(x=>x.properties?.type==='HomeTeam'),a=e.participants.filter(x=>x.properties?.type==='AwayTeam');
 const explicit=h.length===1&&a.length===1;
 const simple=h.length===0&&a.length===0&&e.participants.length===2&&e.participants.every(x=>!x.properties?.type);
 const hp=explicit?h[0]:simple?e.participants[0]:null,ap=explicit?a[0]:simple?e.participants[1]:null;
 const ko=Date.parse(e.startDate),home=name(hp),away=name(ap);
 const ms=(Array.isArray(e.optionMarkets)?e.optionMarkets:[]).filter(m=>{
 const p=new Map((Array.isArray(m.parameters)?m.parameters:[]).map(x=>[x.key,x.value]));
 return name(m)==='Resultado del partido'&&m.status==='Visible'&&m.isMain===true&&p.get('MarketType')==='3way'&&p.get('Period')==='RegularTime'&&p.get('Happening')==='Goal'&&Array.isArray(m.options)&&m.options.length===3&&m.id!=null;
 });
 if(Number.isFinite(ko)&&ko>receivedMs&&home&&away&&home!==away&&sid(hp?.id)&&sid(ap?.id)&&sid(hp.id)!==sid(ap.id)&&ms.length===1){
 const m=ms[0],p=m.options;
 const byTeam=t=>p.filter(o=>sid(o.parameters?.fixtureParticipant)===sid(t.id)&&Array.isArray(o.parameters?.optionTypes)&&o.parameters.optionTypes.length===1&&o.parameters.optionTypes[0]==='Max');
 const draw=p.filter(o=>name(o)==='X'&&Array.isArray(o.parameters?.optionTypes)&&o.parameters.optionTypes.length===1&&o.parameters.optionTypes[0]==='Draw');
 const ho=byTeam(hp),ao=byTeam(ap);
 let ordered=null;
 if(ho.length===1&&ao.length===1&&draw.length===1)ordered=[ho[0],draw[0],ao[0]];
 else if(simple&&p.every(o=>o.parameters==null||Object.keys(o.parameters).length===0)&&name(p[0])===home&&name(p[1])==='X'&&name(p[2])===away)ordered=p;
 if(ordered&&ordered.every(x=>x.status==='Visible'&&x.id!=null&&valid(x.price?.odds))&&new Set(ordered.map(x=>sid(x.id))).size===3){
 const q=ordered.map(x=>x.price.odds);
 const row={source:'BWIN',eventId:e.id,marketId:String(m.id),home,away,league:name(e.competition)||null,country:name(e.region)||null,kickoffMs:ko,receivedMs,sourceMs:null,p1:q[0],px:q[1],p2:q[2],selectionIds:{home:sid(ordered[0].id),draw:sid(ordered[1].id),away:sid(ordered[2].id)},teamIds:{home:sid(hp.id),away:sid(ap.id)},marketVersion:m.version??null,sequenceNumber:m.sequenceNumber??null,providerCursor:Number.isSafeInteger(e.timestamp)&&e.timestamp>0?e.timestamp:null,status:'CANDIDATE',blocker:'PREMATCH_PUSH_NOT_VERIFIED'};
 const key=e.id+'|'+m.id+'|'+ko;
 const prev=rows.get(key);if(!prev)rows.set(key,row);else if(JSON.stringify([prev.home,prev.away,prev.p1,prev.px,prev.p2,prev.selectionIds,prev.teamIds])!==JSON.stringify([row.home,row.away,row.p1,row.px,row.p2,row.selectionIds,row.teamIds]))rows.set(key,{...row,conflict:true});
 }
 }
 }
 for(const v of Object.values(e))if(v&&typeof v==='object')stack.push(v);
 }
 return [...rows.values()].filter(x=>!x.conflict);
}
