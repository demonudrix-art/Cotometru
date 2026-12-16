export function parseBwinSnapshot(payload,receivedMs){
 const rows=new Map(),stack=[payload];let visited=0;
 const name=x=>typeof x?.name?.value==='string'?x.name.value.trim():'';
 const valid=x=>typeof x==='number'&&Number.isFinite(x)&&x>1&&x<=1000;
 while(stack.length&&visited++<200000){
 const e=stack.pop();if(!e||typeof e!=='object')continue;
 if(e.stage==='PreMatch'&&e.sport?.id===4&&e.sport.isEsport===false&&e.isVirtual===false&&e.isOpenForBetting===true&&typeof e.id==='string'&&Array.isArray(e.participants)&&e.participants.length===2&&typeof e.startDate==='string'&&/Z$/.test(e.startDate)){
 const ko=Date.parse(e.startDate),home=name(e.participants[0]),away=name(e.participants[1]);
 const ms=(e.optionMarkets||[]).filter(m=>name(m)==='Resultado del partido'&&m.status==='Visible'&&Array.isArray(m.options)&&m.options.length===3&&m.id!=null);
 if(Number.isFinite(ko)&&ko>receivedMs&&home&&away&&home!==away&&ms.length===1){
 const m=ms[0],p=m.options,labels=p.map(name),q=p.map(x=>x.price?.odds);
 if(labels[0]===home&&labels[1]==='X'&&labels[2]===away&&p.every(x=>x.status==='Visible'&&x.id!=null)&&q.every(valid)&&new Set(p.map(x=>String(x.id))).size===3){
 const row={source:'BWIN',eventId:e.id,marketId:String(m.id),home,away,league:name(e.competition)||null,country:name(e.region)||null,kickoffMs:ko,receivedMs,sourceMs:null,p1:q[0],px:q[1],p2:q[2],selectionIds:{home:String(p[0].id),draw:String(p[1].id),away:String(p[2].id)},status:'CANDIDATE',blocker:'PREMATCH_PUSH_NOT_VERIFIED'};
 const key=e.id+'|'+m.id+'|'+ko;
 const prev=rows.get(key);if(!prev)rows.set(key,row);else if(JSON.stringify([prev.home,prev.away,prev.p1,prev.px,prev.p2,prev.selectionIds])!==JSON.stringify([row.home,row.away,row.p1,row.px,row.p2,row.selectionIds]))rows.set(key,{...row,conflict:true});
 }
 }
 }
 for(const v of Object.values(e))if(v&&typeof v==='object')stack.push(v);
 }
 return [...rows.values()].filter(x=>!x.conflict);
}
