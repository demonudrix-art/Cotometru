// Public football HTML only. No account, slip token or betting action.
export async function collectCalienteHtml(response,receivedMs){
 if(!response.ok)throw Error('HTTP_'+response.status);
 if(!(response.headers.get('content-type')||'').includes('text/html'))throw Error('CALIENTE_EXPECTED_HTML');
 const rows=[]; let section=null,row=null,button=null;
 const clean=s=>String(s||'').replace(/\s+/g,' ').trim();
 const id=(s,p)=>String(s||'').match(new RegExp('(?:^|\\s)'+p+'-(\\d+)(?:\\s|$)'))?.[1]||null;
 const price=s=>/^\d+(?:\.\d+)?$/.test(clean(s))?Number(clean(s)):NaN;
 const base='#main-area .coupon-for-type';
 const rs=base+' .mkt_content[data-mkt_id]';
 const rw=new HTMLRewriter()
 .on(base,{element(e){const sec={heading:''};section=sec;e.onEndTag(()=>{if(section===sec)section=null;});}})
 .on(base+' h4',{text(t){if(section)section.heading+=t.text;}})
 .on(rs,{element(e){
   const r={market:e.getAttribute('data-mkt_id'),heading:clean(section?.heading),events:[],date:'',time:'',buttons:[],live:false};row=r;
   e.onEndTag(()=>{if(row===r)row=null;
     const ev=[...new Set(r.events)];
     if(r.live||!r.market||!/^\d+$/.test(r.market)||ev.length!==1||!r.heading||/anticipado|boost|mejorad|especial|virtual|esport|esoccer|simulad/i.test(r.heading)||!r.date.trim()||!/^\d{1,2}:\d{2}$/.test(clean(r.time))||r.buttons.length!==3)return;
     const b=r.buttons;
     if(b.some(x=>x.disabled||x.live||x.market!==r.market||x.event!==ev[0]||!x.selection||!x.label||!Number.isFinite(price(x.dec))||price(x.dec)<=1||price(x.dec)>1000)||new Set(b.map(x=>x.selection)).size!==3||!/^empate$/i.test(clean(b[1].label))||/^empate$/i.test(b[0].label)||/^empate$/i.test(b[2].label)||clean(b[0].label)===clean(b[2].label))return;
     rows.push({source:'CALIENTE',eventId:ev[0],marketId:r.market,home:clean(b[0].label),away:clean(b[2].label),league:r.heading,kickoffRaw:clean(r.date)+' '+clean(r.time),kickoffMs:null,p1:price(b[0].dec),px:price(b[1].dec),p2:price(b[2].dec),selectionIds:{home:b[0].selection,draw:b[1].selection,away:b[2].selection},receivedMs,sourceMs:null,status:'CANDIDATE',blocker:'MARKET_LABEL_KICKOFF_AND_PREMATCH_PUSH_UNVERIFIED'});
   });
 }})
 .on(rs+' [data-ev_id]',{element(e){if(row){const s=e.getAttribute('data-ev_id');if(/^\d+$/.test(s||''))row.events.push(s);if(/(?:^|\s)inplay(?:\s|$)/.test(e.getAttribute('class')||''))row.live=true;}}})
 .on(rs+' [data-ev_id] .date',{text(t){if(row)row.date+=t.text;}})
 .on(rs+' [data-ev_id] .time',{text(t){if(row)row.time+=t.text;}})
 .on(rs+' button.price',{element(e){if(!row)return;const cls=e.getAttribute('class')||'';const r=row;const b={event:id(cls,'ev'),market:id(cls,'mkt'),selection:id(cls,'seln'),label:clean(e.getAttribute('title')),dec:'',disabled:e.hasAttribute('disabled'),live:/(?:^|\s)inplay(?:\s|$)/.test(cls)};button=b;e.onEndTag(()=>{r.buttons.push(b);if(button===b)button=null;});}})
 .on(rs+' button.price span.price.dec',{text(t){if(button)button.dec+=t.text;}});
 await rw.transform(response).arrayBuffer();
 return rows;
}
